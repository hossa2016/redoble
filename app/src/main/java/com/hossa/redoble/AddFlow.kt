package com.hossa.redoble

import android.app.AppOpsManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process

/**
 * Un solo flujo para agregar un widget desde la app (antes había tres que se pisaban
 * y abrían dos hojas seguidas):
 *  1. En Xiaomi/HyperOS se revisa ANTES el permiso «Accesos directos en la pantalla de inicio».
 *     Si falta, se explica y se abren los permisos; al volver se reintenta solo.
 *  2. Se pide al launcher y se espera: «Esperando a tu pantalla de inicio…».
 *  3. Si aparece, «¡Listo!»; si a los pocos segundos no pasó nada, el plan B a mano.
 */
object AddFlow {
    /** ¿Es un teléfono Xiaomi, Redmi o POCO (HyperOS / MIUI)? */
    fun isXiaomi(): Boolean = Build.MANUFACTURER.lowercase().let { it.contains("xiaomi") || it.contains("redmi") || it.contains("poco") }

    /** Nombre de la marca para los textos («Tu Xiaomi», «Tu Samsung»…). */
    fun brand(): String = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }.ifBlank { "teléfono" }

    /**
     * Permiso de Xiaomi para poner cosas en el inicio (operación interna 10017).
     * true = dado, false = falta, null = no se pudo saber (otros teléfonos o versiones).
     */
    /** Valor crudo del permiso de Xiaomi (para el diagnóstico); -1 si no se pudo leer. */
    var lastOp = -1; private set

    fun xiaomiShortcutAllowed(ctx: Context): Boolean? {
        if (!isXiaomi()) return null
        return try {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val m = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            when ((m.invoke(ops, 10017, Process.myUid(), ctx.packageName) as Int).also { lastOp = it }) {
                AppOpsManager.MODE_ALLOWED -> true
                AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> false
                else -> null  // «preguntar» u otro valor de HyperOS: se intenta igual
            }
        } catch (e: Throwable) { null }
    }

    /** Permiso de Xiaomi «Mostrar en la pantalla de bloqueo» (op 10020). Null si no es Xiaomi o no se sabe. */
    fun xiaomiLockscreenAllowed(ctx: Context): Boolean? = xiaomiOp(ctx, 10020)
    /** Permiso de Xiaomi «Abrir ventanas nuevas mientras se ejecuta en segundo plano» (op 10021). */
    fun xiaomiBackgroundAllowed(ctx: Context): Boolean? = xiaomiOp(ctx, 10021)
    private fun xiaomiOp(ctx: Context, op: Int): Boolean? {
        if (!isXiaomi()) return null
        return try {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val m = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            when (m.invoke(ops, op, Process.myUid(), ctx.packageName) as Int) {
                AppOpsManager.MODE_ALLOWED -> true
                AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> false
                else -> null
            }
        } catch (e: Throwable) { null }
    }

    fun count(ctx: Context, cls: Class<*>): Int = try {
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, cls)).size
    } catch (e: Exception) { 0 }
}

/** Nombre visible de un widget por su clase (para «¡Listo! Glassbloom · Apps está en tu pantalla»). */
internal fun MainActivity.widgetName(cls: Class<*>): String =
    WidgetCatalog.ALL.firstOrNull { it.cls == cls }?.let { I18n.tr(this, it.name) } ?: "Glassbloom"

/** Agrega un widget (el flujo completo). Devuelve false si el teléfono no lo admite desde la app. */
internal fun MainActivity.addWidget(cls: Class<*>, force: Boolean = false): Boolean {
    // Una carpeta de apps: primero, cuál
    if (cls == FoldersWidget::class.java && Picks.expected(this, "folders") == 0 && !PlacedWidgets.expecting(this)) { askFolder { id -> Picks.expect(this, "folders", id); addWidget(cls, force) }; return true }
    if (addingCls != null) return true  // ya hay un intento esperando
    val mgr = AppWidgetManager.getInstance(this)
    if (!mgr.isRequestPinAppWidgetSupported) { showManualSteps(cls, unsupported = true); return false }
    if (!force && AddFlow.xiaomiShortcutAllowed(this) == false) { pendingPin = cls; showShortcutPermission(cls); return false }
    val before = AddFlow.count(this, cls)
    val ok = try { mgr.requestPinAppWidget(ComponentName(this, cls), null, null) } catch (e: Exception) { false }
    if (!ok) { showManualSteps(cls, unsupported = true); return false }
    pendingPin = null
    addingCls = cls
    val started = Now.ms()
    addStartedAt = started; addBefore = before
    val pausedBefore = pausedAt
    // Espera visible, con «Cancelar» (N-4)
    actionBar("Esperando a tu pantalla de inicio…", "Cancelar", 30_000) { addingCls = null }
    fun check(n: Int) {
        onUiDelayed(1000) {
            if (addingCls != cls) return@onUiDelayed
            val now = AddFlow.count(this, cls)
            if (now > before || pausedAt <= pausedBefore && Now.ms() - started > 4000 || n >= 30) addingCls = null
            when {
                now > before -> { putBackArrived(cls); hideActionBar(); toast(I18n.tr(this, "¡Listo! {} está en tu pantalla").replace("{}", widgetName(cls))); build() }
                // Salió la ventana del launcher (Glassbloom pasó a segundo plano): se espera sin molestar
                pausedAt > pausedBefore -> if (n < 30) check(n + 1) else addingCls = null
                Now.ms() - started > 4000 -> { hideActionBar(); showManualSteps(cls, unsupported = false) }
                else -> check(n + 1)
            }
        }
    }
    check(0)
    return true
}

