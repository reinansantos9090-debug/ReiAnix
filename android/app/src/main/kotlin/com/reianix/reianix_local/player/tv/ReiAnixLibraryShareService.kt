package com.reianix.reianix_local.player.tv

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.net.wifi.WifiManager
import kotlin.concurrent.thread
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.reianix.reianix_local.MainActivity
import com.reianix.reianix_local.R

/** Runs only while the user explicitly enables sharing. No boot restart. */
class ReiAnixLibraryShareService : Service() {
    @Volatile private var server: ReiAnixLibraryShareServer? = null
    @Volatile private var destroyed = false
    private var starting = false
    private var multicast: WifiManager.MulticastLock? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        if (intent?.action == "approve") {
            server?.approve(intent.getStringExtra("address").orEmpty())
            return START_NOT_STICKY
        }
        if (server != null || starting) return START_NOT_STICKY
        starting = true
        val manager = requireNotNull(getSystemService(NotificationManager::class.java))
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel("roku_library","Compartilhamento com TV",NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this,1,Intent(this,javaClass).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this,"roku_library") else Notification.Builder(this)
        val notification = builder.setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ReiAnix • Compartilhamento com TV").setContentText("Biblioteca disponível na rede local")
            .setContentIntent(open).setOngoing(true).addAction(Notification.Action.Builder(null,"Parar",stop).build()).build()
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(4783,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            else startForeground(4783,notification)
            wake = requireNotNull(getSystemService(PowerManager::class.java)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ReiAnix:RokuShare").apply {
                setReferenceCounted(false)
                acquire()
            }
            multicast = applicationContext.getSystemService(WifiManager::class.java)?.createMulticastLock("ReiAnixRokuDiscovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            thread(name = "reianix-roku-start", isDaemon = true) {
                try {
                    val created = ReiAnixLibraryShareServer(applicationContext) { state ->
                        if (!destroyed) {
                            mutable.value = state
                            if (!state.enabled) stopSelf()
                        }
                    }
                    synchronized(this) { if (destroyed) created.close() else server = created }
                } catch (_: Exception) {
                    if (!destroyed) {
                        mutable.value = ShareState(error = "Não foi possível iniciar. Confira o Wi-Fi e tente novamente.")
                        stopSelf()
                    }
                }
            }
        } catch (_: Exception) {
            mutable.value = ShareState(error = "Não foi possível iniciar o compartilhamento.")
            stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        synchronized(this) { destroyed = true; server?.close(); server = null }
        multicast?.let { if(it.isHeld) it.release() }; multicast = null
        wake?.let { if(it.isHeld) it.release() }; wake = null
        if (mutable.value.enabled) mutable.value = ShareState()
        super.onDestroy()
    }
    companion object {
        private val mutable = MutableStateFlow(ShareState())
        internal val state = mutable.asStateFlow()
        internal fun start(context: Context) {
            ContextCompat.startForegroundService(context,Intent(context,ReiAnixLibraryShareService::class.java))
        }
        internal fun stop(context: Context) {
            context.stopService(Intent(context,ReiAnixLibraryShareService::class.java))
        }
        internal fun approve(context: Context,address: String) {
            context.startService(Intent(context,ReiAnixLibraryShareService::class.java).setAction("approve").putExtra("address",address))
        }
    }
}
