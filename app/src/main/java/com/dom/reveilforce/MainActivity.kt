package com.dom.reveilforce

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        requestNeededPermissions()

        val timePicker = findViewById<TimePicker>(R.id.timePicker).apply { setIs24HourView(true) }
        val radioGroup = findViewById<RadioGroup>(R.id.radioGroupTasks)
        val btnSaveBarcode = findViewById<Button>(R.id.btnSaveBarcode)
        val btnSetAlarm = findViewById<Button>(R.id.btnSetAlarm)
        val tvStatus = findViewById<TextView>(R.id.tvStatus)

        val prefs = getSharedPreferences("AlarmPrefs", Context.MODE_PRIVATE)
        val savedCode = prefs.getString("TARGET_BARCODE", null)
        if (savedCode != null) {
            btnSaveBarcode.text = "Code enregistré ($savedCode) - Modifier"
        }

        btnSaveBarcode.setOnClickListener {
            val intent = Intent(this, AlarmRingActivity::class.java).apply {
                putExtra("TASK_TYPE", 1)
                putExtra("SETUP_MODE", true)
            }
            startActivity(intent)
        }

        btnSetAlarm.setOnClickListener {
            val taskType = when (radioGroup.checkedRadioButtonId) {
                R.id.rbMath -> 0
                R.id.rbScan -> 1
                R.id.rbSteps -> 2
                R.id.rbShake -> 3
                else -> 0
            }

            if (taskType == 1 && prefs.getString("TARGET_BARCODE", null) == null) {
                Toast.makeText(this, "Enregistre d'abord un code-barres de référence !", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, timePicker.hour)
                set(Calendar.MINUTE, timePicker.minute)
                set(Calendar.SECOND, 0)
                if (before(Calendar.getInstance())) add(Calendar.DAY_OF_MONTH, 1)
            }

            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(this, AlarmReceiver::class.java).apply {
                putExtra("TASK_TYPE", taskType)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent
            )

            tvStatus.text = String.format("Alarme programmée à %02d:%02d", timePicker.hour, timePicker.minute)
            Toast.makeText(this, "Réveil activé !", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            perms.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        ActivityCompat.requestPermissions(this, perms.toTypedArray(), 100)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(AlarmManager::class.java)
            if (!alarmManager.canScheduleExactAlarms()) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
            }
        }
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }
}
