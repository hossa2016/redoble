package com.hossa.redoble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetsModelTest {
    @Test fun copyClosesTheOpenLayer() {
        val m = WidgetsModel()
        m.toggleLayer("title"); assertEquals("title", m.state.value.layer)
        m.copy(42)
        assertEquals(42, m.state.value.copy); assertNull("Otra copia: la capa abierta se cierra", m.state.value.layer)
    }

    @Test fun toggleOpensAndCloses() {
        val m = WidgetsModel()
        m.toggleLayer("artist"); m.toggleLayer("artist")
        assertNull(m.state.value.layer)
        m.filter("musica"); assertEquals("musica", m.state.value.filter)
    }

    @Test fun styleTabChanges() {
        val m = StyleModel()
        assertEquals("estilo", m.state.value.tab)
        m.tab("fondo"); assertEquals("fondo", m.state.value.tab)
    }
}
