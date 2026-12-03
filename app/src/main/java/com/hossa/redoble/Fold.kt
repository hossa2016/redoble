package com.hossa.redoble

import android.animation.LayoutTransition
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

// Secciones plegables: tocar el título abre o cierra la tarjeta.
// Cerradas muestran solo el título y un resumen (por ejemplo, el tema elegido).

internal fun MainActivity.fold(card: View, key: String, summary: String? = null): View {
    val c = card as? LinearLayout ?: return card
    val title = c.getChildAt(0) as? LinearLayout ?: return card
    if (summary != null && title.findViewWithTag<View>("hint") == null) {
        title.findViewWithTag<LinearLayout>("titleCol")?.addView(ui.hintText(summary).apply {
            // Algo pendiente (sin ciudad, sin permiso): en color de acento, como invitación
            if (summary.endsWith("›")) setTextColor(ui.accentText)
        })
    }
    // Flecha dibujada en dp (no en letra): no se corta con letra grande del sistema
    val chev = android.widget.ImageView(this).apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO;
        setImageResource(R.drawable.ic_chevron)
        imageTintList = android.content.res.ColorStateList.valueOf(Ui.MUTED)
        scaleType = android.widget.ImageView.ScaleType.CENTER
    }
    title.addView(chev, LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)).apply { marginStart = ui.dp(4) })
    title.minimumHeight = ui.dp(48)
    title.isClickable = true
    title.background = ui.rowBg()

    // Lo que ya estaba oculto dentro de la sección sigue oculto al abrirla
    val wasHidden = HashSet<View>()
    for (i in 1 until c.childCount) c.getChildAt(i).let { if (it.visibility != View.VISIBLE) wasHidden.add(it) }

    fun show(open: Boolean, animate: Boolean) {
        for (i in 1 until c.childCount) {
            val v = c.getChildAt(i)
            if (open) {
                v.visibility = if (v in wasHidden) View.GONE else View.VISIBLE
            } else {
                if (v.visibility == View.VISIBLE) wasHidden.remove(v) else wasHidden.add(v)
                v.visibility = View.GONE
            }
        }
        (title.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.bottomMargin = if (open) ui.dp(14) else 0
            title.layoutParams = it
        }
        // La rayita de acento solo marca la sección abierta
        title.getChildAt(0)?.animate()?.alpha(if (open) 1f else 0f)?.setDuration(if (animate) 180 else 0)?.start()
        val angle = if (open) -90f else 90f
        if (animate) chev.animate().rotation(angle).setDuration(180).start() else chev.rotation = angle
        val name = title.findViewWithTag<android.widget.TextView>("titleText")?.text ?: ""
        title.contentDescription = "$name, " + if (open) "abierto, toca para cerrar" else "cerrado, toca para abrir"
    }

    var open = key in openSections
    if (!open) show(false, false) else show(true, false)
    c.layoutTransition = LayoutTransition().apply { setDuration(180) }
    folds[key] = { o -> if (o != open) { open = o; show(o, true) } }
    title.setOnClickListener {
        title.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        open = !open
        if (open) {
            // Solo una abierta a la vez: se cierra la que estaba abierta
            openSections.filter { it != key }.forEach { folds[it]?.invoke(false) }
            openSections.clear(); openSections.add(key)
        } else openSections.remove(key)
        Prefs.setOpenSections(this, openSections)
        show(open, true)
        // Al cerrarse una de arriba, la que se abre sube: se lleva su título a la vista
        if (open) scroll?.let { sv ->
            sv.postDelayed({
                val top = c.top - ui.dp(8)
                if (top < sv.scrollY || top > sv.scrollY + sv.height / 2) sv.smoothScrollTo(0, top.coerceAtLeast(0))
            }, 230)
        }
    }
    return c
}
