package com.bijoy.digime.services

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.bijoy.digime.DigiMeApplication

/**
 * Step 1 stub Service for the floating DigiMe quick-reply overlay.
 */
class DigiMeOverlayService : Service() {

    override fun onCreate() {
        super.onCreate()
        (application as? DigiMeApplication)?.container?.logger?.info(
            TAG,
            "Overlay service created (stub)."
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val TAG = "DigiMeOverlayService"
    }
}
