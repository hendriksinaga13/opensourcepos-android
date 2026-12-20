package org.opensourcepos.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opensourcepos.android.data.local.entity.StockLocationEntity
import org.opensourcepos.android.data.repository.LoggedInUser
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.di.AppContainer

data class SessionUiState(
    val isReady: Boolean = false,
    val currentUser: LoggedInUser? = null,
    val loginError: String? = null,
    val isLoggingIn: Boolean = false
)

class SessionViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionUiState())
    val uiState: StateFlow<SessionUiState> = _uiState.asStateFlow()

    val storeConfig: StateFlow<StoreConfig> = container.configRepository.observeStoreConfig()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StoreConfig())

    val stockLocations: StateFlow<List<StockLocationEntity>> =
        container.configRepository.observeStockLocations()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeLocationId: StateFlow<Long> = container.sessionPreferences.activeLocationId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1L)

    init {
        viewModelScope.launch {
            container.seeder.seedIfNeeded()
            container.sessionPreferences.loggedInEmployeeId.collect { savedId ->
                val user = savedId?.let { container.authRepository.loadUserById(it) }
                _uiState.value = _uiState.value.copy(
                    isReady = true,
                    currentUser = user
                )
            }
        }
    }

    fun login(username: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoggingIn = true, loginError = null)
            container.seeder.seedIfNeeded()
            val result = container.authRepository.login(username, password)
            result.fold(
                onSuccess = { user ->
                    container.sessionPreferences.setLoggedInEmployee(user.personId)
                    _uiState.value = SessionUiState(
                        isReady = true,
                        currentUser = user,
                        loginError = null,
                        isLoggingIn = false
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isLoggingIn = false,
                        loginError = err.message ?: "Login gagal"
                    )
                }
            )
        }
    }

    fun logout() {
        viewModelScope.launch {
            container.sessionPreferences.setLoggedInEmployee(null)
            _uiState.value = _uiState.value.copy(currentUser = null, loginError = null)
        }
    }

    fun selectLocation(locationId: Long) {
        viewModelScope.launch {
            container.sessionPreferences.setActiveLocation(locationId)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SessionViewModel(container) as T
            }
    }
}
