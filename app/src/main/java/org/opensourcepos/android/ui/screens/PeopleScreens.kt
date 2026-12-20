package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.local.dao.CustomerWithPerson
import org.opensourcepos.android.data.local.dao.EmployeeWithPerson
import org.opensourcepos.android.data.local.dao.SupplierWithPerson
import org.opensourcepos.android.domain.model.OsposPermission
import org.opensourcepos.android.domain.model.SupplierCategory
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.viewmodel.CatalogViewModel
import org.opensourcepos.android.ui.viewmodel.OperationsViewModel

@Composable
fun CustomersScreen(
    viewModel: CatalogViewModel,
    onBack: () -> Unit
) {
    val customers by viewModel.customers.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<CustomerWithPerson?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Pelanggan", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = null; showDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Pelanggan")
            }
        }
    ) { padding ->
        if (customers.isEmpty()) {
            EmptyStateView(Icons.Default.Groups, "Belum ada pelanggan", Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(customers, key = { it.customer.personId }) { item ->
                    Card {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.person.fullName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${item.person.phoneNumber.ifBlank { "-" }} • Diskon: ${item.customer.discountPercent}% • ${if (item.customer.taxable == 1) "Kena Pajak" else "Bebas Pajak"}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = { editing = item; showDialog = true }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = { viewModel.deleteCustomer(item.customer.personId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        var firstName by remember { mutableStateOf(editing?.person?.firstName ?: "") }
        var lastName by remember { mutableStateOf(editing?.person?.lastName ?: "") }
        var phone by remember { mutableStateOf(editing?.person?.phoneNumber ?: "") }
        var email by remember { mutableStateOf(editing?.person?.email ?: "") }
        var address by remember { mutableStateOf(editing?.person?.address1 ?: "") }
        var company by remember { mutableStateOf(editing?.customer?.companyName ?: "") }
        var discount by remember { mutableStateOf(editing?.customer?.discountPercent?.toString() ?: "0") }
        var taxable by remember { mutableStateOf(editing?.customer?.taxable != 0) }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editing == null) "Tambah Pelanggan" else "Edit Pelanggan") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(firstName, { firstName = it }, label = { Text("Nama Depan*") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(lastName, { lastName = it }, label = { Text("Nama Belakang") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(company, { company = it }, label = { Text("Perusahaan") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it }, label = { Text("Telepon") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(address, { address = it }, label = { Text("Alamat") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        discount, { discount = it },
                        label = { Text("Diskon Default (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Kena Pajak (Taxable)")
                        Switch(checked = taxable, onCheckedChange = { taxable = it })
                    }
                }
            },
            confirmButton = {
                Button(enabled = firstName.isNotBlank(), onClick = {
                    viewModel.saveCustomer(
                        editing?.customer?.personId, firstName, lastName, phone, email, address,
                        company, null, taxable, discount.toDoubleOrNull() ?: 0.0
                    )
                    showDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Batal") } }
        )
    }
}

@Composable
fun SuppliersScreen(
    viewModel: CatalogViewModel,
    onBack: () -> Unit
) {
    val suppliers by viewModel.suppliers.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<SupplierWithPerson?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Pemasok (Suppliers)", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = null; showDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Pemasok")
            }
        }
    ) { padding ->
        if (suppliers.isEmpty()) {
            EmptyStateView(Icons.Default.LocalShipping, "Belum ada pemasok", Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(suppliers, key = { it.supplier.personId }) { item ->
                    Card {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.supplier.companyName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${item.person.fullName} • ${SupplierCategory.fromCode(item.supplier.category).label}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(item.person.phoneNumber.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { editing = item; showDialog = true }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = { viewModel.deleteSupplier(item.supplier.personId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        var companyName by remember { mutableStateOf(editing?.supplier?.companyName ?: "") }
        var agencyName by remember { mutableStateOf(editing?.supplier?.agencyName ?: "") }
        var firstName by remember { mutableStateOf(editing?.person?.firstName ?: "") }
        var lastName by remember { mutableStateOf(editing?.person?.lastName ?: "") }
        var phone by remember { mutableStateOf(editing?.person?.phoneNumber ?: "") }
        var email by remember { mutableStateOf(editing?.person?.email ?: "") }
        var address by remember { mutableStateOf(editing?.person?.address1 ?: "") }
        var category by remember { mutableStateOf(SupplierCategory.fromCode(editing?.supplier?.category ?: 0)) }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editing == null) "Tambah Pemasok" else "Edit Pemasok") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(companyName, { companyName = it }, label = { Text("Nama Perusahaan*") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(agencyName, { agencyName = it }, label = { Text("Nama Agen") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(firstName, { firstName = it }, label = { Text("Kontak Nama Depan") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(lastName, { lastName = it }, label = { Text("Kontak Nama Belakang") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it }, label = { Text("Telepon") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(address, { address = it }, label = { Text("Alamat") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SupplierCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = companyName.isNotBlank(), onClick = {
                    viewModel.saveSupplier(
                        editing?.supplier?.personId, companyName, agencyName,
                        firstName, lastName, phone, email, address, category.code
                    )
                    showDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Batal") } }
        )
    }
}

@Composable
fun EmployeesScreen(
    currentEmployeeId: Long,
    viewModel: OperationsViewModel,
    onBack: () -> Unit
) {
    val employees by viewModel.employees.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<EmployeeWithPerson?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Karyawan & Hak Akses", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = null; showDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Karyawan")
            }
        }
    ) { padding ->
        if (employees.isEmpty()) {
            EmptyStateView(Icons.Default.Badge, "Belum ada karyawan", Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(employees, key = { it.employee.personId }) { emp ->
                    Card {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(emp.person.fullName, fontWeight = FontWeight.SemiBold)
                                Text("Username: ${emp.employee.username}", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { editing = emp; showDialog = true }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit")
                            }
                            if (emp.employee.personId != currentEmployeeId) {
                                IconButton(onClick = { viewModel.deleteEmployee(emp.employee.personId) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hapus")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        val existingGrants by (editing?.let { viewModel.observeEmployeeGrants(it.employee.personId) }
            ?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList()) })
        var firstName by remember { mutableStateOf(editing?.person?.firstName ?: "") }
        var lastName by remember { mutableStateOf(editing?.person?.lastName ?: "") }
        var phone by remember { mutableStateOf(editing?.person?.phoneNumber ?: "") }
        var email by remember { mutableStateOf(editing?.person?.email ?: "") }
        var username by remember { mutableStateOf(editing?.employee?.username ?: "") }
        var password by remember { mutableStateOf("") }
        var selectedPermissions by remember(existingGrants) {
            mutableStateOf(
                if (editing == null) setOf(OsposPermission.SALES, OsposPermission.CUSTOMERS)
                else existingGrants.mapNotNull { OsposPermission.fromId(it) }.toSet()
            )
        }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editing == null) "Tambah Karyawan" else "Edit Karyawan") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(firstName, { firstName = it }, label = { Text("Nama Depan*") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(lastName, { lastName = it }, label = { Text("Nama Belakang") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(username, { username = it }, label = { Text("Username*") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        password, { password = it },
                        label = { Text(if (editing == null) "Password*" else "Password Baru (kosongkan jika tetap)") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(phone, { phone = it }, label = { Text("Telepon") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                    Text("Hak Akses Modul (RBAC)", fontWeight = FontWeight.SemiBold)
                    OsposPermission.entries.forEach { perm ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = perm in selectedPermissions,
                                onCheckedChange = { checked ->
                                    selectedPermissions = if (checked) selectedPermissions + perm else selectedPermissions - perm
                                }
                            )
                            Text(perm.label)
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = firstName.isNotBlank() && username.isNotBlank(), onClick = {
                    viewModel.saveEmployee(
                        editing?.employee?.personId, firstName, lastName, phone, email,
                        username, password.ifBlank { null }, selectedPermissions
                    )
                    showDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Batal") } }
        )
    }
}
