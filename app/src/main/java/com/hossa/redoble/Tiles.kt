package com.hossa.redoble

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Botón del panel de control: abre la pantalla siempre activa con la esfera de cristal. */
class AlwaysOnTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let { it.state = Tile.STATE_INACTIVE; it.label = I18n.tr(this, "Siempre activa"); it.updateTile() }
    }

    override fun onClick() {
        super.onClick()
        val i = AlwaysOnActivity.intent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else open(i)
    }

    @Suppress("DEPRECATION")
    private fun open(i: android.content.Intent) = startActivityAndCollapse(i)
}

/** Botón del panel de control: pone o quita el estilo Cristal Líquido en los widgets. */
class LiquidTile : TileService() {
    override fun onStartListening() { super.onStartListening(); refresh() }

    override fun onClick() {
        super.onClick()
        val cur = Prefs.theme(this)
        if (cur == Themes.LIQUIDO) Prefs.setTheme(this, Prefs.prevTheme(this).takeIf { it != Themes.LIQUIDO } ?: 0)
        else { Prefs.setPrevTheme(this, cur); Prefs.setTheme(this, Themes.LIQUIDO) }
        try { RockWidget.updateAll(this) } catch (e: Exception) { }
        refresh()
    }

    private fun refresh() {
        val t = qsTile ?: return
        t.label = I18n.tr(this, "Cristal Líquido")
        t.state = if (Prefs.theme(this) == Themes.LIQUIDO) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.updateTile()
    }
}
