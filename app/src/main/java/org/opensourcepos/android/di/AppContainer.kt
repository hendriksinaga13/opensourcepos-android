package org.opensourcepos.android.di

import android.content.Context
import org.opensourcepos.android.data.local.DatabaseSeeder
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.preferences.SessionPreferences
import org.opensourcepos.android.data.repository.AuthRepository
import org.opensourcepos.android.data.repository.CatalogRepository
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.FinanceAndReportRepository
import org.opensourcepos.android.data.repository.ReceivingRepository
import org.opensourcepos.android.data.repository.SalesRepository

class AppContainer(context: Context) {
    val database: OsposDatabase = OsposDatabase.getInstance(context)
    val seeder: DatabaseSeeder = DatabaseSeeder(database)
    val sessionPreferences: SessionPreferences = SessionPreferences(context)

    val authRepository: AuthRepository = AuthRepository(database)
    val configRepository: ConfigRepository = ConfigRepository(database)
    val catalogRepository: CatalogRepository = CatalogRepository(database)
    val salesRepository: SalesRepository = SalesRepository(database, configRepository)
    val receivingRepository: ReceivingRepository = ReceivingRepository(database)
    val financeAndReportRepository: FinanceAndReportRepository = FinanceAndReportRepository(database)
}
