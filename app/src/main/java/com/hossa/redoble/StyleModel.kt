package com.hossa.redoble

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Estado de la pantalla de Estilo: qué pestaña se ve. Cambiar de pestaña reemplaza solo su
 * contenido y marca la pestaña (la vista previa fija de arriba no se rehace).
 * Cambiar el tema, el acento o el fondo sí rehace la pantalla: cambian los colores de toda la app.
 */
class StyleModel : ViewModel() {
    data class State(val tab: String = "estilo")

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun tab(id: String) = _state.update { it.copy(tab = id) }
}
