package com.lazypie

import kotlin.math.*

/**
 * Handling of one kite design. Pull, turn, sway, cut and defense are relative to the Classic kite.
 * [form] is the sail's half width, nose length, tail-end length and overall scale for the renderer.
 */
class KiteType(
    @JvmField val name:String,
    @JvmField val note:String,
    /** Sail paint in the shader: 0 is the striped Classic scheme, 1 the solid Fighter scheme. */
    @JvmField val paint:Int,
    /** Steering response while dragging: 19 for the Classic kite, 30 for the Fighter. */
    @JvmField val response:Float,
    @JvmField val pull:Float,
    @JvmField val turn:Float,
    @JvmField val sway:Float,
    @JvmField val cut:Float,
    @JvmField val defense:Float,
    @JvmField val form:FloatArray,
    /** Kites that fly like the Fighter in Wi-Fi duels, where both phones share one flight model. */
    @JvmField val agile:Boolean)

object Kites {
    const val CLASSIC=0
    const val FIGHTER=1
    const val PATANG=2
    const val GUDDI=3
    const val TUKKAL=4
    @JvmField val all=arrayOf(
        KiteType("Classic","Steady and forgiving",0,19f,1f,1f,1f,1f,1f,floatArrayOf(39f,44f,44f,1f),false),
        KiteType("Fighter","Fast turns",1,30f,1f,1.25f,1.15f,1f,1f,floatArrayOf(29f,44f,44f,1f),true),
        KiteType("Patang","Sharp dives and quick spins",0,26f,1.08f,1.4f,1.3f,1.05f,.95f,floatArrayOf(41f,40f,31f,.95f),true),
        KiteType("Guddi","Tiny and very fast, weaker cuts",1,34f,1.22f,1.6f,1.5f,.82f,.85f,floatArrayOf(27f,33f,30f,.75f),true),
        KiteType("Tukkal","Big and heavy, strong cuts",0,15f,.86f,.74f,.75f,1.3f,1.25f,floatArrayOf(47f,47f,40f,1.22f),false))
    @JvmStatic fun get(i:Int)=all[i.coerceIn(0,all.size-1)]
}

/**
 * Reads one finger in the sky as kite moves: a tap beside the kite turns its nose, a swipe down
 * pulls, a swipe up gives line, a sideways swipe turns hard and a still press yanks.
 * Times are in seconds and positions in design units.
 */
class GestureReader {
    var active=false; private set
    /** How hard the last swipe was, from 0.35 for a slow drag to 1 for a fast flick. */
    var strength=0f; private set
    /** Where the last gesture started. A tap left of the kite turns its nose left. */
    var startX=0f; private set
    private var x0=0f; private var y0=0f; private var t0=0f
    private var x1=0f; private var y1=0f
    private var done=false

    fun down(x:Float,y:Float,t:Float){active=true;done=false;x0=x;y0=y;x1=x;y1=y;t0=t;startX=x}
    fun cancel(){active=false}

    /** A swipe fires as soon as the finger has travelled far enough, so pulls feel immediate. */
    fun move(x:Float,y:Float,t:Float):Int{
        if(!active||done)return NONE
        x1=x;y1=y
        val dx=x-x0;val dy=y-y0
        val d=hypot(dx,dy)
        if(d<SWIPE)return NONE
        done=true
        strength=(.35f+d/max(.016f,t-t0)/2200f).coerceIn(.35f,1f)
        return if(abs(dy)>=abs(dx)*.8f)(if(dy>0f)SWIPE_DOWN else SWIPE_UP)
            else if(dx>0f)SWIPE_RIGHT else SWIPE_LEFT
    }

    /** Returns [HOLD] once, while the finger stays still past [HOLD_SECONDS]. */
    fun poll(t:Float):Int{
        if(!active||done)return NONE
        if(t-t0>=HOLD_SECONDS&&hypot(x1-x0,y1-y0)<STILL){done=true;return HOLD}
        return NONE
    }

    fun up(x:Float,y:Float,t:Float):Int{
        if(!active)return NONE
        if(done){active=false;return NONE}
        // A quick flick can arrive with no move events in between, so it still counts on release.
        val swipe=move(x,y,t)
        active=false
        if(swipe!=NONE)return swipe
        return if(hypot(x-x0,y-y0)<STILL&&t-t0<TAP_SECONDS)TAP else NONE
    }

    companion object {
        const val NONE=0
        const val TAP=1
        const val SWIPE_DOWN=2
        const val SWIPE_UP=3
        const val SWIPE_LEFT=4
        const val SWIPE_RIGHT=5
        const val HOLD=6
        const val STILL=14f
        const val SWIPE=34f
        const val TAP_SECONDS=.35f
        const val HOLD_SECONDS=.45f
    }
}

