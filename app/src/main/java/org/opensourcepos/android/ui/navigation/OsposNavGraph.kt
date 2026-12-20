package org.opensourcepos.android.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.opensourcepos.android.di.AppContainer
import org.opensourcepos.android.ui.screens.AttributesScreen
import org.opensourcepos.android.ui.screens.BackupExportScreen
import org.opensourcepos.android.ui.screens.CashupScreen
import org.opensourcepos.android.ui.screens.ConfigScreen
import org.opensourcepos.android.ui.screens.CustomersScreen
import org.opensourcepos.android.ui.screens.DashboardScreen
import org.opensourcepos.android.ui.screens.DinnerTablesScreen
import org.opensourcepos.android.ui.screens.EmployeesScreen
import org.opensourcepos.android.ui.screens.ExpensesScreen
import org.opensourcepos.android.ui.screens.GiftcardsScreen
import org.opensourcepos.android.ui.screens.ItemKitsScreen
import org.opensourcepos.android.ui.screens.ItemsScreen
import org.opensourcepos.android.ui.screens.KdsScreen
import org.opensourcepos.android.ui.screens.LoginScreen
import org.opensourcepos.android.ui.screens.ModifiersScreen
import org.opensourcepos.android.ui.screens.OjolOrdersScreen
import org.opensourcepos.android.ui.screens.PosRegisterScreen
import org.opensourcepos.android.ui.screens.ReceivablesScreen
import org.opensourcepos.android.ui.screens.ReceivingsScreen
import org.opensourcepos.android.ui.screens.RecipesScreen
import org.opensourcepos.android.ui.screens.ReportsScreen
import org.opensourcepos.android.ui.screens.StockOpnameScreen
import org.opensourcepos.android.ui.screens.StockTransfersScreen
import org.opensourcepos.android.ui.screens.SuppliersScreen
import org.opensourcepos.android.ui.screens.SyncScreen
import org.opensourcepos.android.ui.screens.TaxConfigScreen
import org.opensourcepos.android.ui.viewmodel.BackupExportViewModel
import org.opensourcepos.android.ui.viewmodel.CatalogViewModel
import org.opensourcepos.android.ui.viewmodel.CulinaryMenuViewModel
import org.opensourcepos.android.ui.viewmodel.InventoryOpsViewModel
import org.opensourcepos.android.ui.viewmodel.KdsViewModel
import org.opensourcepos.android.ui.viewmodel.LoyaltyAndTableViewModel
import org.opensourcepos.android.ui.viewmodel.OjolViewModel
import org.opensourcepos.android.ui.viewmodel.OperationsViewModel
import org.opensourcepos.android.ui.viewmodel.Phase2CatalogViewModel
import org.opensourcepos.android.ui.viewmodel.PosViewModel
import org.opensourcepos.android.ui.viewmodel.ReceivablesViewModel
import org.opensourcepos.android.ui.viewmodel.SessionViewModel
import org.opensourcepos.android.ui.viewmodel.SyncAndPrinterViewModel
import org.opensourcepos.android.ui.viewmodel.TableOpsViewModel

object Routes {
    const val DASHBOARD = "dashboard"
    const val POS = "pos"
    const val ITEMS = "items"
    const val ITEM_KITS = "item_kits"
    const val ATTRIBUTES = "attributes"
    const val TAXES = "taxes"
    const val GIFTCARDS = "giftcards"
    const val DINNER_TABLES = "dinner_tables"
    const val KDS = "kds"
    const val OJOL_ORDERS = "ojol_orders"
    const val SELF_ORDER = "self_order"
    const val WAITING_LIST = "waiting_list"
    const val RESERVATIONS = "reservations"
    const val CULINARY_ANALYTICS = "culinary_analytics"
    const val PROMOS = "promos"
    const val STAFF_SHIFTS = "staff_shifts"
    const val SECURITY_AUDIT = "security_audit"
    const val MODIFIERS = "modifiers"
    const val RECIPES = "recipes"
    const val CUSTOMERS = "customers"
    const val SUPPLIERS = "suppliers"
    const val RECEIVINGS = "receivings"
    const val STOCK_TRANSFERS = "stock_transfers"
    const val STOCK_OPNAME = "stock_opname"
    const val RECEIVABLES = "receivables"
    const val EXPENSES = "expenses"
    const val CASHUP = "cashup"
    const val REPORTS = "reports"
    const val EMPLOYEES = "employees"
    const val SYNC = "sync"
    const val BACKUP_EXPORT = "backup_export"
    const val CONFIG = "config"
}