/** Si el sistema todavía no le avisó al widget nuevo, se arma aquí y se redibuja. */
private fun MainActivity.putBackArrived(cls: Class<*>) {
    if (PlacedWidgets.claim(this, cls, Kit.ids(this, cls))) { val app = applicationContext; io.execute { WidgetUpdates.updateAll(app) } }
}

/** Antes de intentar en Xiaomi: el permiso que falta, en 3 pasos y con su botón. */
internal fun MainActivity.showShortcutPermission(cls: Class<*>) {
    ui.sheet(I18n.tr(this, "Un permiso de {} para agregar widgets").replace("{}", AddFlow.brand()),
        "Para que Glassbloom ponga el widget en tu inicio, HyperOS pide un permiso aparte.\n\n" +
        "1. Toca «Abrir permisos».\n" +
        "2. Entra a «Otros permisos».\n" +
        "3. Activa «Accesos directos en la pantalla de inicio».\n\n" +
        "Al volver, Glassbloom lo agrega solo.",
        actions = listOf("Abrir permisos" to { openMiuiPermissions() },
            "Ponerlo a mano" to { pendingPin = null; showManualSteps(cls, unsupported = false) },
            "Ahora no" to { pendingPin = null }),
        dismissLabel = null).setOnCancelListener { pendingPin = null }
}

/** Plan B: los pasos para ponerlo a mano (una sola hoja). */
internal fun MainActivity.showManualSteps(cls: Class<*>, unsupported: Boolean) {
    val name = widgetName(cls)
    val head = if (unsupported) I18n.tr(this, "Tu teléfono no deja agregarlo desde la app. Hazlo así:")
        else I18n.tr(this, "No apareció. Puede faltar un permiso o hacerlo a mano:")
    val steps = I18n.tr(this, "1. Mantén presionado un espacio vacío de la pantalla de inicio.\n" +
        "2. Toca Widgets.\n3. Baja hasta «Glassbloom» (en Xiaomi está al final, en «Apps con widgets»).\n" +
        "4. Elige «{}» y arrástralo.").replace("{}", name)
    val actions = ArrayList<Pair<String, () -> Unit>>()
    if (!unsupported && AddFlow.isXiaomi()) actions += "Revisar el permiso" to { pendingPin = cls; openMiuiPermissions() }
    ui.sheet(I18n.tr(this, "Agregar {}").replace("{}", name), "$head\n\n$steps", actions = actions, dismissLabel = "Listo")
}

internal fun MainActivity.openMiuiPermissions() {
    val tries = listOf(
        Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter",
            "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", packageName),
        Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", packageName),
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
    for (i in tries) { try { startActivity(i); return } catch (e: Exception) { ErrorLog.quiet(e, "AddFlow:136") } }
}

/** Al volver de los permisos: si quedó un widget pendiente y ya hay permiso, se reintenta solo. */
internal fun MainActivity.retryPendingPin() {
    // Al volver de la ventana del inicio: se revisa una vez y se suelta la espera (no quedan 30 s bloqueados)
    addingCls?.let { c ->
        if (pausedAt > addStartedAt) onUiDelayed(1200) {
            if (addingCls != c) return@onUiDelayed
            addingCls = null; hideActionBar()
            if (AddFlow.count(this, c) > addBefore) { putBackArrived(c); toast(I18n.tr(this, "¡Listo! {} está en tu pantalla").replace("{}", widgetName(c))); build() }
        }
    }
    val cls = pendingPin ?: return
    if (AddFlow.xiaomiShortcutAllowed(this) == false) return
    pendingPin = null
    onUiDelayed(400) { addWidget(cls) }
}
