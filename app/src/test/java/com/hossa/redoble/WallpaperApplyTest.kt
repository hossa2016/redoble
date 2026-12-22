package com.hossa.redoble

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/**
 * «Aplicar» un fondo fijo (del tema, desvanecido, fijo o foto) pregunta dónde ponerlo:
 * inicio, bloqueo o ambas. La hoja se abre encima de la vista previa a pantalla completa.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class WallpaperApplyTest {
    private fun texts(v: View, out: MutableList<TextView> = mutableListOf()): List<TextView> {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    @Test fun applyAsksWhere() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.setOnboarded(ctx, true)
        Prefs.setWallStyle(ctx, "fade")
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.openFullPreview()
        ShadowLooper.idleMainLooper()
        val preview = ShadowDialog.getLatestDialog()
        val apply = texts(preview.window!!.decorView).first { it.text.toString() in setOf("Aplicar", "Apply", "Aplicar ") }
        apply.performClick()
        ShadowLooper.idleMainLooper()
        val sheet = ShadowDialog.getLatestDialog()
        assertTrue("Aplicar no abrió la hoja", sheet is BottomSheetDialog && sheet.isShowing)
        val labels = texts(sheet.window!!.decorView).map { it.text.toString() }
        assertTrue("Faltan las opciones: $labels", labels.any { it == "Pantalla de bloqueo" || it == "Lock screen" } &&
            labels.any { it == "Ambas" || it == "Both" })
    }
}
