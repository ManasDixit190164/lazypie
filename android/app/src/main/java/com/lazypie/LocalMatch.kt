package com.lazypie

import java.io.*
import java.net.*
import java.util.concurrent.locks.LockSupport
import kotlin.math.*

internal data class Pad(val x:Float=124f,val y:Float=300f,val reel:Int=0,
                        val cut:Int=0,val dart:Boolean=false,val paused:Boolean=false){
    var line:Int=1
    var tail:Int=1
    fun write(out:DataOutputStream){
        out.writeFloat(x); out.writeFloat(y); out.writeInt(reel)
        out.writeInt(cut); out.writeBoolean(dart); out.writeBoolean(paused)
        out.writeInt(line); out.writeInt(tail)
    }
    companion object {
        fun read(input:DataInputStream)=with(input){
            val pad=Pad(readFloat(),readFloat(),readInt(),readInt(),readBoolean(),readBoolean())
            pad.line=readInt(); pad.tail=readInt()
            pad.also {
                require(it.x in 28f..372f && it.y in 120f..566f && it.reel in -1..1)
                require(it.line in 0..2 && it.tail in 0..2)
            }
        }
    }
}

internal data class Pilot(val x:Float,val y:Float,val vx:Float,val distance:Float,
                          val tension:Float,val score:Int,val cooldown:Float){
    constructor(f:Flight):this(f.x,f.y,f.vx,f.distance,f.tension,f.points,f.cooldown)
    fun write(out:DataOutputStream)=with(out){
        writeFloat(x);writeFloat(y);writeFloat(vx);writeFloat(distance)
        writeFloat(tension);writeInt(score);writeFloat(cooldown)
    }
    companion object {
        fun read(input:DataInputStream)=with(input){
            Pilot(readFloat(),readFloat(),readFloat(),readFloat(),readFloat(),readInt(),readFloat()).also {
                require(it.x in 28f..372f && it.y in 120f..566f && it.vx in -3000f..3000f &&
                    it.distance in 345f..620f && it.tension in 0f..1f && it.score in 0..3 && it.cooldown in 0f..3f)
            }
        }
    }
}

internal data class Round(val a:Pilot,val b:Pilot,val time:Float,val wind:Float,val paused:Boolean){
    val done get()=a.score==3 || b.score==3
    fun write(out:DataOutputStream){
        a.write(out);b.write(out);out.writeFloat(time);out.writeFloat(wind);out.writeBoolean(paused)
    }
    companion object {
        fun read(input:DataInputStream)=with(input){
            Round(Pilot.read(this),Pilot.read(this),readFloat(),readFloat(),readBoolean()).also{
                require(it.time in 0f..86400f && it.wind in -50f..50f)
            }
        }
    }
}

// Each phone sees its own pilot on the left. Reflect the other player's bearing.
internal class Referee(first:Pad,second:Pad){
    private val a=Flight(true,first.dart,1,true).apply{line=first.line;tail=first.tail}
    private val b=Flight(true,second.dart,1,true).apply{line=second.line;tail=second.tail}
    private var lastA=0
    private var lastB=0
    private fun steer(f:Flight,p:Pad){
        f.targetX=p.x; f.targetY=p.y; f.reel=p.reel
        f.line=p.line; f.tail=p.tail
    }
    private fun reset(f:Flight){
        f.x=124f; f.y=300f; f.vx=0f; f.vy=0f; f.cooldown=1.2f
        f.loose=0f; f.contact=0f
    }
    fun step(one:Pad,two:Pad,steps:Int):Round{
        val paused=one.paused||two.paused
        if(!paused && a.points<3 && b.points<3){
            steer(a,one);steer(b,two)
            repeat(steps){a.tick(1f/120);b.tick(1f/120)}
            a.anchorX=150f; a.anchorY=636f; a.rivalAnchorY=636f
            a.rx=400-b.x; a.ry=b.y
            b.anchorX=150f; b.anchorY=636f; b.rivalAnchorY=636f
            b.rx=400-a.x; b.ry=a.y
            val p=one.cut!=lastA && a.cooldown<=0
            val q=two.cut!=lastB && b.cooldown<=0
            if(p!=q){
                val attacker=if(p)a else b
                val before=attacker.points
                attacker.pull()
                if(attacker.points>before){reset(a);reset(b)}
            }
        }
        lastA=one.cut;lastB=two.cut
        return Round(Pilot(a),Pilot(b),a.time,a.wind,paused)
    }
}

