package com.hibiki.app.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import com.hibiki.app.physics.Vec2
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sin

/**
 * Tracks low-pass filtered device gravity tilt in normalized `[-1f, 1f]` range
 * (clamped to ±25°) for subtle paper-grain and rim-highlight parallax.
 */
class TiltTracker(context: Context) {

    private val appContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.applicationContext.createAttributionContext("hibiki_gameplay")
    } else {
        context.applicationContext
    }
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)

    private val _tilt = MutableStateFlow(DEFAULT_TILT)
    val tilt: StateFlow<Vec2> = _tilt.asStateFlow()

    private var isRegistered = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size < 2) return
            val rawX = (event.values[0] / MAX_TILT_GRAVITY).coerceIn(-1f, 1f)
            val rawY = (event.values[1] / MAX_TILT_GRAVITY).coerceIn(-1f, 1f)
            if (!rawX.isFinite() || !rawY.isFinite()) return

            val current = _tilt.value
            val nextX = current.x + ALPHA * (rawX - current.x)
            val nextY = current.y + ALPHA * (rawY - current.y)
            if (abs(nextX - current.x) >= TILT_DEADBAND || abs(nextY - current.y) >= TILT_DEADBAND) {
                _tilt.value = Vec2(x = nextX, y = nextY)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    @Synchronized
    fun start() {
        if (isRegistered || sensorManager == null || gravitySensor == null) return
        isRegistered = sensorManager.registerListener(
            listener,
            gravitySensor,
            SensorManager.SENSOR_DELAY_UI,
            MAX_REPORT_LATENCY_US,
        )
    }

    @Synchronized
    fun stop() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(listener)
        isRegistered = false
    }

    companion object {
        val DEFAULT_TILT = Vec2(-0.35f, -0.35f)
        private const val ALPHA = 0.12f
        private const val TILT_DEADBAND = 0.015f
        private const val MAX_REPORT_LATENCY_US = 60_000
        private val MAX_TILT_GRAVITY =
            SensorManager.GRAVITY_EARTH * sin(Math.toRadians(25.0)).toFloat()
    }
}
