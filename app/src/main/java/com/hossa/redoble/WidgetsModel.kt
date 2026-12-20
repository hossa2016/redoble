package com.hossa.redoble

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Estado de la pantalla de Widgets y de las fichas: el filtro de la lista, la copia elegida
 * (aspecto y capas por copia) y la capa abierta en «Mi widget». Vive en un ViewModel, así que
 * sobrevive a un cambio de tema u orientación. La pantalla lo observa y redibuja solo las
 * tarjetas que dependen de lo que cambió (ver [MainActivity.observeWidgetsState]).
 */
class WidgetsModel : ViewModel() {
    data class State(val filter: String = "todos", val copy: Int = -1, val layer: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun filter(f: String) = _state.update { it.copy(filter = f) }
    /** Otra copia: cambian su aspecto y sus capas, y se cierra la capa que estaba abierta. */
    fun copy(id: Int) = _state.update { it.copy(copy = id, layer = null) }
    fun layer(id: String?) = _state.update { it.copy(layer = id) }
    /** Abre la capa, o la cierra si ya estaba abierta. */
    fun toggleLayer(id: String) = _state.update { it.copy(layer = if (it.layer == id) null else id) }
}
