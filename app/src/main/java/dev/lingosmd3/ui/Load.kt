package dev.lingosmd3.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lingosmd3.data.LingosException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val data: T, val refreshing: Boolean = false) : Load<T>
    data class Failed(val error: LingosException) : Load<Nothing>
}

/** Uniwersalny ViewModel „załaduj dane ekranu” z odświeżaniem w tle (stare dane zostają widoczne). */
class LoadViewModel<T>(private val loader: suspend () -> T) : ViewModel() {
    private val _state = MutableStateFlow<Load<T>>(Load.Loading)
    val state: StateFlow<Load<T>> = _state.asStateFlow()

    init { load() }

    fun load() {
        val current = _state.value
        _state.value = if (current is Load.Ok) current.copy(refreshing = true) else Load.Loading
        viewModelScope.launch {
            _state.value = try {
                Load.Ok(loader())
            } catch (e: CancellationException) {
                throw e
            } catch (e: LingosException) {
                if (current is Load.Ok && e !is dev.lingosmd3.data.NotAuthenticatedException) current.copy(refreshing = false) else Load.Failed(e)
            }
        }
    }
}
