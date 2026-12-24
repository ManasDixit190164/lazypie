package com.lazypie

import android.app.Activity
import android.content.Context
import android.hardware.*
import android.view.Surface
import kotlin.math.*

internal class Tilt(private val activity:Activity):SensorEventListener {
    private val manager=activity.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor=manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val available get()=sensor!=null
    private val current=FloatArray(9)
    private var neutralX=0f
    private var neutralPitch=0f
    private var firstSample=0L
    private var dx=0f
    private var dy=0f
    private var listening=false

    fun center(){firstSample=0L;dx=0f;dy=0f}
    fun enable(active:Boolean):Boolean {
        if(active==listening)return listening
        center()
        if(active)listening=sensor!=null && manager.registerListener(this,sensor,SensorManager.SENSOR_DELAY_GAME)
        else {manager.unregisterListener(this);listening=false}
        return listening
    }
    override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int){}
    @Suppress("DEPRECATION")
    override fun onSensorChanged(event:SensorEvent){
        if(!listening)return
        SensorManager.getRotationMatrixFromVector(current,event.values)
        // Use only the up vector from the gyro-fused rotation. Heading drift must
        // never cause steering, especially with the handset held upright.
        val x=current[6]
        val y=current[7]
        val z=current[8]
        if(!x.isFinite()||!y.isFinite()||!z.isFinite())return
        val rotation=activity.windowManager.defaultDisplay.rotation
        val right=when(rotation){Surface.ROTATION_90->y;Surface.ROTATION_180->-x;Surface.ROTATION_270->-y;else->x}
        val up=when(rotation){Surface.ROTATION_90->-x;Surface.ROTATION_180->-y;Surface.ROTATION_270->x;else->y}
        val pitch=atan2(up,z)
        if(firstSample==0L)firstSample=event.timestamp
        if(event.timestamp-firstSample<650000000L){
            neutralX=right
            neutralPitch=pitch
            return
        }
        val delta=pitch-neutralPitch
        dx+=(speed(neutralX-right)-dx)*.20f
        dy+=(speed(atan2(sin(delta),cos(delta)))-dy)*.20f
    }
    private fun speed(angle:Float)=sign(angle)*((abs(angle)-.045f)*850f).coerceIn(0f,295f)
    var sensitivity=1f
    fun steer(game:Flight,dt:Float){
        game.targetX=(game.targetX+dt*dx*sensitivity).coerceIn(30f,370f)
        game.targetY=(game.targetY+dt*dy*sensitivity).coerceIn(127f,548f)
    }
}
