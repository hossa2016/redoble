package com.hossa.redoble

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reglas de Glassbloom Plus: con el muro apagado todo es gratis; encendido, compra o prueba de 3 días. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlusTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val day = 24 * 60 * 60 * 1000L

    @Before fun reset() { Prefs.setPlusOwned(ctx, false); Prefs.setPlusTrialStart(ctx, 0L) }
    @After fun restore() { Plus.paywallOn = BuildConfig.PLUS_PAYWALL }

    /** Mientras el muro esté apagado (lanzamiento), nadie pierde nada. */
    @Test fun paywallIsOffForLaunch() {
        assertFalse("El muro de pago debe ir apagado hasta decidir encenderlo", BuildConfig.PLUS_PAYWALL)
        Plus.paywallOn = false
        Plus.Feature.values().forEach { assertTrue(it.name, Plus.has(ctx, it)) }
    }

    @Test fun paywallOnLocksUntilBought() {
        Plus.paywallOn = true
        assertFalse(Plus.has(ctx, Plus.Feature.DEPTH))
        Prefs.setPlusOwned(ctx, true)
        assertTrue(Plus.has(ctx, Plus.Feature.DEPTH))
    }

    @Test fun trialLastsThreeDaysAndStartsOnce() {
        Plus.paywallOn = true
        val t0 = 1_800_000_000_000L
        assertTrue(Plus.startTrial(ctx, t0))
        assertFalse("La prueba no se puede reiniciar", Plus.startTrial(ctx, t0 + 5 * day))
        assertTrue(Plus.has(ctx, Plus.Feature.ALL_SCENES, t0 + 2 * day))
        assertEquals(day, Plus.trialLeft(ctx, t0 + 2 * day))
        assertFalse(Plus.has(ctx, Plus.Feature.ALL_SCENES, t0 + 3 * day + 1))
    }

    /** En las pruebas la app no viene de Play: no hay cobro ni conexión con Billing. */
    @Test fun sideloadedHasNoBilling() {
        assertFalse(Plus.fromPlay(ctx))
        Billing.start(ctx)   // no debe fallar ni conectar
    }
}
