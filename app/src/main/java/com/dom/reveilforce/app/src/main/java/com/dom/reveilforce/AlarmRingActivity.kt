package com.dom.reveilforce

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlin.math.sqrt
import kotlin.random.Random

class AlarmRingActivity : AppCompatActivity(), SensorEventListener {

    private var taskType = 0
    private var isSetupMode = false
    private var isTaskCompleted = false

    private var mathSolvedCount = 0
    private var currentAnswer = 0

    private lateinit var sensorManager: SensorManager
    private var stepCount = 0
    private var lastStepTime = 0L
    private var shakeMillis = 0L
    private var lastShakeUpdate = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContentView(R.layout.activity_alarm_ring)

        taskType = intent.getIntExtra("TASK_TYPE", 0)
        isSetupMode = intent.getBooleanExtra("SETUP_MODE", false)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!isTaskCompleted && !isSetupMode) {
                    Toast.makeText(this@AlarmRingActivity, "Impossible de quitter avant la fin !", Toast.LENGTH_SHORT).show()
                } else {
                    finish()
                }
            }
        })

        setupTaskUI()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isTaskCompleted && !isSetupMode) {
            val restartIntent = Intent(this, AlarmRingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                putExtra("TASK_TYPE", taskType)
            }
            startActivity(restartIntent)
        }
    }

    private fun setupTaskUI() {
        val layoutMath = findViewById<LinearLayout>(R.id.layoutMath)
        val layoutScan = findViewById<FrameLayout>(R.id.layoutScan)
        val layoutSensor = findViewById<LinearLayout>(R.id.layoutSensor)

        when (taskType) {
            0 -> {
                layoutMath.visibility = View.VISIBLE
                generateNewMathProblem()
                findViewById<Button>(R.id.btnSubmitMath).setOnClickListener {
                    val input = findViewById<EditText>(R.id.etMathAnswer).text.toString().toIntOrNull()
                    if (input == currentAnswer) {
                        mathSolvedCount++
                        findViewById<EditText>(R.id.etMathAnswer).text.clear()
                        if (mathSolvedCount >= 3) unlockAlarm()
                        else generateNewMathProblem()
                    } else {
                        Toast.makeText(this, "Faux ! Recommence", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            1 -> {
                layoutScan.visibility = View.VISIBLE
                startCameraScanner()
            }
            2 -> {
                layoutSensor.visibility = View.VISIBLE
                findViewById<TextView>(R.id.tvSensorTitle).text = "Marche 30 pas pour couper le réveil"
                findViewById<TextView>(R.id.tvSensorProgress).text = "0 / 30 pas"
                val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
            }
            3 -> {
                layoutSensor.visibility = View.VISIBLE
                findViewById<TextView>(R.id.tvSensorTitle).text = "Secoue fort le téléphone pendant 10s"
                findViewById<TextView>(R.id.tvSensorProgress).text = "0.0 / 10.0 sec"
                val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    private fun generateNewMathProblem() {
        val a = Random.nextInt(15, 65)
        val b = Random.nextInt(4, 12)
        val c = Random.nextInt(10, 50)
        currentAnswer = a * b + c
        findViewById<TextView>(R.id.tvMathQuestion).text = "Calcul ${mathSolvedCount + 1}/3 :\n$a × $b + $c = ?"
    }

    @OptIn(ExperimentalGetImage::class)
    private fun startCameraScanner() {
        val previewView = findViewById<PreviewView>(R.id.previewView)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val scanner = BarcodeScanning.getClient()
            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            imageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(this)) { imageProxy ->
                val mediaImage = imageProxy.image
                if (mediaImage != null) {
                    val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                    scanner.process(image)
                        .addOnSuccessListener { barcodes ->
                            for (barcode in barcodes) {
                                val rawValue = barcode.rawValue ?: continue
                                val prefs = getSharedPreferences("AlarmPrefs", Context.MODE_PRIVATE)
                                if (isSetupMode) {
                                    prefs.edit().putString("TARGET_BARCODE", rawValue).apply()
                                    Toast.makeText(this, "Code enregistré : $rawValue", Toast.LENGTH_LONG).show()
                                    cameraProvider.unbindAll()
                                    finish()
                                } else {
                                    val target = prefs.getString("TARGET_BARCODE", "")
                                    if (rawValue == target) {
                                        cameraProvider.unbindAll()
                                        unlockAlarm()
                                    }
                                }
                            }
                        }
                        .addOnCompleteListener { imageProxy.close() }
                } else {
                    imageProxy.close()
                }
            }

            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt(x * x + y * y + z * z)
        val now = System.currentTimeMillis()

        if (taskType == 2) {
            if (magnitude > 13.5 && now - lastStepTime > 350) {
                lastStepTime = now
                stepCount++
                findViewById<TextView>(R.id.tvSensorProgress).text = "$stepCount / 30 pas"
                if (stepCount >= 30) unlockAlarm()
            }
        } else if (taskType == 3) {
            if (magnitude > 18.0) {
                if (lastShakeUpdate != 0L) {
                    shakeMillis += (now - lastShakeUpdate)
                }
                lastShakeUpdate = now
                val sec = shakeMillis / 1000.0
                findViewById<TextView>(R.id.tvSensorProgress).text = String.format("%.1f / 10.0 sec", sec)
                if (shakeMillis >= 10_000) unlockAlarm()
            } else {
                lastShakeUpdate = 0L
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun unlockAlarm() {
        if (isTaskCompleted) return
        isTaskCompleted = true
        sensorManager.unregisterListener(this)
        stopService(Intent(this, AlarmService::class.java))
        Toast.makeText(this, "Réveil désactivé. Bonne journée !", Toast.LENGTH_LONG).show()
        finish()
    }
}
