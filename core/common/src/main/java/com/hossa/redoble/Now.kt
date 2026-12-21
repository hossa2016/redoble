package com.hossa.redoble

import java.util.Calendar
import java.util.Date

/**
 * La hora de la app. En el teléfono es siempre la real; las pruebas de capturas la fijan con
 * [fixed] para que un widget que muestra la fecha dibuje lo mismo cualquier día.
 */
object Now {
    /** Solo para pruebas: un instante fijo (ms). null = la hora real. */
    @Volatile var fixed: Long? = null

    fun ms(): Long = fixed ?: System.currentTimeMillis()
    fun cal(): Calendar = Calendar.getInstance().apply { fixed?.let { timeInMillis = it } }
    fun date(): Date = Date(ms())
}
