package com.hossa.redoble

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.Locale

/**
 * Ciudad del clima por ubicación aproximada (ACCESS_COARSE_LOCATION, nunca en segundo plano).
 * Se pide al tocar «Usar mi ubicación»; después, cada actualización del clima reutiliza la última
 * ubicación que el teléfono ya conoce (no enciende el GPS ni gasta batería extra) y cambia la ciudad
 * solo si te moviste más de [MOVE_KM].
 */
object Locate {
    private const val MOVE_KM = 8f
    private const val MAX_AGE_MS = 3 * 60 * 60_000L

    fun allowed(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun lm(ctx: Context) = ctx.getSystemService(LocationManager::class.java)

    /** La ubicación más reciente que el sistema ya tiene, sin pedir una nueva. */
    @SuppressLint("MissingPermission")
    fun last(ctx: Context): Location? {
        if (!allowed(ctx)) return null
        val m = lm(ctx) ?: return null
        return listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { p -> try { m.getLastKnownLocation(p) } catch (e: Exception) { null } }
            .maxByOrNull { it.time }
    }

    /** Pide una ubicación nueva (máx. 15 s); si no llega, usa la última conocida. Responde en el hilo principal. */
    @SuppressLint("MissingPermission")
    fun current(ctx: Context, done: (Location?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val m = lm(ctx)
        if (!allowed(ctx) || m == null) { done(null); return }
        var finished = false
        val finish = { l: Location? -> if (!finished) { finished = true; done(l ?: last(ctx)) } }
        val provider = when {
            Build.VERSION.SDK_INT >= 31 && m.hasProvider("fused") && m.isProviderEnabled("fused") -> "fused"
            m.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            m.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) { finish(null); return }
        main.postDelayed({ finish(null) }, 15_000)
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                m.getCurrentLocation(provider, null, ctx.mainExecutor) { l -> finish(l) }
            } else {
                @Suppress("DEPRECATION")
                m.requestSingleUpdate(provider, object : LocationListener {
                    override fun onLocationChanged(l: Location) = finish(l)
                    @Deprecated("API antigua") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
                    override fun onProviderEnabled(p: String) {}
                    override fun onProviderDisabled(p: String) {}
                }, Looper.getMainLooper())
            }
        } catch (e: Exception) { ErrorLog.quiet(e, "Locate.current"); finish(null) }
    }

    /** «Ciudad, País» desde las coordenadas con el geocodificador del teléfono. Fuera del hilo principal. */
    fun name(ctx: Context, lat: Double, lon: Double): String? = try {
        if (!Geocoder.isPresent()) null else {
            @Suppress("DEPRECATION")
            val a = Geocoder(ctx, Locale.forLanguageTag(I18n.lang(ctx))).getFromLocation(lat, lon, 1)?.firstOrNull()
            a?.let { listOfNotNull((it.locality ?: it.subAdminArea ?: it.adminArea)?.ifBlank { null }, it.countryName?.ifBlank { null }).distinct().joinToString(", ") }
                ?.ifBlank { null }
        }
    } catch (e: Exception) { null }

    /** Guarda la ubicación como ciudad del clima. Fuera del hilo principal. */
    fun save(ctx: Context, l: Location): String {
        val label = name(ctx, l.latitude, l.longitude) ?: I18n.tr(ctx, "Mi ubicación")
        Prefs.setCity(ctx, label, l.latitude, l.longitude)
        Prefs.setCityAuto(ctx, true)
        return label
    }

    /**
     * Para el trabajo del clima: si la ciudad es automática y la última ubicación conocida está
     * a más de [MOVE_KM] de la guardada, cambia la ciudad. Devuelve true si cambió.
     */
    fun follow(ctx: Context): Boolean {
        if (!Prefs.cityAuto(ctx) || !allowed(ctx)) return false
        val l = last(ctx) ?: return false
        if (Now.ms() - l.time > MAX_AGE_MS) return false
        val lat = Prefs.lat(ctx); val lon = Prefs.lon(ctx)
        if (!lat.isNaN() && !lon.isNaN()) {
            val d = FloatArray(1)
            Location.distanceBetween(lat.toDouble(), lon.toDouble(), l.latitude, l.longitude, d)
            if (d[0] < MOVE_KM * 1000) return false
        }
        save(ctx, l)
        return true
    }
}
