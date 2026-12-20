package org.opensourcepos.android.di

import android.content.Context
import org.opensourcepos.android.data.hardware.BluetoothEscPosPrinter
import org.opensourcepos.android.data.hardware.NetworkEscPosPrinter
import org.opensourcepos.android.data.hardware.PrinterRouter
import org.opensourcepos.android.data.local.DatabaseSeeder
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.preferences.SessionPreferences
import org.opensourcepos.android.data.remote.OjolApiClient
import org.opensourcepos.android.data.remote.OkHttpOjolApiClient
import org.opensourcepos.android.data.remote.OkHttpOsposApiClient
import org.opensourcepos.android.data.remote.OkHttpQrisStatusApiClient
import org.opensourcepos.android.data.remote.OsposApiClient
import org.opensourcepos.android.data.remote.QrisStatusApiClient
import org.opensourcepos.android.data.repository.AttributeRepository
import org.opensourcepos.android.data.repository.AuthRepository
import org.opensourcepos.android.data.repository.BackupRestoreRepository
import org.opensourcepos.android.data.repository.CatalogRepository
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.DeliveryChannelRepository
import org.opensourcepos.android.data.repository.DinnerTableRepository
import org.opensourcepos.android.data.repository.FinanceAndReportRepository
import org.opensourcepos.android.data.repository.GiftcardRepository
import org.opensourcepos.android.data.repository.ItemKitRepository
import org.opensourcepos.android.data.repository.KdsRepository
import org.opensourcepos.android.data.repository.KotRepository
import org.opensourcepos.android.data.repository.ModifierRepository
import org.opensourcepos.android.data.repository.OjolOrderRepository
import org.opensourcepos.android.data.repository.ReceivableRepository
import org.opensourcepos.android.data.repository.ReceivingRepository
import org.opensourcepos.android.data.repository.RecipeRepository
import org.opensourcepos.android.data.repository.RewardsRepository
import org.opensourcepos.android.data.repository.SalesRepository
import org.opensourcepos.android.data.repository.StockOpnameRepository
import org.opensourcepos.android.data.repository.StockTransferRepository
import org.opensourcepos.android.data.repository.SyncRepository
import org.opensourcepos.android.data.repository.TableOperationsRepository
import org.opensourcepos.android.data.repository.TaxRepository

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: OsposDatabase = OsposDatabase.getInstance(context)
    val seeder: DatabaseSeeder = DatabaseSeeder(database)
    val sessionPreferences: SessionPreferences = SessionPreferences(context)

    // Hardware & Remote
    val bluetoothPrinter: BluetoothEscPosPrinter = BluetoothEscPosPrinter(context.applicationContext)
    val networkPrinter: NetworkEscPosPrinter = NetworkEscPosPrinter()
    val apiClient: OsposApiClient = OkHttpOsposApiClient()
    val ojolApiClient: OjolApiClient = OkHttpOjolApiClient()
    val qrisStatusApiClient: QrisStatusApiClient = OkHttpQrisStatusApiClient()

    // Phase 1 Repositories
    val authRepository: AuthRepository = AuthRepository(database)
    val configRepository: ConfigRepository = ConfigRepository(database)
    val catalogRepository: CatalogRepository = CatalogRepository(database)
    val receivingRepository: ReceivingRepository = ReceivingRepository(database)
    val financeAndReportRepository: FinanceAndReportRepository = FinanceAndReportRepository(database)

    // Multi-Printer Router
    val printerRouter: PrinterRouter = PrinterRouter(bluetoothPrinter, networkPrinter, configRepository)

    // Phase 2 Repositories
    val taxRepository: TaxRepository = TaxRepository(database)
    val itemKitRepository: ItemKitRepository = ItemKitRepository(database, taxRepository)
    val attributeRepository: AttributeRepository = AttributeRepository(database)
    val giftcardRepository: GiftcardRepository = GiftcardRepository(database)
    val rewardsRepository: RewardsRepository = RewardsRepository(database)
    val dinnerTableRepository: DinnerTableRepository = DinnerTableRepository(database)
    val syncRepository: SyncRepository = SyncRepository(database, configRepository, apiClient)

    // Phase 3 Repositories
    val stockTransferRepository: StockTransferRepository = StockTransferRepository(database)
    val stockOpnameRepository: StockOpnameRepository = StockOpnameRepository(database)
    val receivableRepository: ReceivableRepository = ReceivableRepository(database)
    val kotRepository: KotRepository = KotRepository(database)
    val backupRestoreRepository: BackupRestoreRepository =
        BackupRestoreRepository(appContext, database, configRepository)

    // Culinary F&B Repositories (v4)
    val modifierRepository: ModifierRepository = ModifierRepository(database)
    val recipeRepository: RecipeRepository = RecipeRepository(database)
    val deliveryChannelRepository: DeliveryChannelRepository = DeliveryChannelRepository(database)
    val kdsRepository: KdsRepository = KdsRepository(database)

    // SalesRepository wired with Phase 2, Phase 3 & Culinary repositories
    val salesRepository: SalesRepository = SalesRepository(
        db = database,
        configRepository = configRepository,
        giftcardRepository = giftcardRepository,
        rewardsRepository = rewardsRepository,
        dinnerTableRepository = dinnerTableRepository,
        syncRepository = syncRepository,
        receivableRepository = receivableRepository,
        recipeRepository = recipeRepository
    )

    val tableOperationsRepository: TableOperationsRepository =
        TableOperationsRepository(database, salesRepository, dinnerTableRepository)

    // Ojol API Incoming Order Hub Repository (v4.1)
    val ojolOrderRepository: OjolOrderRepository = OjolOrderRepository(
        db = database,
        ojolApiClient = ojolApiClient,
        deliveryChannelRepository = deliveryChannelRepository,
        kdsRepository = kdsRepository,
        salesRepository = salesRepository,
        printerRouter = printerRouter
    )

    // Enterprise Culinary v5.0 (Self-Order, Waiting List, Analytics, Reservations, CFD, Promos, Shifts, Security, Waiter LAN)
    val customerDisplayStateHolder = org.opensourcepos.android.data.hardware.CustomerDisplayStateHolder()
    val waiterLanStateManager = org.opensourcepos.android.data.remote.WaiterLanStateManager()
    val waiterLanApiClient: org.opensourcepos.android.data.remote.WaiterLanApiClient =
        org.opensourcepos.android.data.remote.OkHttpWaiterLanApiClient()

    val selfOrderRepository = org.opensourcepos.android.data.repository.SelfOrderRepository(
        db = database,
        configRepository = configRepository,
        dinnerTableRepository = dinnerTableRepository,
        salesRepository = salesRepository,
        kdsRepository = kdsRepository,
        printerRouter = printerRouter
    )
    val waitingListRepository = org.opensourcepos.android.data.repository.WaitingListRepository(
        db = database,
        dinnerTableRepository = dinnerTableRepository
    )
    val culinaryAnalyticsRepository = org.opensourcepos.android.data.repository.CulinaryAnalyticsRepository(database)
    val reservationRepository = org.opensourcepos.android.data.repository.ReservationRepository(
        db = database,
        dinnerTableRepository = dinnerTableRepository
    )
    val promoRepository = org.opensourcepos.android.data.repository.PromoRepository(database)
    val staffShiftRepository = org.opensourcepos.android.data.repository.StaffShiftRepository(database)
    val securityRepository = org.opensourcepos.android.data.repository.SecurityRepository(database, configRepository)

    val localSelfOrderHttpServer = org.opensourcepos.android.data.remote.LocalSelfOrderHttpServer(
        db = database,
        configRepository = configRepository,
        authRepository = authRepository,
        dinnerTableRepository = dinnerTableRepository,
        salesRepository = salesRepository,
        kdsRepository = kdsRepository,
        selfOrderRepository = selfOrderRepository,
        culinaryAnalyticsRepository = culinaryAnalyticsRepository,
        customerDisplayStateHolder = customerDisplayStateHolder,
        waiterLanStateManager = waiterLanStateManager
    )
}
