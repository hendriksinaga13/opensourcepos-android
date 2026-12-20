package org.opensourcepos.android.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.opensourcepos.android.data.hardware.CustomerDisplayStateHolder
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.repository.AuthRepository
import org.opensourcepos.android.data.repository.CartLineDraft
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.CulinaryAnalyticsRepository
import org.opensourcepos.android.data.repository.DinnerTableRepository
import org.opensourcepos.android.data.repository.KdsRepository
import org.opensourcepos.android.data.repository.SalesRepository
import org.opensourcepos.android.data.repository.SelfOrderRepository
import org.opensourcepos.android.data.repository.SelfOrderSubmitLine
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.model.ItemKind
import org.opensourcepos.android.domain.model.KdsStatus
import org.opensourcepos.android.domain.model.KitchenStation
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

/**
 * Pure Kotlin Embedded Local Wi-Fi HTTP Server (port default 8088, zero library eksternal).
 * Melayani:
 * - GET /table/{tableId}       -> Halaman web QR Self-Order (Clean White Hairline CSS + auto-disable menu habis BOM)
 * - POST /api/order            -> Terima pesanan QR Self-Order dari HP pelanggan
 * - GET /cfd & GET /api/cfd    -> Customer-Facing Display (live keranjang + QRIS Dinamis SVG)
 * - GET /api/item-image/{id}   -> Foto produk JPEG offline
 * - GET /waiter & /api/waiter/*-> Waiter Handheld Web App + Native Waiter REST API
 */
