package com.dom.reveilforce

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskType = intent.getIntExtra("TASK_TYPE", 0)

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            putExtra("TASK_TYPE", taskType)
        }
        ContextCompat.startForegroundService(context, serviceIntent)

        val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("TASK_TYPE", taskType)
        }
        context.startActivity(ringIntent)
    }
}