// Fixed binary messages only. The listener is bound to the chosen Wi-Fi address.
// All blocking I/O runs off the UI thread, including handshake and timeouts.
internal class LocalMatch(val hosting:Boolean,private val local:InetAddress,
    private val peer:InetAddress?,private val pin:Int,private val allowed:(InetAddress)->Boolean,
    private val ready:()->Unit,private val failure:(String)->Unit):Closeable {
    @Volatile var pad=Pad()
    @Volatile var latest:Round?=null
    @Volatile private var stopped=false
    @Volatile private var listener:ServerSocket?=null
    @Volatile private var socket:Socket?=null

    override fun close(){
        stopped=true
        runCatching{listener?.close()}
        runCatching{socket?.close()}
    }

    fun start()=kotlin.concurrent.thread(isDaemon=true,name="Windward-LAN"){
        try {
            if(hosting)listen() else Socket().use { s ->
                socket=s
                if(stopped)return@use
                require(peer!=null && allowed(peer))
                s.bind(InetSocketAddress(local,0))
                s.connect(InetSocketAddress(peer,PORT),4000)
                play(s)
            }
        }catch(e:Exception){
            if(!stopped)failure(if(latest!=null)"Connection lost. Start a new room."
                else "Could not connect. Check Wi-Fi, address and code.")
        }finally{close()}
    }

    private fun listen()=ServerSocket().use { server ->
        listener=server
        if(stopped)return@use
        server.reuseAddress=true
        server.bind(InetSocketAddress(local,PORT),2)
        server.soTimeout=120000
        repeat(8){
            server.accept().use { s ->
                socket=s
                if(stopped)return
                if(allowed(s.inetAddress)){
                    try { if(play(s))return }
                    catch(e:IOException){if(server.isClosed)throw e}
                }
            }
        }
        throw IOException("Room expired")
    }

    private fun play(s:Socket):Boolean{
        s.tcpNoDelay=true
        s.soTimeout=4000
        val input=DataInputStream(BufferedInputStream(s.getInputStream()))
        val out=DataOutputStream(BufferedOutputStream(s.getOutputStream()))
        if(hosting){
            val ok=input.readInt()==MAGIC && input.readInt()==pin
            out.writeBoolean(ok);out.flush()
            if(!ok)return false
            listener?.close()
        }else{
            out.writeInt(MAGIC);out.writeInt(pin);out.flush()
            if(!input.readBoolean())throw IOException("Invalid room")
        }
        ready()
        var referee:Referee?=null
        var previous=System.nanoTime()-33333333L
        var remainder=0.0
        while(!stopped){
            val result=if(hosting){
                val other=Pad.read(input)
                val mine=pad
                val sim=referee ?: Referee(mine,other).also{referee=it}
                val wait=33333333L-(System.nanoTime()-previous)
                if(wait>0)LockSupport.parkNanos(wait)
                val now=System.nanoTime()
                remainder+=(now-previous).coerceAtMost(100000000L)*120e-9
                previous=now
                val ticks=remainder.toInt()
                remainder-=ticks
                sim.step(mine,other,ticks).also{it.write(out);out.flush()}
            }else{
                pad.write(out);out.flush()
                Round.read(input)
            }
            latest=result
            if(result.done)break
        }
        return true
    }
    companion object {
        const val PORT=45327
        const val MAGIC=0x4c505731
    }
}
