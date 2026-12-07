package com.tasbeeh.app.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.tasbeeh.app.data.preferences.SettingsDataStore
import com.tasbeeh.app.domain.EgyptGovernorates
import kotlin.math.abs

object LocationHelper {

    @SuppressLint("MissingPermission")
    suspend fun updateLocationIfPermitted(
        context: Context,
        settingsStore: SettingsDataStore
    ): Boolean {
        val settings = settingsStore.getSettingsSync()
        if (!settings.locationAuto) return false

        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCoarse) return false

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }

        val candidates = mutableListOf<Location>()
        providers.forEach { provider ->
            runCatching {
                locationManager.getLastKnownLocation(provider)?.let {
                    candidates.add(it)
                }
            }
        }

        val best = candidates.maxByOrNull { it.time } ?: return false
        val nearestGov = EgyptGovernorates.all.minByOrNull { gov ->
            abs(gov.latitude - best.latitude) + abs(gov.longitude - best.longitude)
        }
        val label = if (nearestGov != null &&
            abs(nearestGov.latitude - best.latitude) < 0.6 &&
            abs(nearestGov.longitude - best.longitude) < 0.6
        ) {
            nearestGov.name
        } else {
            "الموقع التلقائي"
        }

        settingsStore.setLocation(best.latitude, best.longitude, label)
        return true
    }
}
