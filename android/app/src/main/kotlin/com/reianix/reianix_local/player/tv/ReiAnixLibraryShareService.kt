package com.reianix.reianix_local.player.tv

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.reianix.reianix_local.MainActivity
import com.reianix.reianix_local.R

/** Runs only while the user explicitly enables sharing. No boot restart. */
class ReiAnixLibraryShareService : Service() {
    private var server: ReiAnixLibraryShareServer? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        if (intent?.action == "approve") {
            server?.approve(intent.getStringExtra("address").orEmpty())
            return START_NOT_STICKY
        }
        if (server != null) return START_NOT_STICKY
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("roku_library","Compartilhamento com TV",NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this,1,Intent(this,javaClass).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this,"roku_library").setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ReiAnix • Compartilhamento com TV").setContentText("Biblioteca disponível na rede local")
            .setContentIntent(open).setOngoing(true).addAction(Notification.Action.Builder(null,"Parar",stop).build()).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(4783,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(4783,notification)
        try {
            server = ReiAnixLibraryShareServer(applicationContext) { mutable.value = it }
            wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ReiAnix:RokuShare").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            mutable.value = ShareState(error = "Não foi possível iniciar. Confira o Wi-Fi e tente novamente.")
            stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        server?.close(); server = null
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
