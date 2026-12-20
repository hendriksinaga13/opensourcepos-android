package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.repository.LoggedInUser
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.model.OsposPermission
import org.opensourcepos.android.ui.components.KpiCard
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.navigation.Routes
import org.opensourcepos.android.ui.viewmodel.OperationsViewModel

private data class ModuleTile(
    val title: String,
    val route: String,
    val icon: ImageVector,
    val permission: OsposPermission,
    val primaryCulinary: Boolean = false
)

@Composable
fun DashboardScreen(
    user: LoggedInUser,
    config: StoreConfig,
    operationsViewModel: OperationsViewModel,
    onNavigate: (String) -> Unit,
    onLogout: () -> Unit
) {
    val activeCashup by operationsViewModel.activeCashup.collectAsState()
    val todayReport by operationsViewModel.reportSnapshot.collectAsState()

    LaunchedEffect(Unit) {
        operationsViewModel.loadReport(daysBack = 0)
    }

    val culinaryPrimary = listOf(
        ModuleTile("Kasir Kuliner", Routes.POS, Icons.Default.PointOfSale, OsposPermission.SALES, primaryCulinary = true),
        ModuleTile("Order Ojol (API)", Routes.OJOL_ORDERS, Icons.Default.DeliveryDining, OsposPermission.OJOL_ORDERS, primaryCulinary = true),
        ModuleTile("Meja & Denah", Routes.DINNER_TABLES, Icons.Default.TableRestaurant, OsposPermission.DINNER_TABLES, primaryCulinary = true),
        ModuleTile("Layar Dapur (KDS)", Routes.KDS, Icons.Default.Kitchen, OsposPermission.KDS, primaryCulinary = true),
        ModuleTile("QR Self-Order", Routes.SELF_ORDER, Icons.Default.RestaurantMenu, OsposPermission.SELF_ORDER, primaryCulinary = true),
        ModuleTile("Waiting List", Routes.WAITING_LIST, Icons.Default.Groups, OsposPermission.WAITING_LIST, primaryCulinary = true),
        ModuleTile("Reservasi & CFD", Routes.RESERVATIONS, Icons.Default.FactCheck, OsposPermission.RESERVATIONS, primaryCulinary = true),
        ModuleTile("Modifier & Topping", Routes.MODIFIERS, Icons.Default.Tune, OsposPermission.MODIFIERS, primaryCulinary = true),
        ModuleTile("Resep & BOM", Routes.RECIPES, Icons.Default.MenuBook, OsposPermission.RECIPES, primaryCulinary = true),
        ModuleTile("Paket Combo", Routes.ITEM_KITS, Icons.Default.Inventory, OsposPermission.ITEM_KITS, primaryCulinary = true)
    ).filter { user.hasPermission(it.permission) }

    val backofficeModules = listOf(
        ModuleTile("Analitik Kuliner", Routes.CULINARY_ANALYTICS, Icons.Default.Assessment, OsposPermission.CULINARY_ANALYTICS),
        ModuleTile("Promo & Voucher", Routes.PROMOS, Icons.Default.Percent, OsposPermission.PROMOS),
        ModuleTile("Absensi & Tips", Routes.STAFF_SHIFTS, Icons.Default.Badge, OsposPermission.STAFF_SHIFTS),
        ModuleTile("Keamanan & PIN", Routes.SECURITY_AUDIT, Icons.Default.Settings, OsposPermission.SECURITY_AUDIT),
        ModuleTile("Menu & Bahan Baku", Routes.ITEMS, Icons.Default.Inventory2, OsposPermission.ITEMS),
        ModuleTile("Pelanggan", Routes.CUSTOMERS, Icons.Default.Groups, OsposPermission.CUSTOMERS),
        ModuleTile("Pemasok", Routes.SUPPLIERS, Icons.Default.LocalShipping, OsposPermission.SUPPLIERS),
        ModuleTile("Penerimaan", Routes.RECEIVINGS, Icons.Default.MoveToInbox, OsposPermission.RECEIVINGS),
        ModuleTile("Transfer Stok", Routes.STOCK_TRANSFERS, Icons.Default.SwapHoriz, OsposPermission.STOCK_TRANSFERS),
        ModuleTile("Stock Opname", Routes.STOCK_OPNAME, Icons.Default.FactCheck, OsposPermission.STOCK_OPNAME),
        ModuleTile("Piutang Tempo", Routes.RECEIVABLES, Icons.Default.RequestQuote, OsposPermission.RECEIVABLES),
        ModuleTile("Pengeluaran", Routes.EXPENSES, Icons.AutoMirrored.Filled.ReceiptLong, OsposPermission.EXPENSES),
        ModuleTile("Cashup / Shift", Routes.CASHUP, Icons.Default.AccountBalanceWallet, OsposPermission.CASHUPS),
        ModuleTile("Laporan & Grafik", Routes.REPORTS, Icons.Default.Assessment, OsposPermission.REPORTS),
        ModuleTile("Pajak & PB1", Routes.TAXES, Icons.Default.Percent, OsposPermission.TAXES),
        ModuleTile("Giftcards", Routes.GIFTCARDS, Icons.Default.CardGiftcard, OsposPermission.GIFTCARDS),
        ModuleTile("Atribut", Routes.ATTRIBUTES, Icons.Default.Tune, OsposPermission.ATTRIBUTES),
        ModuleTile("Karyawan", Routes.EMPLOYEES, Icons.Default.Badge, OsposPermission.EMPLOYEES),
        ModuleTile("Sinkronisasi", Routes.SYNC, Icons.Default.CloudSync, OsposPermission.SYNC),
        ModuleTile("Backup & Export", Routes.BACKUP_EXPORT, Icons.Default.Backup, OsposPermission.BACKUP_EXPORT),
        ModuleTile("Konfigurasi", Routes.CONFIG, Icons.Default.Settings, OsposPermission.CONFIG)
    ).filter { user.hasPermission(it.permission) }

    val allModules = culinaryPrimary + backofficeModules

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            OsposTopBar(
                title = config.companyName,
                subtitle = "Kasir: ${user.fullName} (${user.username})",
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Keluar")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiCard(
                    title = "Penjualan Hari Ini",
                    value = ReceiptFormatter.formatMoney(
                        todayReport?.salesSummary?.grandTotal ?: 0.0,
                        config.currencySymbol
                    ),
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Status Shift",
                    value = if (activeCashup != null) "TERBUKA" else "TERTUTUP",
                    accentColor = if (activeCashup != null) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiCard(
                    title = "Transaksi Hari Ini",
                    value = "${todayReport?.salesSummary?.transactionCount ?: 0}",
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Stok Menipis",
                    value = "${todayReport?.lowStockItems?.size ?: 0} item",
                    accentColor = if ((todayReport?.lowStockItems?.size ?: 0) > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "OPERASIONAL KULINER & BACKOFFICE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(allModules) { tile ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .clickable { onNavigate(tile.route) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (tile.primaryCulinary) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = tile.title,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = tile.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (tile.primaryCulinary) FontWeight.SemiBold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
