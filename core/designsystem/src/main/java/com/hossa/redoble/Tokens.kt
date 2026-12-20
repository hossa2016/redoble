package com.hossa.redoble

/**
 * Tokens del design system de la app (no de los widgets, que usan LiquidGlass).
 * `DesignTokensTest` vigila que el código use solo estos valores en márgenes, rellenos,
 * duraciones y tamaños de letra: un valor nuevo se agrega aquí, a propósito, o no se usa.
 */
object Tokens {
    /** Espacios en dp para márgenes y rellenos: pasos de 2 hasta 24 y algunos grandes. */
    val SPACE = setOf(2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 28, 32, 36, 48, 72)

    /** Duraciones de animación en ms. */
    object Motion {
        const val PRESS = 80L      // respuesta al tocar
        const val FAST = 180L      // aparecer, cambiar de estado
        const val BASE = 250L      // cambio de pantalla o de tarjeta
        const val EMPHASIS = 320L  // celebración (rebote)
        const val SLOW = 1200L     // pulso lento
    }

    /** Escala tipográfica en sp (de nota pequeña a número grande). */
    val TEXT_SP = setOf(12f, 13f, 14f, 15f, 16f, 17f, 18f, 19f, 20f, 21f, 22f, 24f, 26f, 30f, 34f, 54f)
}