/**
 * How two crossed lines settle a cut when cutting is automatic. Each side is idle, giving line,
 * pulling, diving (pulling while dropping fast) or bursting (a yank or a run).
 */
object Clash {
    const val IDLE=0
    const val GIVE=1
    const val PULL=2
    const val DIVE=3
    const val BURST=4
    @JvmField val names=arrayOf("Lucky cut!","Release cut!","Pull cut!","Dive cut!","Yank cut!")

    /**
     * True when side A wins. A moving line beats an idle one, a burst beats everything else, a dive
     * beats a plain pull or release, and a steady pull usually beats a release unless the release is
     * much stronger. Equal moves go to the stronger side. [coin] (0..1) settles two idle lines.
     */
    @JvmStatic fun firstWins(a:Int,powerA:Float,b:Int,powerB:Float,coin:Float):Boolean=when{
        a==IDLE&&b==IDLE->coin<.5f
        a==b->powerA>=powerB
        a==IDLE->false
        b==IDLE->true
        a==BURST||b==BURST->a==BURST
        a==DIVE||b==DIVE->a==DIVE
        a==PULL->powerA*1.3f>=powerB
        else->powerA>powerB*1.3f
    }
}

/** Sky Festival: a timed, crowded sky where every few cuts in a row set off a celebration. */
object Festival {
    const val SECONDS=180f
    const val KITES=9
    /** Best streak that earns the festival star. */
    const val GOAL=5
    /** Every this many cuts in a row sets off fireworks and lanterns. */
    const val MILESTONE=5

    /** Chance that a lost automatic clash goes the player's way instead. It fades as the streak grows. */
    @JvmStatic fun assist(streak:Int)=(.8f-.05f*streak).coerceIn(.3f,.8f)

    const val PATROL=0
    const val CLIMB=1
    const val SWOOP=2
    const val DRIFT=3
    const val HUNT=4
    const val BRAWL=5

    /** A looping routine for one festival kite: move code and seconds, repeated eight times. */
    @JvmStatic fun routine(id:Int,seed:Long):FloatArray{
        val rng=java.util.Random(seed*31L+id*7919L+5L)
        val out=FloatArray(16)
        for(i in 0 until 8){
            val roll=rng.nextInt(100)
            out[i*2]=when{roll<28->PATROL;roll<43->CLIMB;roll<58->SWOOP;roll<70->DRIFT;roll<85->HUNT;else->BRAWL}.toFloat()
            out[i*2+1]=1.2f+rng.nextFloat()*2.4f
        }
        return out
    }
}

/** An antenna or pole standing on a roof next to the player's. A line that touches it snags. */
object Hazards {
    const val ANTENNA=0
    const val FLAG=1
    const val TOWER=2
    const val LAMP=3
    @JvmField val names=arrayOf("antenna","flag pole","phone mast","lamp post")
    /** Kind, world x and top for each place, in [Places] order. Every pole runs down past the view. */
    private val poles=arrayOf(
        floatArrayOf(0f,356f,452f),
        floatArrayOf(1f,40f,428f),
        floatArrayOf(0f,44f,468f),
        floatArrayOf(1f,360f,418f),
        floatArrayOf(2f,364f,372f),
        floatArrayOf(3f,36f,446f),
        floatArrayOf(0f,350f,458f))
    const val BOTTOM=900f
    /** Seconds a snagged line lasts before it breaks. */
    const val BREAK=2.2f
    @JvmStatic fun kind(place:Int)=poles[place.coerceIn(0,poles.size-1)][0].toInt()
    @JvmStatic fun x(place:Int)=poles[place.coerceIn(0,poles.size-1)][1]
    @JvmStatic fun top(place:Int)=poles[place.coerceIn(0,poles.size-1)][2]
}

object Lines {
    /** Where segment (ax,ay)-(bx,by) crosses (cx,cy)-(dx,dy), as the fraction along the first, or -1. */
    @JvmStatic fun cross(ax:Float,ay:Float,bx:Float,by:Float,cx:Float,cy:Float,dx:Float,dy:Float):Float{
        val rx=bx-ax;val ry=by-ay
        val sx=dx-cx;val sy=dy-cy
        val den=rx*sy-ry*sx
        if(abs(den)<1e-4f)return -1f
        val qx=cx-ax;val qy=cy-ay
        val t=(qx*sy-qy*sx)/den
        val u=(qx*ry-qy*rx)/den
        return if(t in 0f..1f&&u in 0f..1f)t else -1f
    }
}
