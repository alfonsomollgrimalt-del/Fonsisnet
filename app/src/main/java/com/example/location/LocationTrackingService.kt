package com.example.location

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.storage.DraftRepository
import java.util.Locale

class LocationTrackingService : Service() {

    private lateinit var locationManager: LocationManager
    private lateinit var repository: DraftRepository
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastValidLocation: Location? = null
    private var totalMeters: Double = 0.0
    private var isListening = false

    private val locationListener = LocationListener { location ->
        handleNewLocation(location)
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        repository = DraftRepository.getInstance(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                START_NOT_STICKY
            }
            else -> {
                startTracking()
                START_STICKY
            }
        }
    }

    private fun startTracking() {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            repository.setGpsState(active = false)
            stopSelf()
            return
        }

        totalMeters = repository.draft.value.gpsMetrosAcumulados
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(totalMeters), fgType)

        acquireWakeLock()
        repository.setGpsState(active = true, totalMeters = totalMeters)

        if (!isListening) {
            try {
                val provider = when {
                    locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                        LocationManager.GPS_PROVIDER
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER) ->
                        LocationManager.FUSED_PROVIDER
                    else -> LocationManager.NETWORK_PROVIDER
                }
                locationManager.requestLocationUpdates(
                    provider,
                    3000L,
                    4f,
                    locationListener,
                    Looper.getMainLooper()
                )
                isListening = true
            } catch (_: SecurityException) {
                stopTracking()
            } catch (_: Exception) {
                stopTracking()
            }
        }
    }

    private fun handleNewLocation(location: Location) {
        if (location.hasAccuracy() && location.accuracy > 45f) return

        val previous = lastValidLocation
        if (previous != null) {
            val deltaMeters = previous.distanceTo(location).toDouble()
            val deltaSeconds = ((location.time - previous.time) / 1000.0).coerceAtLeast(1.0)
            val speedMps = deltaMeters / deltaSeconds
            if (deltaMeters >= 4.0 && speedMps <= 60.0) {
                totalMeters += deltaMeters
                repository.setGpsState(active = true, totalMeters = totalMeters)
                updateNotification(totalMeters)
                lastValidLocation = location
            } else if (deltaMeters < 4.0) {
                return
            } else {
                lastValidLocation = location
            }
        } else {
            lastValidLocation = location
        }
    }

    private fun stopTracking() {
        isListening = false
        try {
            locationManager.removeUpdates(locationListener)
        } catch (_: Exception) {
        }
        releaseWakeLock()
        repository.setGpsState(active = false, totalMeters = totalMeters)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PartePrueba::GpsWakeLock").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.gps_notif_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(meters: Double) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(meters))
    }

    private fun buildNotification(meters: Double): Notification {
        val kmStr = String.format(Locale.US, "%.1f", meters / 1000.0)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, LocationTrackingService::class.java).apply {
            action = ACTION_STOP
        }
        val pendingStop = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.gps_notif_title))
            .setContentText(getString(R.string.gps_notif_text, kmStr))
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_media_pause, getString(R.string.gps_notif_stop), pendingStop)
            .build()
    }

    override fun onDestroy() {
        try {
            locationManager.removeUpdates(locationListener)
        } catch (_: Exception) {
        }
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.parteprueba.START_GPS"
        const val ACTION_STOP = "com.example.parteprueba.STOP_GPS"
        private const val CHANNEL_ID = "parte_prueba_gps_channel"
        private const val NOTIFICATION_ID = 1001
    }
}