@Composable
fun OsposAppRoot(container: AppContainer) {
    val sessionViewModel: SessionViewModel = viewModel(factory = SessionViewModel.factory(container))
    val sessionState by sessionViewModel.uiState.collectAsState()
    val storeConfig by sessionViewModel.storeConfig.collectAsState()
    val stockLocations by sessionViewModel.stockLocations.collectAsState()
    val activeLocationId by sessionViewModel.activeLocationId.collectAsState()
    var inWaiterClientMode by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    if (!sessionState.isReady) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (inWaiterClientMode) {
        val waiterVm: org.opensourcepos.android.ui.viewmodel.WaiterClientViewModel = viewModel(
            factory = org.opensourcepos.android.ui.viewmodel.WaiterClientViewModel.factory(container)
        )
        org.opensourcepos.android.ui.screens.WaiterClientScreen(
            viewModel = waiterVm,
            onBack = { inWaiterClientMode = false }
        )
        return
    }

    val currentUser = sessionState.currentUser
    if (currentUser == null) {
        LoginScreen(
            uiState = sessionState,
            onLogin = sessionViewModel::login,
            onOpenWaiterMode = { inWaiterClientMode = true }
        )
        return
    }

    val navController = rememberNavController()
    val posViewModel: PosViewModel = viewModel(
        factory = PosViewModel.factory(container, sessionViewModel.activeLocationId)
    )
    val catalogViewModel: CatalogViewModel = viewModel(
        factory = CatalogViewModel.factory(container, sessionViewModel.activeLocationId)
    )
    val operationsViewModel: OperationsViewModel = viewModel(
        factory = OperationsViewModel.factory(container, sessionViewModel.activeLocationId)
    )
    val phase2CatalogViewModel: Phase2CatalogViewModel = viewModel(
        factory = Phase2CatalogViewModel.factory(container)
    )
    val loyaltyAndTableViewModel: LoyaltyAndTableViewModel = viewModel(
        factory = LoyaltyAndTableViewModel.factory(container)
    )
    val syncAndPrinterViewModel: SyncAndPrinterViewModel = viewModel(
        factory = SyncAndPrinterViewModel.factory(container)
    )
    val inventoryOpsViewModel: InventoryOpsViewModel = viewModel(
        factory = InventoryOpsViewModel.factory(container)
    )
    val receivablesViewModel: ReceivablesViewModel = viewModel(
        factory = ReceivablesViewModel.factory(container)
    )
    val backupExportViewModel: BackupExportViewModel = viewModel(
        factory = BackupExportViewModel.factory(container)
    )
    val culinaryMenuViewModel: CulinaryMenuViewModel = viewModel(
        factory = CulinaryMenuViewModel.factory(container)
    )
    val kdsViewModel: KdsViewModel = viewModel(
        factory = KdsViewModel.factory(container)
    )
    val tableOpsViewModel: TableOpsViewModel = viewModel(
        factory = TableOpsViewModel.factory(container)
    )
    val ojolViewModel: OjolViewModel = viewModel(
        factory = OjolViewModel.factory(container)
    )

    NavHost(navController = navController, startDestination = Routes.DASHBOARD) {
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                user = currentUser,
                config = storeConfig,
                operationsViewModel = operationsViewModel,
                onNavigate = { route -> navController.navigate(route) },
                onLogout = sessionViewModel::logout
            )
        }
        composable(Routes.POS) {
            PosRegisterScreen(
                employeeId = currentUser.personId,
                cashierName = currentUser.fullName,
                config = storeConfig,
                viewModel = posViewModel,
                syncAndPrinterViewModel = syncAndPrinterViewModel,
                kdsViewModel = kdsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.ITEMS) {
            ItemsScreen(
                employeeId = currentUser.personId,
                config = storeConfig,
                viewModel = catalogViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.ITEM_KITS) {
            ItemKitsScreen(
                config = storeConfig,
                catalogViewModel = catalogViewModel,
                phase2ViewModel = phase2CatalogViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.ATTRIBUTES) {
            AttributesScreen(
                phase2ViewModel = phase2CatalogViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.TAXES) {
            TaxConfigScreen(
                phase2ViewModel = phase2CatalogViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.GIFTCARDS) {
            GiftcardsScreen(
                config = storeConfig,
                viewModel = loyaltyAndTableViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.DINNER_TABLES) {
            org.opensourcepos.android.ui.screens.TableFloorPlanScreen(
                config = storeConfig,
                tableOpsViewModel = tableOpsViewModel,
                onOpenTableInPos = { tableId ->
                    val tbl = loyaltyAndTableViewModel.dinnerTables.value.firstOrNull { it.dinnerTableId == tableId }
                    val openSale = tableOpsViewModel.tablesWithOpenTabs.value
                        .firstOrNull { it.table.dinnerTableId == tableId }?.openSale
                    if (openSale != null) {
                        posViewModel.resumeSuspendedSale(openSale.saleId)
                    } else {
                        posViewModel.selectDinnerTable(tbl)
                    }
                    navController.navigate(Routes.POS)
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.KDS) {
            KdsScreen(
                kdsViewModel = kdsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.OJOL_ORDERS) {
            OjolOrdersScreen(
                employeeId = currentUser.personId,
                cashierName = currentUser.fullName,
                activeLocationId = activeLocationId,
                config = storeConfig,
                ojolViewModel = ojolViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SELF_ORDER) {
            val vm: org.opensourcepos.android.ui.viewmodel.SelfOrderViewModel = viewModel(
                factory = org.opensourcepos.android.ui.viewmodel.SelfOrderViewModel.factory(container)
            )
            val firstMenuId = posViewModel.itemsWithStock.collectAsState().value.firstOrNull()?.item?.itemId ?: 0L
            org.opensourcepos.android.ui.screens.SelfOrderHubScreen(
                employeeId = currentUser.personId,
                cashierName = currentUser.fullName,
                activeLocationId = activeLocationId,
                firstMenuItemId = firstMenuId,
                config = storeConfig,
                viewModel = vm,
                onSaveConfig = { cfg -> operationsViewModel.saveStoreConfig(cfg) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.WAITING_LIST) {
            val vm: org.opensourcepos.android.ui.viewmodel.WaitingListViewModel = viewModel(
                factory = org.opensourcepos.android.ui.viewmodel.WaitingListViewModel.factory(container)
            )
            org.opensourcepos.android.ui.screens.WaitingListScreen(
                config = storeConfig,
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.RESERVATIONS) {
            val vm: org.opensourcepos.android.ui.viewmodel.ReservationAndCfdViewModel = viewModel(
                factory = org.opensourcepos.android.ui.viewmodel.ReservationAndCfdViewModel.factory(container)
            )
            org.opensourcepos.android.ui.screens.ReservationsAndCfdScreen(
                config = storeConfig,
                viewModel = vm,
                onCheckInToPos = { res ->
                    val tbl = loyaltyAndTableViewModel.dinnerTables.value.firstOrNull { it.dinnerTableId == res.tableId }
                    posViewModel.applyReservationCheckIn(tbl, res)
                    navController.navigate(Routes.POS)
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CULINARY_ANALYTICS) {
            val vm: org.opensourcepos.android.ui.viewmodel.CulinaryAnalyticsViewModel = viewModel(
                factory = org.opensourcepos.android.ui.viewmodel.CulinaryAnalyticsViewModel.factory(container)
            )
            org.opensourcepos.android.ui.screens.CulinaryAnalyticsScreen(
                activeLocationId = activeLocationId,
                config = storeConfig,
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.PROMOS) {
            val vm: org.opensourcepos.android.ui.viewmodel.EnterpriseOpsViewModel = viewModel(
                factory = org.opensourcepos.android.ui.viewmodel.EnterpriseOpsViewModel.factory(container)
            )
            org.opensourcepos.android.ui.screens.PromosScreen(
                config = storeConfig,
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.STAFF_SHIFTS) {
            val vm: org.opensourcepos.android.ui.viewmodel.EnterpriseOpsViewModel = viewModel(
                factory = org.opensourcepos.android.ui.viewmodel.EnterpriseOpsViewModel.factory(container)
            )
            org.opensourcepos.android.ui.screens.StaffShiftsScreen(
                employeeId = currentUser.personId,
                employeeName = currentUser.fullName,
                config = storeConfig,
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SECURITY_AUDIT) {
            val vm: org.opensourcepos.android.ui.viewmodel.EnterpriseOpsViewModel = viewModel(
                factory = org.opensourcepos.android.ui.viewmodel.EnterpriseOpsViewModel.factory(container)
            )
            org.opensourcepos.android.ui.screens.SecurityAuditScreen(
                config = storeConfig,
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.MODIFIERS) {
            ModifiersScreen(
                config = storeConfig,
                catalogViewModel = catalogViewModel,
                culinaryViewModel = culinaryMenuViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.RECIPES) {
            RecipesScreen(
                config = storeConfig,
                catalogViewModel = catalogViewModel,
                culinaryViewModel = culinaryMenuViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CUSTOMERS) {
            CustomersScreen(
                viewModel = catalogViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SUPPLIERS) {
            SuppliersScreen(
                viewModel = catalogViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.RECEIVINGS) {
            ReceivingsScreen(
                employeeId = currentUser.personId,
                config = storeConfig,
                catalogViewModel = catalogViewModel,
                operationsViewModel = operationsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.STOCK_TRANSFERS) {
            StockTransfersScreen(
                employeeId = currentUser.personId,
                locations = stockLocations,
                catalogViewModel = catalogViewModel,
                inventoryOpsViewModel = inventoryOpsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.STOCK_OPNAME) {
            StockOpnameScreen(
                employeeId = currentUser.personId,
                activeLocationId = activeLocationId,
                inventoryOpsViewModel = inventoryOpsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.RECEIVABLES) {
            ReceivablesScreen(
                employeeId = currentUser.personId,
                config = storeConfig,
                viewModel = receivablesViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.EXPENSES) {
            ExpensesScreen(
                employeeId = currentUser.personId,
                config = storeConfig,
                viewModel = operationsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CASHUP) {
            CashupScreen(
                employeeId = currentUser.personId,
                config = storeConfig,
                viewModel = operationsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.REPORTS) {
            ReportsScreen(
                config = storeConfig,
                viewModel = operationsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.EMPLOYEES) {
            EmployeesScreen(
                currentEmployeeId = currentUser.personId,
                viewModel = operationsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SYNC) {
            SyncScreen(
                config = storeConfig,
                activeLocationId = activeLocationId,
                viewModel = syncAndPrinterViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.BACKUP_EXPORT) {
            BackupExportScreen(
                activeLocationId = activeLocationId,
                viewModel = backupExportViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CONFIG) {
            ConfigScreen(
                config = storeConfig,
                locations = stockLocations,
                activeLocationId = activeLocationId,
                viewModel = operationsViewModel,
                syncAndPrinterViewModel = syncAndPrinterViewModel,
                loyaltyAndTableViewModel = loyaltyAndTableViewModel,
                culinaryMenuViewModel = culinaryMenuViewModel,
                onSelectLocation = sessionViewModel::selectLocation,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
