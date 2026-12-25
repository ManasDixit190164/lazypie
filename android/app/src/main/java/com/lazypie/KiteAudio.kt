package com.lazypie

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.max

/** Streams [KiteSynth] to the speaker on one audio thread. Safe to call from the UI thread. */
internal class KiteAudio {
    @Volatile var effects=true
    @Volatile var music=true
    @Volatile var flying=false
    @Volatile var wind=.2f
    @Volatile var gust=0f
    @Volatile var turbulence=0f
    @Volatile var tension=0f
    @Volatile var reel=0
    @Volatile var rub=0f
    @Volatile var near=.5f
    @Volatile var rain=0f
    private val queue=ConcurrentLinkedQueue<Int>()
    @Volatile private var running=false
    private var worker:Thread?=null

    fun play(sound:Int){ if(effects&&running&&queue.size<16)queue.offer(sound) }

    fun start(){
        if(running||(!effects&&!music))return
        running=true
        worker=Thread({ loop() },"Windward-audio").apply{ isDaemon=true; start() }
    }

    fun stop(){
        running=false
        val thread=worker
        worker=null
        try{ thread?.join(500) }catch(_:InterruptedException){ Thread.currentThread().interrupt() }
        queue.clear()
    }

    private fun loop(){
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val native=AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
        val rate=if(native in 8000..96000)native else 44100
        val minBytes=AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT)
        if(minBytes<=0){running=false;return}
        val frames=256
        val track=try{
            val builder=AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(max(minBytes,frames*2*4))
                .setTransferMode(AudioTrack.MODE_STREAM)
            if(Build.VERSION.SDK_INT>=26)builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            builder.build()
        }catch(_:Exception){ running=false; return }
        if(track.state!=AudioTrack.STATE_INITIALIZED){track.release();running=false;return}
        val synth=KiteSynth(rate)
        val buffer=ShortArray(frames)
        try{
            track.play()
            while(running){
                while(true){ synth.trigger(queue.poll()?:break) }
                synth.effects=effects; synth.music=music; synth.flying=flying
                synth.wind=wind; synth.gust=gust; synth.turbulence=turbulence
                synth.tension=tension; synth.reel=reel; synth.rub=rub; synth.near=near; synth.rain=rain
                synth.render(buffer)
                var offset=0
                while(offset<buffer.size&&running){
                    val written=track.write(buffer,offset,buffer.size-offset)
                    if(written<=0)break
                    offset+=written
                }
            }
        }catch(_:Exception){
            // The audio device went away. The game keeps running silently.
        }finally{
            try{ track.pause(); track.flush() }catch(_:Exception){}
            track.release()
            running=false
        }
    }
}
