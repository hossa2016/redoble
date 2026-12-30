package com.hossa.redoble

import android.app.Activity
import android.content.Context
import android.os.Build
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * Glassbloom Plus (docs/PLAY_STORE.md §7): pago único que desbloquea las funciones premium.
 *
 * Por ahora el muro de pago está APAGADO ([paywallOn] = BuildConfig.PLUS_PAYWALL = false): todo
 * sigue gratis para todos. El cobro ya está integrado para encenderlo sin otra versión grande
 * cuando la app tenga buenas reseñas en Play. Lo que desbloquearía está en [Feature].
 */
object Plus {
    /** Id del producto en Play Console (Productos › Productos integrados en la aplicación). */
    const val PRODUCT = "glassbloom_plus"
    const val TRIAL_MS = 3 * 24 * 60 * 60 * 1000L

    /** Lo que desbloquea Plus. Lo demás (estilo Líquido, unos 6 widgets, «Completa tu HyperOS») es siempre gratis. */
    enum class Feature { ALL_SCENES, MUSIC_WALLPAPER, SONG_COLORS_ANY_SCENE, DEPTH, YEAR_POSTER, DREAM_FACES, ICON_STYLES }

    /** Muro de pago encendido o no (se puede cambiar en las pruebas). */
    @Volatile var paywallOn = false   // la app lo fija al arrancar con BuildConfig.PLUS_PAYWALL

    /** ¿Puede usar esta función? Con el muro apagado, siempre sí. */
    @Suppress("UNUSED_PARAMETER")
    fun has(ctx: Context, f: Feature, now: Long = System.currentTimeMillis()): Boolean =
        !paywallOn || Prefs.plusOwned(ctx) || trialLeft(ctx, now) > 0

    /** Milisegundos que le quedan a la prueba de 3 días (0 si no empezó o ya terminó). */
    fun trialLeft(ctx: Context, now: Long = System.currentTimeMillis()): Long {
        val start = Prefs.plusTrialStart(ctx); if (start <= 0L) return 0L
        return (start + TRIAL_MS - now).coerceAtLeast(0L)
    }

    /** Empieza la prueba una sola vez (pagos únicos: Play no tiene prueba, la lleva la app). */
    fun startTrial(ctx: Context, now: Long = System.currentTimeMillis()): Boolean {
        if (Prefs.plusTrialStart(ctx) > 0L) return false
        Prefs.setPlusTrialStart(ctx, now); return true
    }

    /** ¿La app vino de Google Play? En el APK de GitHub no hay cobro (Play no está detrás). */
    fun fromPlay(ctx: Context): Boolean = try {
        val inst = if (Build.VERSION.SDK_INT >= 30) ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
            else @Suppress("DEPRECATION") ctx.packageManager.getInstallerPackageName(ctx.packageName)
        inst == "com.android.vending"
    } catch (e: Exception) { false }

    /** Lee la compra desde una lista de Play: dueño si Plus está comprado (no pendiente). */
    fun ownsPlus(purchases: List<Purchase>): Boolean = purchases.any {
        @Suppress("DEPRECATION") val ids = it.products
        PRODUCT in ids && it.purchaseState == Purchase.PurchaseState.PURCHASED
    }
}

/** Conexión con Google Play Billing. Solo se usa si la app vino de Play. */
object Billing {
    // El oyente de compras queda dentro del módulo: la app no ve tipos de la librería de Google
    private val listener = PurchasesUpdatedListener { r, purchases -> onPurchasesUpdated(r, purchases) }
    @Volatile private var client: BillingClient? = null
    @Volatile private var app: Context? = null

    /** Se llama al abrir la app: conecta (una vez) y revisa las compras (también restaura en otro teléfono). */
    fun start(ctx: Context) {
        if (!Plus.fromPlay(ctx)) return
        val c = client ?: synchronized(this) {
            client ?: BillingClient.newBuilder(ctx.applicationContext)
                .setListener(listener)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build().also { client = it; app = ctx.applicationContext }
        }
        if (c.isReady) { refresh(); return }
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) { if (r.responseCode == BillingClient.BillingResponseCode.OK) refresh() }
            override fun onBillingServiceDisconnected() { }
        })
    }

    private fun refresh() {
        val c = client ?: return
        c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { r, list ->
            // Lista completa de lo que tiene: si Plus ya no está (reembolso), se quita
            if (r.responseCode == BillingClient.BillingResponseCode.OK) { app?.let { Prefs.setPlusOwned(it, Plus.ownsPlus(list)) }; handle(list) }
        }
    }

    /** Abre la compra de Plus de Play. Devuelve false si no se puede (APK de GitHub o sin conexión con Play). */
    fun buy(a: Activity): Boolean {
        val c = client?.takeIf { it.isReady } ?: return false
        val q = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(Plus.PRODUCT).setProductType(BillingClient.ProductType.INAPP).build())).build()
        c.queryProductDetailsAsync(q) { r, res ->
            val pd = res.productDetailsList.firstOrNull() ?: return@queryProductDetailsAsync
            if (r.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
                BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).build())).build()
            a.runOnUiThread { try { c.launchBillingFlow(a, flow) } catch (e: Exception) { ErrorLog.quiet(e, "Billing.buy") } }
        }
        return true
    }

    /** Precio de Plus en la moneda del usuario (de Play). [done] se llama en otro hilo, solo si hay precio. */
    fun price(done: (String) -> Unit) {
        val c = client?.takeIf { it.isReady } ?: return
        val q = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(Plus.PRODUCT).setProductType(BillingClient.ProductType.INAPP).build())).build()
        c.queryProductDetailsAsync(q) { r, res ->
            if (r.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            @Suppress("DEPRECATION")
            res.productDetailsList.firstOrNull()?.oneTimePurchaseOfferDetails?.formattedPrice?.let(done)
        }
    }

    private fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
        if (r.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) handle(purchases)
    }

    /** Guarda si es dueño y confirma las compras nuevas (Play las devuelve si no se confirman en 3 días). */
    private fun handle(list: List<Purchase>) {
        val ctx = app ?: return
        // Aquí solo se marca como dueño (las compras recién hechas); quitarlo lo decide refresh() con la lista completa
        if (Plus.ownsPlus(list)) Prefs.setPlusOwned(ctx, true)
        val c = client ?: return
        list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }.forEach { p ->
            c.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
        }
    }
}
