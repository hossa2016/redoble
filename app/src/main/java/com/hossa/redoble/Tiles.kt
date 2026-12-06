package com.hossa.redoble

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Botones de Prisma para el centro de control (accesos rápidos). */
object Tiles {
    /** (clase, nombre, ícono) de cada botón. */
    val ALL: List<Triple<Class<out TileService>, String, Int>> = listOf(
        Triple(SleepTile::class.java, "Dormir 30′", R.drawable.ic_moon),
        Triple(PlayTile::class.java, "Música", R.drawable.ic_music),
        Triple(ThemeTile::class.java, "Estilo de Prisma", R.drawable.ic_eye),
        Triple(PanelTile::class.java, "Panel de Prisma", R.drawable.ic_open),
        Triple(AlwaysOnTile::class.java, "Siempre activa", R.drawable.ic_tile_aod),
        Triple(LiquidTile::class.java, "Cristal Líquido", R.drawable.ic_tile_liquido))

    /** Siguiente estilo para todos los widgets. */
    fun nextTheme(ctx: Context) {
        Prefs.setTheme(ctx, (Prefs.theme(ctx) + 1) % Themes.ALL.size)
        Graphics.clearIcons()
        val app = ctx.applicationContext
        Thread { try { RockWidget.updateAll(app); Widgets.updateKind(app, Widgets.APPS) } catch (e: Exception) { } }.start()
    }

    /** Android 13+: pide al sistema agregar el botón (sale una ventana para confirmar). */
    fun requestAdd(a: MainActivity, cls: Class<out TileService>, name: String, icon: Int) {
        if (Build.VERSION.SDK_INT < 33) return
        try {
            val sbm = a.getSystemService(android.app.StatusBarManager::class.java)
            sbm.requestAddTileService(ComponentName(a, cls), I18n.tr(a, name), Icon.createWithResource(a, icon), a.mainExecutor) { r ->
                a.toast(when (r) {
                    android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Botón agregado"
                    android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Ese botón ya está"
                    else -> "No se agregó"
                })
            }
        } catch (e: Exception) { a.toast("Agrégalo desde Editar en el centro de control") }
    }

    fun refresh(ctx: Context) {
        ALL.forEach { (cls, _, _) -> try { TileService.requestListeningState(ctx, ComponentName(ctx, cls)) } catch (e: Exception) { } }
    }
}

abstract class PrismaTile : TileService() {
    abstract fun paint(t: Tile)
    override fun onStartListening() { qsTile?.let { try { paint(it); it.updateTile() } catch (e: Exception) { } } }
    protected fun sub(t: Tile, s: String?) { if (Build.VERSION.SDK_INT >= 29) t.subtitle = s }
}

class SleepTile : PrismaTile() {
    override fun paint(t: Tile) {
        val left = SleepTimer.left(this)
        t.state = if (left > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = I18n.tr(this, "Dormir")
        sub(t, if (left > 0) "$left min" else "30 min")
    }
    override fun onClick() { NewActions.handle(this, NewActions.SLEEP); onStartListening() }
}

class PlayTile : PrismaTile() {
    override fun paint(t: Tile) {
        val track = Player.nowTrack(this)
        t.state = if (track == null) Tile.STATE_INACTIVE else if (Player.playingNow(this)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = track?.first?.take(18) ?: I18n.tr(this, "Música")
        sub(t, track?.second?.take(18) ?: I18n.tr(this, "Nada sonando"))
    }
    override fun onClick() { Player.handle(this, Player.ACTION_PLAY_PAUSE); qsTile?.let { t -> t.state = if (t.state == Tile.STATE_ACTIVE) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE; t.updateTile() } }
}

class ThemeTile : PrismaTile() {
    override fun paint(t: Tile) {
        t.state = Tile.STATE_ACTIVE
        t.label = I18n.tr(this, "Estilo")
        sub(t, Themes.saved(this).name)
    }
    override fun onClick() { Tiles.nextTheme(this); onStartListening() }
}

class PanelTile : PrismaTile() {
    override fun paint(t: Tile) {
        t.state = if (Prefs.panelOn(this)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = I18n.tr(this, "Panel de Prisma")
    }
    @Suppress("DEPRECATION")
    override fun onClick() {
        val i = Intent(this, PanelOpenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
            else startActivityAndCollapse(i)
        } catch (e: Exception) { }
    }
}

/** Abre la pantalla siempre activa con la esfera de cristal. */
class AlwaysOnTile : PrismaTile() {
    override fun paint(t: Tile) {
        t.state = Tile.STATE_INACTIVE
        t.label = I18n.tr(this, "Siempre activa")
    }
    @Suppress("DEPRECATION")
    override fun onClick() {
        val i = AlwaysOnActivity.intent(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE))
            else startActivityAndCollapse(i)
        } catch (e: Exception) { }
    }
}

/** Pone o quita el estilo Cristal Líquido en los widgets (y vuelve al que había). */
class LiquidTile : PrismaTile() {
    override fun paint(t: Tile) {
        t.state = if (Prefs.theme(this) == Themes.LIQUIDO) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = I18n.tr(this, "Cristal Líquido")
    }
    override fun onClick() {
        val cur = Prefs.theme(this)
        if (cur == Themes.LIQUIDO) Prefs.setTheme(this, Prefs.prevTheme(this).takeIf { it != Themes.LIQUIDO } ?: 0)
        else { Prefs.setPrevTheme(this, cur); Prefs.setTheme(this, Themes.LIQUIDO) }
        Graphics.clearIcons()
        val app = applicationContext
        Thread { try { RockWidget.updateAll(app); Widgets.updateKind(app, Widgets.APPS) } catch (e: Exception) { } }.start()
        onStartListening()
    }
}
