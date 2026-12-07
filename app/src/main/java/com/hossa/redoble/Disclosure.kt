package com.hossa.redoble

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

/** Aviso claro antes de mandar a «Acceso a notificaciones» (lo pide Google Play). */
fun Activity.askNotificationAccess(ui: Ui) {
    ui.sheet("Antes de dar el permiso",
        I18n.tr(this, "Android lo llama «Acceso a notificaciones», pero Prisma Widgets solo lo usa para ver la canción que suena: título, artista, carátula y los botones ⏮ ⏯ ⏭.") + "\n\n" +
        I18n.tr(this, "No lee, no guarda y no envía tus notificaciones ni tus mensajes. Puedes quitar el permiso cuando quieras.") +
        (if (fromStore()) "" else "\n\n" +
        I18n.tr(this, "Si instalaste Prisma desde un archivo y Android dice «Ajuste restringido»: abre Ajustes › Apps › Prisma Widgets, toca ⋮ (arriba a la derecha) › «Permitir ajustes restringidos» y vuelve a intentarlo.")),
        actions = listOf("Continuar" to {
            try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            catch (e: Exception) {
                Toast.makeText(this, I18n.tr(this, "Busca «Acceso a notificaciones» en Ajustes y activa Prisma Widgets."), Toast.LENGTH_LONG).show()
            }
        }), dismissLabel = "Ahora no")
}

/** ¿Se instaló desde Google Play? (entonces no aplican los «ajustes restringidos» de Android 13+) */
internal fun android.content.Context.fromStore(): Boolean = try {
    val src = if (android.os.Build.VERSION.SDK_INT >= 30) packageManager.getInstallSourceInfo(packageName).installingPackageName
        else @Suppress("DEPRECATION") packageManager.getInstallerPackageName(packageName)
    src == "com.android.vending"
} catch (e: Exception) { false }
