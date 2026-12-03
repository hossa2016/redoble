package com.hossa.redoble

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Batería de los dispositivos Bluetooth conectados (audífonos, reloj, parlante).
 * Android la expone con un método oculto (getBatteryLevel); si el dispositivo no la
 * informa, devuelve -1 y no se muestra.
 */
object BtBattery {
    fun hasPermission(ctx: Context) = Build.VERSION.SDK_INT < 31 ||
        ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** (nombre, %) de cada dispositivo conectado que informa su batería. */
    @android.annotation.SuppressLint("MissingPermission")
    fun all(ctx: Context): List<Pair<String, Int>> {
        if (!hasPermission(ctx)) return emptyList()
        return try {
            val ad = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return emptyList()
            if (!ad.isEnabled) return emptyList()
            ad.bondedDevices.orEmpty().mapNotNull { d ->
                if (!connected(d)) return@mapNotNull null
                val lvl = level(d)
                if (lvl in 0..100) (aliasOf(d) ?: d.name ?: "Bluetooth") to lvl else null
            }
        } catch (e: Exception) { emptyList() }
    }

    /** El primero (suelen ser los audífonos). */
    fun best(ctx: Context): Pair<String, Int>? = all(ctx).firstOrNull()

    private fun level(d: BluetoothDevice): Int = try {
        (d.javaClass.getMethod("getBatteryLevel").invoke(d) as? Int) ?: -1
    } catch (e: Exception) { -1 }

    private fun connected(d: BluetoothDevice): Boolean = try {
        (d.javaClass.getMethod("isConnected").invoke(d) as? Boolean) ?: false
    } catch (e: Exception) { false }

    @android.annotation.SuppressLint("MissingPermission")
    private fun aliasOf(d: BluetoothDevice): String? =
        if (Build.VERSION.SDK_INT >= 30) try { d.alias } catch (e: Exception) { null } else null
}