class LocalSelfOrderHttpServer(
    private val db: OsposDatabase,
    private val configRepository: ConfigRepository,
    private val authRepository: AuthRepository,
    private val dinnerTableRepository: DinnerTableRepository,
    private val salesRepository: SalesRepository,
    private val kdsRepository: KdsRepository,
    private val selfOrderRepository: SelfOrderRepository,
    private val culinaryAnalyticsRepository: CulinaryAnalyticsRepository,
    private val customerDisplayStateHolder: CustomerDisplayStateHolder,
    private val waiterLanStateManager: WaiterLanStateManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _boundPort = MutableStateFlow(8088)
    val boundPort: StateFlow<Int> = _boundPort.asStateFlow()

    fun start(port: Int = 8088): Result<String> = runCatching {
        if (_isRunning.value) return@runCatching "http://${detectLocalIpv4Address()}:${_boundPort.value}"
        val sock = ServerSocket(port)
        serverSocket = sock
        _boundPort.value = port
        _isRunning.value = true
        acceptJob = scope.launch {
            while (isActive && !sock.isClosed) {
                val client = runCatching { sock.accept() }.getOrNull() ?: break
                launch { handleClient(client) }
            }
        }
        "http://${detectLocalIpv4Address()}:$port"
    }

    fun stop() {
        _isRunning.value = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 10_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val out = sock.getOutputStream()

            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore("?")

            val headers = mutableMapOf<String, String>()
            var line: String?
            while (reader.readLine().also { line = it } != null && line!!.isNotEmpty()) {
                val idx = line!!.indexOf(':')
                if (idx > 0) {
                    headers[line!!.substring(0, idx).trim().lowercase()] = line!!.substring(idx + 1).trim()
                }
            }
            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            val body = if (contentLength > 0) {
                val buf = CharArray(contentLength.coerceAtMost(262_144))
                var readTotal = 0
                while (readTotal < buf.size) {
                    val r = reader.read(buf, readTotal, buf.size - readTotal)
                    if (r < 0) break
                    readTotal += r
                }
                String(buf, 0, readTotal)
            } else ""

            when {
                method == "GET" && path.startsWith("/table/") -> {
                    val tableId = path.removePrefix("/table/").toLongOrNull() ?: 1L
                    writeHtml(out, buildSelfOrderHtml(tableId))
                }
                method == "POST" && path == "/api/order" -> handleSelfOrderSubmit(out, body)
                method == "GET" && path == "/cfd" -> writeHtml(out, buildCfdHtml())
                method == "GET" && path == "/api/cfd" -> writeJson(out, buildCfdJson())
                method == "GET" && path.startsWith("/api/item-image/") -> {
                    val itemId = path.removePrefix("/api/item-image/").toLongOrNull()
                    serveItemImage(out, itemId)
                }
                method == "GET" && path == "/waiter" -> writeHtml(out, buildWaiterWebHtml())
                method == "POST" && path == "/api/waiter/login" -> handleWaiterLogin(out, body)
                method == "GET" && path == "/api/waiter/tables" -> handleWaiterTables(out, headers["x-waiter-token"])
                method == "GET" && path == "/api/waiter/menu" -> handleWaiterMenu(out, headers["x-waiter-token"])
                method == "GET" && path == "/api/waiter/ready" -> handleWaiterReady(out, headers["x-waiter-token"])
                method == "POST" && path == "/api/waiter/order" -> handleWaiterOrder(out, headers["x-waiter-token"], body)
                method == "POST" && path == "/api/waiter/request-bill" -> handleWaiterBill(out, headers["x-waiter-token"], body)
                else -> writeText(out, "404 Not Found", "text/plain", "Not Found")
            }
        }
    }

    private suspend fun handleSelfOrderSubmit(out: OutputStream, body: String) {
        runCatching {
            val json = JSONObject(body)
            val tableId = json.getLong("table_id")
            val customerName = json.optString("customer_name", "Tamu Meja")
            val orderNote = json.optString("order_note", "")
            val arr = json.getJSONArray("items")
            val lines = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SelfOrderSubmitLine(o.getLong("item_id"), o.optDouble("quantity", 1.0), o.optString("note", ""))
            }
            val id = selfOrderRepository.submitCustomerOrder(tableId, customerName, orderNote, lines)
            writeJson(out, JSONObject().put("ok", true).put("self_order_id", id).put("message", "Pesanan diterima!").toString())
        }.onFailure { err ->
            writeText(out, "400 Bad Request", "application/json", JSONObject().put("error", err.message).toString())
        }
    }

    private suspend fun handleWaiterLogin(out: OutputStream, body: String) {
        runCatching {
            val json = JSONObject(body)
            val user = authRepository.login(json.optString("username"), json.optString("password"))
                ?: throw IllegalArgumentException("Username atau password salah")
            val session = waiterLanStateManager.createSession(user.personId, user.fullName)
            writeJson(
                out,
                JSONObject()
                    .put("token", session.token)
                    .put("employee_id", session.employeeId)
                    .put("staff_name", session.staffName)
                    .toString()
            )
        }.onFailure { err ->
            writeText(out, "401 Unauthorized", "application/json", JSONObject().put("error", err.message).toString())
        }
    }

    private suspend fun handleWaiterTables(out: OutputStream, token: String?) {
        if (waiterLanStateManager.validateToken(token) == null) {
            writeText(out, "401 Unauthorized", "application/json", """{"error":"Unauthorized"}"""); return
        }
        val tables = dinnerTableRepository.observeTables().first()
        val openByTable = salesRepository.observeSuspendedSales().first()
            .filter { it.dinnerTableId != null }.associateBy { it.dinnerTableId!! }
        val arr = JSONArray()
        tables.forEach { t ->
            val open = openByTable[t.dinnerTableId]
            arr.put(
                JSONObject()
                    .put("table_id", t.dinnerTableId)
                    .put("name", t.name)
                    .put("area_name", t.areaName)
                    .put("seats", t.seats)
                    .put("occupied", t.status == 1 || open != null)
                    .put("open_sale_id", open?.saleId)
                    .put("open_total", open?.grandTotal ?: 0.0)
            )
        }
        writeJson(out, arr.toString())
    }

    private suspend fun handleWaiterMenu(out: OutputStream, token: String?) {
        if (waiterLanStateManager.validateToken(token) == null) {
            writeText(out, "401 Unauthorized", "application/json", """{"error":"Unauthorized"}"""); return
        }
        val portions = culinaryAnalyticsRepository.computePortionAvailabilityMap(1L)
        val items = db.catalogDao().observeItemsWithStock(1L).first()
            .filter { it.item.itemKind == ItemKind.MENU_ITEM.code }
        val arr = JSONArray()
        items.forEach { e ->
            arr.put(
                JSONObject()
                    .put("item_id", e.item.itemId)
                    .put("name", e.item.name)
                    .put("category", e.item.category)
                    .put("unit_price", e.item.unitPrice)
                    .put("available_portions", portions[e.item.itemId])
                    .put("has_image", e.item.imagePath.isNotBlank())
            )
        }
        writeJson(out, arr.toString())
    }

    private suspend fun handleWaiterReady(out: OutputStream, token: String?) {
        if (waiterLanStateManager.validateToken(token) == null) {
            writeText(out, "401 Unauthorized", "application/json", """{"error":"Unauthorized"}"""); return
        }
        val ready = kdsRepository.observeActiveKdsTickets().first()
            .filter { it.ticket.kdsStatus == KdsStatus.READY.code }
        val arr = JSONArray()
        ready.forEach { entry ->
            arr.put(
                JSONObject()
                    .put("kot_id", entry.ticket.kotId)
                    .put("table_name", entry.ticket.dinnerTableName ?: "Takeaway")
                    .put("station", KitchenStation.fromCode(entry.ticket.station).label)
                    .put("items_summary", entry.items.joinToString { "${it.quantityPrinted.toInt()}x ${it.itemName}" })
            )
        }
        writeJson(out, arr.toString())
    }

    private suspend fun handleWaiterOrder(out: OutputStream, token: String?, body: String) {
        val session = waiterLanStateManager.validateToken(token)
        if (session == null) {
            writeText(out, "401 Unauthorized", "application/json", """{"error":"Unauthorized"}"""); return
        }
        runCatching {
            val json = JSONObject(body)
            val tableId = json.getLong("table_id")
            val table = dinnerTableRepository.getTableById(tableId)
                ?: throw IllegalArgumentException("Meja tidak ditemukan")
            val note = json.optString("order_note", "")
            val arr = json.getJSONArray("items")
            val drafts = (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val item = db.catalogDao().getItemById(o.getLong("item_id")) ?: return@mapNotNull null
                CartLineDraft(
                    itemId = item.itemId,
                    itemName = item.name,
                    quantity = o.optDouble("quantity", 1.0).coerceAtLeast(1.0),
                    unitPrice = item.unitPrice,
                    costPrice = item.costPrice,
                    itemNote = o.optString("note", ""),
                    kitchenStation = item.kitchenStation
                )
            }
            require(drafts.isNotEmpty()) { "Pilih minimal 1 menu" }
            val saleId = selfOrderRepository.appendItemsToTableOpenTabAndKds(
                tableId = tableId,
                tableName = table.name,
                newItems = drafts,
                employeeId = session.employeeId,
                cashierName = session.staffName,
                locationId = 1L,
                orderNote = "Pelayan: ${session.staffName} $note".trim()
            )
            writeJson(out, JSONObject().put("ok", true).put("sale_id", saleId).put("message", "Order terkirim ke Dapur & Open Tab ${table.name}!").toString())
        }.onFailure { err ->
            writeText(out, "400 Bad Request", "application/json", JSONObject().put("error", err.message).toString())
        }
    }

    private suspend fun handleWaiterBill(out: OutputStream, token: String?, body: String) {
        val session = waiterLanStateManager.validateToken(token)
        if (session == null) {
            writeText(out, "401 Unauthorized", "application/json", """{"error":"Unauthorized"}"""); return
        }
        val tableId = JSONObject(body).optLong("table_id", -1L)
        val table = dinnerTableRepository.getTableById(tableId)
        if (table == null) {
            writeText(out, "404 Not Found", "application/json", """{"error":"Meja tidak ditemukan"}"""); return
        }
        waiterLanStateManager.requestBill(table.dinnerTableId, table.name, session.staffName)
        writeJson(out, JSONObject().put("ok", true).put("message", "Permintaan bill ${table.name} dikirim ke kasir!").toString())
    }

    private suspend fun serveItemImage(out: OutputStream, itemId: Long?) {
        val path = itemId?.let { db.catalogDao().getItemById(it)?.imagePath }.orEmpty()
        val file = if (path.isNotBlank()) File(path) else null
        if (file == null || !file.exists()) {
            writeText(out, "404 Not Found", "text/plain", "No Image"); return
        }
        val bytes = file.readBytes()
        val header = "HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${bytes.size}\r\nCache-Control: max-age=300\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun buildCfdJson(): String {
        val snap = customerDisplayStateHolder.snapshot.value
        val itemsArr = JSONArray()
        snap.items.forEach {
            itemsArr.put(
                JSONObject()
                    .put("name", it.name)
                    .put("qty", it.quantity)
                    .put("total", ReceiptFormatter.formatMoney(it.lineTotal, snap.currencySymbol))
                    .put("mods", it.modifiersSummary)
            )
        }
        return JSONObject()
            .put("company", snap.companyName)
            .put("table", snap.tableName ?: snap.orderTypeLabel)
            .put("subtotal", ReceiptFormatter.formatMoney(snap.subtotal, snap.currencySymbol))
            .put("discount", ReceiptFormatter.formatMoney(snap.totalDiscount, snap.currencySymbol))
            .put("service_charge", ReceiptFormatter.formatMoney(snap.serviceCharge, snap.currencySymbol))
            .put("tax", ReceiptFormatter.formatMoney(snap.totalTax, snap.currencySymbol))
            .put("grand_total", ReceiptFormatter.formatMoney(snap.grandTotal, snap.currencySymbol))
            .put("change_due", ReceiptFormatter.formatMoney(snap.changeDue, snap.currencySymbol))
            .put("qris_amount", if (snap.activeQrisAmount > 0) ReceiptFormatter.formatMoney(snap.activeQrisAmount, snap.currencySymbol) else "")
            .put("qris_svg", snap.activeQrisSvg)
            .put("welcome", snap.welcomeMessage)
            .put("items", itemsArr)
            .toString()
    }

    private suspend fun buildSelfOrderHtml(tableId: Long): String {
        val cfg = configRepository.getStoreConfig()
        val tableName = dinnerTableRepository.getTableById(tableId)?.name ?: "Meja #$tableId"
        val portions = culinaryAnalyticsRepository.computePortionAvailabilityMap(1L)
        val menus = db.catalogDao().observeItemsWithStock(1L).first()
            .filter { it.item.itemKind == ItemKind.MENU_ITEM.code }
        val cards = menus.joinToString("\n") { e ->
            val rem = portions[e.item.itemId]
            val soldOut = rem != null && rem <= 0
            val badge = when {
                soldOut -> "<span class='badge out'>Habis</span>"
                rem != null -> "<span class='badge ok'>Sisa $rem porsi</span>"
                else -> ""
            }
            val img = if (e.item.imagePath.isNotBlank()) "<img src='/api/item-image/${e.item.itemId}' class='thumb'/>" else ""
            val btn = if (soldOut) "<button disabled>Habis</button>" else "<button onclick='add(${e.item.itemId},\"${e.item.name.replace("\"", "")}\",${e.item.unitPrice})'>+ Tambah</button>"
            "<div class='card'>$img<div class='meta'><b>${e.item.name}</b>$badge<div class='price'>${ReceiptFormatter.formatMoney(e.item.unitPrice, cfg.currencySymbol)}</div></div>$btn</div>"
        }
        return """
            <!doctype html><html><head><meta charset='utf-8'/><meta name='viewport' content='width=device-width,initial-scale=1'/>
            <title>${cfg.companyName} - $tableName</title>
            <style>
            body{font-family:-apple-system,sans-serif;background:#fff;color:#111827;margin:0;padding:16px;max-width:560px;margin:auto}
            h2{margin:0 0 4px} .sub{color:#6b7280;font-size:13px;margin-bottom:14px}
            .card{display:flex;align-items:center;gap:12px;border:1px solid #e5e7eb;border-radius:12px;padding:10px;margin-bottom:10px;background:#fff}
            .thumb{width:56px;height:56px;border-radius:8px;object-fit:cover;border:1px solid #e5e7eb}
            .meta{flex:1} .price{font-weight:700;margin-top:4px}
            .badge{font-size:11px;padding:2px 6px;border-radius:6px;margin-left:6px;border:1px solid #e5e7eb}
            .badge.ok{color:#16a34a;background:#ecfdf5} .badge.out{color:#dc2626;background:#fef2f2}
            button{background:#111827;color:#fff;border:none;border-radius:8px;padding:8px 12px;font-weight:600;cursor:pointer}
            button:disabled{background:#e5e7eb;color:#9ca3af;cursor:not-allowed}
            input{width:100%;box-sizing:border-box;padding:10px;border:1px solid #e5e7eb;border-radius:8px;margin:6px 0}
            #bar{position:sticky;bottom:0;background:#fff;border-top:1px solid #e5e7eb;padding:12px 0;margin-top:16px}
            </style></head><body>
            <h2>${cfg.companyName}</h2><div class='sub'>Self-Order • $tableName</div>
            <input id='cname' placeholder='Nama Anda (opsional)'/>
            <input id='cnote' placeholder='Catatan pesanan (mis. sambal pisah)'/>
            $cards
            <div id='bar'><div id='summary'>Keranjang kosong</div><button style='width:100%;margin-top:8px' onclick='submitOrder()'>Kirim Pesanan ke Dapur</button></div>
            <script>
            const cart={};
            function add(id,name,price){cart[id]=cart[id]||{item_id:id,name,price,quantity:0};cart[id].quantity++;render();}
            function render(){const arr=Object.values(cart);const tot=arr.reduce((s,i)=>s+i.price*i.quantity,0);document.getElementById('summary').innerText=arr.length?arr.map(i=>i.quantity+'x '+i.name).join(', ')+' — Total Rp'+tot.toLocaleString('id-ID'):'Keranjang kosong';}
            async function submitOrder(){const items=Object.values(cart);if(!items.length)return alert('Pilih menu dulu');
            const r=await fetch('/api/order',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({table_id:$tableId,customer_name:document.getElementById('cname').value,order_note:document.getElementById('cnote').value,items})});
            const j=await r.json();if(j.ok){alert('Pesanan berhasil dikirim!');location.reload();}else alert(j.error||'Gagal');}
            </script></body></html>
        """.trimIndent()
    }

    private fun buildCfdHtml(): String = """
        <!doctype html><html><head><meta charset='utf-8'/><meta name='viewport' content='width=device-width,initial-scale=1'/>
        <title>Customer Display</title>
        <style>
        body{font-family:-apple-system,sans-serif;background:#fff;color:#111827;margin:0;padding:24px;max-width:720px;margin:auto}
        .box{border:1px solid #e5e7eb;border-radius:14px;padding:18px;margin-top:14px}
        .row{display:flex;justify-content:space-between;padding:6px 0;border-bottom:1px solid #f3f4f6}
        .tot{font-size:26px;font-weight:800;margin-top:12px;display:flex;justify-content:space-between}
        #qris{text-align:center;margin-top:16px} #qris svg{width:240px;height:240px;border:1px solid #e5e7eb;border-radius:12px}
        </style></head><body>
        <h1 id='co' style='margin:0'>OpenSourcePOS</h1><div id='tbl' style='color:#6b7280'></div>
        <div id='qris'></div>
        <div class='box' id='items'>Selamat Datang!</div>
        <div class='tot'><span>TOTAL</span><span id='gt'>Rp0</span></div>
        <script>
        async function poll(){try{const r=await fetch('/api/cfd');const d=await r.json();
        document.getElementById('co').innerText=d.company;document.getElementById('tbl').innerText=d.table;document.getElementById('gt').innerText=d.grand_total;
        document.getElementById('items').innerHTML=d.items.length?d.items.map(i=>'<div class=row><span>'+i.qty+'x '+i.name+'</span><b>'+i.total+'</b></div>').join(''):'<div style="text-align:center;padding:32px;color:#6b7280">'+d.welcome+'</div>';
        document.getElementById('qris').innerHTML=d.qris_svg?'<div class=box><b>Scan QRIS: '+d.qris_amount+'</b><br/>'+d.qris_svg+'</div>':'';}catch(e){}}
        poll();setInterval(poll,1500);
        </script></body></html>
    """.trimIndent()

    private fun buildWaiterWebHtml(): String = """
        <!doctype html><html><head><meta charset='utf-8'/><meta name='viewport' content='width=device-width,initial-scale=1'/>
        <title>Waiter Handheld</title>
        <style>
        body{font-family:-apple-system,sans-serif;background:#fff;color:#111827;margin:0;padding:16px;max-width:560px;margin:auto}
        .card{border:1px solid #e5e7eb;border-radius:12px;padding:12px;margin-bottom:10px}
        input,button{width:100%;box-sizing:border-box;padding:10px;border-radius:8px;margin-top:6px}
        input{border:1px solid #e5e7eb} button{background:#111827;color:#fff;border:none;font-weight:600}
        </style></head><body>
        <h2>Waiter Handheld (LAN)</h2>
        <div id='auth' class='card'>
        <input id='u' placeholder='Username (mis. admin)'/><input id='p' type='password' placeholder='Password'/>
        <button onclick='doLogin()'>Masuk Pelayan</button></div>
        <div id='app' style='display:none'>
        <div id='ready' class='card'></div>
        <div id='tables'></div>
        <div id='menu'></div>
        </div>
        <script>
        let tok='',selTable=null;
        async function doLogin(){const r=await fetch('/api/waiter/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:u.value,password:p.value})});
        const j=await r.json();if(!j.token)return alert(j.error||'Gagal');tok=j.token;auth.style.display='none';app.style.display='block';load();}
        async function load(){const h={'X-Waiter-Token':tok};
        const ts=await(await fetch('/api/waiter/tables',{headers:h})).json();
        const rd=await(await fetch('/api/waiter/ready',{headers:h})).json();
        ready.innerHTML='<b>Siap Saji (KDS):</b> '+(rd.length?rd.map(x=>x.table_name+': '+x.items_summary).join(' | '):'Belum ada');
        tables.innerHTML=ts.map(t=>'<div class=card><b>'+t.name+'</b> ('+(t.occupied?'Terisi':'Kosong')+') <button onclick="reqBill('+t.table_id+')">Minta Bill</button></div>').join('');}
        async function reqBill(id){const r=await fetch('/api/waiter/request-bill',{method:'POST',headers:{'Content-Type':'application/json','X-Waiter-Token':tok},body:JSON.stringify({table_id:id})});const j=await r.json();alert(j.message||'OK');}
        </script></body></html>
    """.trimIndent()

    private fun writeHtml(out: OutputStream, html: String) = writeText(out, "200 OK", "text/html; charset=utf-8", html)
    private fun writeJson(out: OutputStream, json: String) = writeText(out, "200 OK", "application/json; charset=utf-8", json)

    private fun writeText(out: OutputStream, status: String, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    companion object {
        fun detectLocalIpv4Address(): String = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress }
                ?.hostAddress ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }
}
