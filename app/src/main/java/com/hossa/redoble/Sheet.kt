package com.hossa.redoble

import android.app.Dialog
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * Hoja inferior de Material 3 (BottomSheetDialog) con el estilo de las tarjetas de Glassbloom, en vez
 * de las ventanas del sistema que HyperOS pinta a su manera. Se cierra arrastrándola hacia abajo,
 * tocando fuera o con el gesto de atrás (con vista previa en Android 14+), y deja espacio para la
 * barra de navegación y el teclado.
 *
 * - [items]: lista para elegir una opción (se cierra al tocar).
 * - [actions]: botones; el primero es el principal.
 */
fun Ui.sheet(
    title: String?,
    message: CharSequence? = null,
    content: View? = null,
    items: List<String>? = null,
    onItem: ((Int) -> Unit)? = null,
    actions: List<Pair<String, () -> Unit>> = emptyList(),
    dismissLabel: String? = "Cancelar",
): Dialog {
    // Con el tema de la app aunque la llame una pantalla con otro tema (configurar widget, rescate)
    val d = BottomSheetDialog(android.view.ContextThemeWrapper(ctx, R.style.Theme_Redoble))
    val col = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(10), dp(22), dp(18))
    }
    // Asa para indicar que es una hoja
    col.addView(View(ctx).apply { background = rect(Ui.veil(0x40), 3f) },
        LinearLayout.LayoutParams(dp(36), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) })
    if (title != null) col.addView(text(title, condSemi, 21f, Ui.HEAD).apply { fitText(this, 21, 15) },
        LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
    if (message != null) col.addView(bodyText(message, Ui.MUTED, 16f).apply { setLineSpacing(0f, 1.15f) },
        LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    if (content != null) {
        (content.parent as? ViewGroup)?.removeView(content)
        col.addView(content, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
    }
    items?.forEachIndexed { i, label ->
        col.addView(text(label, cond, 18f, Ui.HEAD).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(52)
            setPadding(dp(12), 0, dp(12), 0)
            background = rowBg()
            isClickable = true
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                d.dismiss(); onItem?.invoke(i)
            }
        }, LinearLayout.LayoutParams(-1, -2))
    }
    actions.forEachIndexed { i, (label, act) ->
        val b = if (i == 0) primary(label) else secondary(label)
        b.setOnClickListener { d.dismiss(); act() }
        col.addView(b, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(if (i == 0) 10 else 8) })
    }
    if (dismissLabel != null) {
        val b = textButton(dismissLabel)
        b.setOnClickListener { d.dismiss() }
        col.addView(b, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(6) })
    }
    val box = NestedScrollView(ctx).apply { isFillViewport = false; addView(col) }
    d.setContentView(box)
    d.setCanceledOnTouchOutside(true)
    // El fondo es el de la hoja (llega hasta abajo, detrás de la barra de navegación) con el color de las tarjetas
    d.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.backgroundTintList =
        android.content.res.ColorStateList.valueOf(Ui.PLATE_TOP)
    d.behavior.apply {
        skipCollapsed = true                       // abre entera; al arrastrar se cierra, sin quedar a medias
        state = BottomSheetBehavior.STATE_EXPANDED
    }
    d.window?.apply {
        setDimAmount(0.55f)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
    I18n.translateTree(ctx, col)
    d.show()
    return d
}

/** Vibración corta al elegir algo (interruptores, segmentos, secciones). */
fun View.tick() {
    performHapticFeedback(
        if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
}
