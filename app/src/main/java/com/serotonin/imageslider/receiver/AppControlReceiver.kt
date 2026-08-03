package com.serotonin.imageslider.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.serotonin.imageslider.control.AppOperations
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val enabled = when (intent.action) {
            ACTION_STOP_ALL -> false
            ACTION_START_ALL -> true
            else -> return
        }
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                AppOperations.setEnabled(context.applicationContext, enabled)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_STOP_ALL = "com.serotonin.imageslider.STOP_ALL"
        const val ACTION_START_ALL = "com.serotonin.imageslider.START_ALL"
    }
}
