package com.hossa.redoble

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle

/**
 * «Editar» un widget desde el inicio (Android 12+, widgets con aspecto propio): abre su ficha en
 * la app con esa copia elegida. Al poner el widget no se muestra (configuration_optional); en
 * Android 9–11, que la abren siempre al ponerlo, solo acepta y se cierra.
 */
class LookConfig : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID && Build.VERSION.SDK_INT >= 31) {
            val kind = try {
                AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className
                    ?.let { cn -> WidgetCatalog.ALL.firstOrNull { it.cls.name == cn }?.id }
            } catch (e: Exception) { ErrorLog.quiet(e, "LookConfig"); null }
            if (kind != null) startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("ficha", kind).putExtra("lookCopy", id))
        }
        finish()
    }
}
