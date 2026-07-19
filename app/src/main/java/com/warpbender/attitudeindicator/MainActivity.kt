package com.warpbender.attitudeindicator

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.warpbender.attitudeindicator.sensors.Attitude
import com.warpbender.attitudeindicator.sensors.AttitudeFusion
import com.warpbender.attitudeindicator.ui.AttitudeScreen
import com.warpbender.attitudeindicator.ui.theme.AttitudeIndicatorTheme

class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private var magnetometer: Sensor? = null
    private var gyroscope: Sensor? = null

    private val fusion = AttitudeFusion()
    private var attitudeState by mutableStateOf<Attitude?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        sensorManager = getSystemService(SensorManager::class.java)
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        setContent {
            AttitudeIndicatorTheme {
                AttitudeScreen(
                    attitude = attitudeState,
                    onResetHorizon = {
                        fusion.resetDatum()
                        attitudeState = fusion.currentAttitude()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magnetometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyroscope?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> fusion.onAccelerometer(event.values)
            Sensor.TYPE_MAGNETIC_FIELD -> fusion.onMagnetometer(event.values)
            Sensor.TYPE_GYROSCOPE -> fusion.onGyroscope(event.values, event.timestamp)
        }
        attitudeState = fusion.currentAttitude()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // The complementary filter self-corrects for the gyro drift that low
        // accuracy would otherwise cause, so no special handling is needed here.
    }
}
