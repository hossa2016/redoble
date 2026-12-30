package com.hossa.redoble

import android.view.View
import android.widget.LinearLayout

/** Lo que desbloquea Glassbloom Plus, con el nombre que ve el usuario (mismo orden que Plus.Feature). */
internal val PLUS_FEATURES = listOf(
    Plus.Feature.ALL_SCENES to "Todos los escenarios",
    Plus.Feature.MUSIC_WALLPAPER to "El fondo que sigue la música",
    Plus.Feature.SONG_COLORS_ANY_SCENE to "Los colores de la canción con cualquier escenario",
    Plus.Feature.DEPTH to "Profundidad: la hora detrás de tu foto",
    Plus.Feature.YEAR_POSTER to "El afiche de tu año",
    Plus.Feature.DREAM_FACES to "Más esferas para el reloj en reposo",
    Plus.Feature.ICON_STYLES to "Estilos de íconos",
)

/** Subtítulo de la fila en Ajustes. */
internal fun plusStatus(a: MainActivity): String = I18n.tr(a, when {
    !Plus.paywallOn -> "Incluido gratis en el lanzamiento"
    Prefs.plusOwned(a) -> "Activo"
    Plus.trialLeft(a) > 0 -> "En prueba"
    else -> "Un solo pago"
})

/** Pantalla de Glassbloom Plus: qué incluye, qué es gratis siempre y cómo conseguirlo. */
internal fun MainActivity.plusPlate(): View {
    val card = ui.plateCard()
    val owned = Prefs.plusOwned(this)
    val left = Plus.trialLeft(this)
    card.addView(ui.sectionTitle("Glassbloom Plus", plusStatus(this)))
    card.addView(ui.note("Todo Glassbloom para siempre, con un solo pago. Sin suscripción y sin anuncios."))

    card.addView(ui.label("INCLUYE"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(16); bottomMargin = ui.dp(4) })
    PLUS_FEATURES.forEach { (_, name) ->
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            addView(ui.text("✓", ui.condSemi, 15f, ui.accentText), LinearLayout.LayoutParams(ui.dp(26), -2))
            addView(ui.text(I18n.tr(this@plusPlate, name), ui.cond, 15f, Ui.HEAD), LinearLayout.LayoutParams(0, -2, 1f))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    }

    card.addView(ui.label("SIEMPRE GRATIS"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(18); bottomMargin = ui.dp(4) })
    card.addView(ui.note("El estilo Líquido, «Completa tu HyperOS» con los colores de tu música, seis widgets y la revisión de tu pantalla. Sin anuncios."))

    fun lp(top: Int = 14) = LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(top) }
    when {
        !Plus.paywallOn -> card.addView(ui.note("Durante el lanzamiento todo está incluido gratis. Antes de que Plus llegue, te avisaremos dentro de la app."),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(18) })
        owned -> card.addView(ui.note("Ya tienes Glassbloom Plus. ¡Gracias por apoyar a la banda!"),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(18) })
        !Plus.fromPlay(this) -> card.addView(ui.note("La compra se hace en la versión de Google Play."),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(18) })
        else -> {
            if (left > 0) {
                val days = ((left + 86_399_999L) / 86_400_000L).toString()
                card.addView(ui.note(I18n.tr(this, "Te quedan {} días de prueba.").replace("{}", days)),
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(18) })
            }
            val buy = ui.primary("Comprar Glassbloom Plus")
            buy.setOnClickListener { if (!Billing.buy(this)) toast("No se pudo conectar con Google Play. Prueba de nuevo.") }
            card.addView(buy, lp(18))
            // Precio real de Play (en la moneda del usuario) cuando llegue
            Billing.price { p -> onUi { buy.text = I18n.tr(this, "Comprar Glassbloom Plus · {}").replace("{}", p) } }
            if (Prefs.plusTrialStart(this) <= 0L) card.addView(ui.secondary("Probar 3 días gratis").apply {
                setOnClickListener { if (Plus.startTrial(this@plusPlate)) { toast("¡Listo! Tienes Plus por 3 días"); build() } }
            }, lp(10))
            card.addView(ui.secondary("Restaurar mi compra").apply {
                setOnClickListener { Billing.start(this@plusPlate); toast("Revisando tus compras en Google Play…"); onUiDelayed(2500) { build() } }
            }, lp(10))
        }
    }
    return card
}
