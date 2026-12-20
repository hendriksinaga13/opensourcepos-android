package org.opensourcepos.android.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "ospos_session")

class SessionPreferences(private val context: Context) {

    private object Keys {
        val LOGGED_IN_EMPLOYEE_ID = longPreferencesKey("logged_in_employee_id")
        val ACTIVE_LOCATION_ID = longPreferencesKey("active_location_id")
    }

    val loggedInEmployeeId: Flow<Long?> = context.sessionDataStore.data.map { prefs ->
        prefs[Keys.LOGGED_IN_EMPLOYEE_ID]
    }

    val activeLocationId: Flow<Long> = context.sessionDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_LOCATION_ID] ?: 1L
    }

    suspend fun setLoggedInEmployee(employeeId: Long?) {
        context.sessionDataStore.edit { prefs ->
            if (employeeId == null) {
                prefs.remove(Keys.LOGGED_IN_EMPLOYEE_ID)
            } else {
                prefs[Keys.LOGGED_IN_EMPLOYEE_ID] = employeeId
            }
        }
    }

    suspend fun setActiveLocation(locationId: Long) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_LOCATION_ID] = locationId
        }
    }
}
