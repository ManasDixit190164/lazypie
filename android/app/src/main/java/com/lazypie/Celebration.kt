package com.lazypie

import kotlin.math.*

/**
 * Fireworks, rising sky lanterns and line sparks over the rooftops, in world units. Pure Kotlin so
 * it can be checked on a JVM. The canvas draws whatever is alive in [sparks].
 */
class Celebration(seed:Long=7L) {
    class Spark {
        @JvmField var kind=EMBER
        @JvmField var x=0f
        @JvmField var y=0f
        @JvmField var vx=0f
        @JvmField var vy=0f
        /** Seconds alive. Negative while a rocket or lantern waits for its turn. */
        @JvmField var age=0f
        @JvmField var life=1f
        @JvmField var color=0
        @JvmField var size=1f
        @JvmField var phase=0f
        /** 1 when fresh, 0 when spent. */
        val fade get()=(1f-age/life).coerceIn(0f,1f)
    }

    val sparks=ArrayList<Spark>(MAX)
    private val pool=ArrayList<Spark>(MAX)
    private val rng=java.util.Random(seed)
    private var bursts=0
    private val palette=intArrayOf(0xffffda80.toInt(),0xffff6446.toInt(),0xff9aebd6.toInt(),
        0xffffaac5.toInt(),0xffc2abff.toInt(),0xffffb347.toInt())

    val busy get()=sparks.isNotEmpty()

    /** Firework bursts since the last call, for the pops in the sound. */
    fun takeBursts():Int{val b=bursts;bursts=0;return b}

    fun clear(){pool.addAll(sparks);sparks.clear();bursts=0}

    private fun add(kind:Int,x:Float,y:Float,vx:Float,vy:Float,life:Float,color:Int,size:Float,delay:Float=0f):Spark?{
        if(sparks.size>=MAX)return null
        val s=if(pool.isEmpty())Spark() else pool.removeAt(pool.size-1)
        s.kind=kind;s.x=x;s.y=y;s.vx=vx;s.vy=vy;s.age=-delay;s.life=life;s.color=color;s.size=size
        s.phase=rng.nextFloat()*6.28f
        sparks.add(s)
        return s
    }

    /** Rockets climb from rooftops between [left] and [right] and burst near the top of the climb. */
    fun fireworks(count:Int,left:Float=40f,right:Float=360f){
        for(i in 0 until count){
            add(ROCKET,left+rng.nextFloat()*(right-left),565f+rng.nextFloat()*30f,(rng.nextFloat()-.5f)*50f,
                -(430f+rng.nextFloat()*130f),.8f+rng.nextFloat()*.35f,palette[rng.nextInt(palette.size)],1.6f,
                i*.24f+rng.nextFloat()*.1f)
        }
    }

    /** Paper sky lanterns drift up from the rooftops and fade after about fifteen seconds. */
    fun lanterns(count:Int,left:Float=30f,right:Float=370f){
        for(i in 0 until count){
            add(LANTERN,left+rng.nextFloat()*(right-left),540f+rng.nextFloat()*60f,0f,-(16f+rng.nextFloat()*10f),
                13f+rng.nextFloat()*4f,0,8f+rng.nextFloat()*5f,i*.45f+rng.nextFloat()*.3f)
        }
    }

    /** A spray of sparks where a line scrapes a pole. */
    fun scrape(x:Float,y:Float){
        for(i in 0 until 9){
            val a=rng.nextFloat()*6.2832f
            val v=120f+rng.nextFloat()*150f
            add(SPARK,x,y,cos(a)*v,sin(a)*v-60f,.22f+rng.nextFloat()*.22f,
                if(i%3==0)0xfffffaf0.toInt() else 0xffffc24a.toInt(),1.1f+rng.nextFloat()*.8f)
        }
    }

    private fun burst(x:Float,y:Float,color:Int){
        bursts++
        val n=28+rng.nextInt(9)
        for(i in 0 until n){
            val a=i*6.2832f/n+rng.nextFloat()*.2f
            val v=70f+rng.nextFloat()*120f
            add(EMBER,x,y,cos(a)*v,sin(a)*v,1f+rng.nextFloat()*.7f,
                if(i%5==0)0xfffffaf0.toInt() else color,1.4f+rng.nextFloat()*1.1f)
        }
    }

    fun tick(dt:Float,wind:Float){
        var i=sparks.size-1
        while(i>=0){
            if(i>=sparks.size){i--;continue}
            val s=sparks[i]
            s.age+=dt
            if(s.age<0f){i--;continue}
            var dead=s.age>=s.life
            when(s.kind){
                ROCKET->{
                    s.vy+=180f*dt;s.x+=s.vx*dt;s.y+=s.vy*dt
                    if(dead)burst(s.x,s.y,s.color)
                }
                EMBER->{
                    val drag=exp(-dt*1.6f)
                    s.vx*=drag;s.vy=s.vy*drag+70f*dt
                    s.x+=(s.vx+wind*.3f)*dt;s.y+=s.vy*dt
                }
                LANTERN->{
                    s.vy+=(-34f-s.vy)*dt*.5f
                    s.x+=(sin(s.age*.9f+s.phase)*9f+wind*.35f)*dt;s.y+=s.vy*dt
                    if(s.y< -200f)dead=true
                }
                else->{s.vy+=420f*dt;s.x+=s.vx*dt;s.y+=s.vy*dt}
            }
            if(dead){
                // Swap with the last one; everything after i has already moved this frame or is new.
                val last=sparks.size-1
                sparks[i]=sparks[last]
                sparks.removeAt(last)
                pool.add(s)
            }
            i--
        }
    }

    companion object {
        const val EMBER=0
        const val ROCKET=1
        const val LANTERN=2
        const val SPARK=3
        const val MAX=420
    }
}
