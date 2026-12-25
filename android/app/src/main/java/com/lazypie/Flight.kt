package com.lazypie

import kotlin.math.*

/** One computer-flown kite in a Kite Battle. Shares the 400 x 800 airspace with the player. */
class Rival internal constructor(val id:Int){
    var x=0f; var y=0f; var vx=0f; var vy=0f
    /** Rooftop point the rival's line runs down to. */
    var anchorX=0f; var anchorY=0f
    var depth=900f
    var design=2
    var state=FLYING
    var timer=0f
    var homeX=200f; var homeY=260f
    var phase=0f; var pace=1f; var reach=60f
    /** Seconds left in the current attack on the player's line. */
    var attack=0f
    var rest=0f
    var aim=.75f
    /** Seconds this kite's line has rubbed the player's line during an attack. */
    var contact=0f
    /** Seconds the two lines have stayed crossed. A cut needs the lines locked first. */
    var hold=0f
    /** Seconds left while this kite slips away from a crossed line. */
    var dodge=0f
    internal var crossed=false
    var angle=0f
    /** Cut strength the player needs to cut this kite's line. */
    var strength=.24f
    /** Seconds left in this flyer's celebration after cutting the player's line. */
    var cheer=0f
    companion object {
        const val FLYING=0
        const val LOOSE=1
        const val WAITING=2
        const val LAUNCHING=3
    }
}

// Coordinates in a 400 x 800 airspace. Advance in 1/120 s steps.
// The forces are tuned for touch steering while keeping lift, drag, gusts and line load.
// [weather] scales the breeze and gusts. With an [opponent] the battle is a tournament match:
// one named rival, and the first to cut three kites wins.
class Flight @JvmOverloads constructor(val duel:Boolean, val agile:Boolean, val level:Int = 1,
    val human:Boolean = false, val weather:Int = Weather.CLEAR, val opponent:Flyer? = null) {
    var time=0f
    var x=124f; var y=300f
    var vx=0f; var vy=0f
    var targetX=x; var targetY=y
    var wind=0f; var tension=0f
    var rx=310f; var ry=248f
    var reel=0
    var distance=460f
    var anchorX=152f
    var anchorY=686f
    var rivalAnchorY=686f
    var points=0; var rival=0
    var contact=0f
    var cooldown=0f
    var loose=0f
    var caught=0
    var flash=0f; var message=""
    var ringX=252f; var ringY=235f
    var course=0
    var line=1
    var tail=0
    /** While true, rival kites never attack. Used by the first-flight lesson. */
    var calm=false
    /** Bit flags from [EVENT_CUT] and the other events, raised until the caller clears them. */
    var events=0
    /** Seconds left in the fall after a rival cut the player's line. */
    var snapped=0f; private set
    private var grace=3f

    // Atmosphere and airframe telemetry consumed by the renderer, HUD and sound.
    var gust=0f; private set
    var power=0f; private set
    var airspeed=0f; private set
    var lift=0f; private set
    var turbulence=0f; private set
    var lineSag=0f; private set
    var windY=0f; private set
    var cutStrength=0f; private set
    /** How close the most dangerous attacker is to cutting the player, 0..1. */
    var danger=0f; private set

    val battle get()=duel&&!human
    val tournament get()=opponent!=null&&battle
    val rivals=ArrayList<Rival>()
    val goal=if(duel&&!human&&opponent!=null)Tournament.FIRST_TO else if(duel&&!human)battleGoal(level) else if(duel)3 else 8
    val lives=3
    val contactLimit=opponent?.bite?:(3f-.2f*(level-1)).coerceAtLeast(1f)
    /** Seconds the lines must stay crossed before a cut can succeed. */
    val lockTime=opponent?.lock?:(.3f+.05f*level).coerceAtMost(.85f)
    private val maxAttackers=if(opponent!=null||level<4)1 else 2
    private val attackChance=opponent?.attack?:(.05f+.03f*level).coerceAtMost(.35f)
    private val dodgeChance=opponent?.dodge?:(.25f+.06f*level).coerceAtMost(.75f)
    private val fightChance=opponent?.fight?:(.15f+.04f*level).coerceAtMost(.5f)
    private val rng=java.util.Random(7919L*level+13L+(opponent?.let{it.round*31L+it.season*977L}?:0L))
    private val windScale=Weather.wind(weather)
    private val gustScale=Weather.gusts(weather)

    init { if(duel&&!human)spawnRivals() }

    private val linePower get()=when(line){0->.9f;2->1.15f;else->1f}
    private val lineDefense get()=when(line){0->1.15f;2->.85f;else->1f}
    private val lineControl get()=when(line){0->1.08f;2->.94f;else->1f}
    private val lineLoad get()=when(line){0->.9f;2->1.12f;else->1f}

    val over get()=when{
        !duel->points>=8
        human->points>=3||rival>=3
        else->points>=goal||rival>=lives
    }
    val won get()=if(battle)points>=goal else points>rival
    val crossing get()=if(battle)engagedRival()>=0
        else loose<=0f&&crossingAt(anchorX+100f,rivalAnchorY,rx,ry)>=0f

    /**
     * Where the player's line (hand to kite) crosses the segment from (cx,cy) to (dx,dy).
     * Returns the fraction along the player's line, or -1 when the segments do not cross.
     */
    fun crossingAt(cx:Float,cy:Float,dx:Float,dy:Float):Float{
        val rx1=x-anchorX; val ry1=y-anchorY
        val sx=dx-cx; val sy=dy-cy
        val den=rx1*sy-ry1*sx
        if(abs(den)<1e-4f)return -1f
        val qx=cx-anchorX; val qy=cy-anchorY
        val t=(qx*sy-qy*sx)/den
        val u=(qx*ry1-qy*rx1)/den
        return if(t in 0f..1f&&u in 0f..1f)t else -1f
    }

    /** Index of the rival whose line the player's line is crossing, preferring attackers. */
    fun engagedRival():Int{
        if(!battle||snapped>0f)return -1
        var best=-1; var score=-1f
        for(i in rivals.indices){
            val r=rivals[i]
            if(r.state!=Rival.FLYING)continue
            val t=crossingAt(r.anchorX,r.anchorY,r.x,r.y)
            if(t<0f)continue
            val s=t+r.contact+r.hold+(if(r.attack>0f)1f else 0f)
            if(s>score){score=s;best=i}
        }
        return best
    }

    /** How far the engaged lines are toward locking, 0..1. */
    fun lockProgress():Float{
        val i=engagedRival()
        return if(i<0)0f else (rivals[i].hold/lockTime).coerceIn(0f,1f)
    }

    /** True when a tap on Cut can succeed right now. */
    fun cutReady():Boolean{
        if(over||cooldown>0f||snapped>0f||!duel)return false
        if(!battle)return crossing
        val i=engagedRival()
        return i>=0&&rivals[i].hold>=lockTime
    }

    private fun announce(text:String,seconds:Float=1.35f){message=text;flash=seconds}
    private fun emit(event:Int){events=events or event}

    private fun localWind(px:Float,py:Float):Float {
        // Altitude shear and travelling gust cells make different parts of
        // the same sky feel different without introducing random frame noise.
        val shear=(340f-py)*.012f
        val cell=sin(px*.021f+time*1.7f)*cos(py*.014f-time*.9f)*gustScale
        return (wind+(gust-.42f)*15f+cell*2.4f+shear).coerceIn(-48f*windScale,50f*windScale)
    }
    private fun gustFrom(front:Float,cells:Float)=
        ((front*.45f+cells*.55f)*.5f*gustScale+.5f).coerceIn(0f,1f).let{it*it}
    private fun nextGate(){
        when(course){
            1->{
                ringX=if(points%2==0)72f+(points%3)*12f else 328f-(points%3)*10f
                ringY=176f+(points*97%285)
            }
            2->{
                ringX=64f+(points*137%272)
                ringY=142f+(points*53%168)
            }
            else->{
                ringX=if(ringX>200) 66f+points*9 else 340f-points*6
                ringY=166f+(points*151%330)
            }
        }
    }

    /** A sharp tug on the line. Cuts a crossed line when the line is tight enough. */
    fun pull(){
        if(over||cooldown>0f||!duel||snapped>0f)return
        cooldown=.65f
        vy-=82f
        cutStrength=((tension*(.72f+min(1f,abs(vy)/240f))+abs(reel)*.1f+max(0,reel)*.06f)*linePower)
            .coerceIn(0f,1f)
        if(battle){
            val i=engagedRival()
            if(i<0){announce("Cross a kite's line first");emit(EVENT_MISS);return}
            val r=rivals[i]
            if(r.hold<lockTime){announce("Wait for the lines to lock");emit(EVENT_MISS);return}
            if(cutStrength<r.strength){announce("Too much slack — pull tighter");emit(EVENT_MISS);return}
            points++
            r.state=Rival.LOOSE;r.timer=5f;r.vx=wind*.4f;r.vy=-14f
            r.contact=0f;r.attack=0f;r.hold=0f;r.dodge=0f;r.crossed=false;r.cheer=0f
            emit(EVENT_CUT)
            announce(when{
                tournament&&points>=goal->"You win the match!"
                tournament->"Cut!  You $points : $rival ${opponent?.name}"
                points>=goal->"Level cleared!"
                points==1&&caught==0->"Cut! Catch the falling kite"
                else->"Cut!  $points of $goal"
            })
        }else if(crossing){
            if(cutStrength>=.26f){points++;contact=0f;emit(EVENT_CUT);announce("Clean cut")}
            else{announce("Too much slack — pull tighter");emit(EVENT_MISS)}
        }else{announce("Cross the line first");emit(EVENT_MISS)}
    }

    // Multiplayer snapshots carry wind and position but not the derived
    // airframe state. Reconstruct it locally for identical kite animation.
    fun syncAtmosphere(){
        val front=sin(time*.63f+x*.008f+y*.004f)
        val cells=sin(x*.024f+time*1.9f)*cos(y*.017f-time*1.15f)
        gust=gustFrom(front,cells)
        val air=localWind(x,y)
        windY=(sin(time*1.7f+x*.015f)+.5f*sin(time*3.1f+y*.02f))*(2.2f+gust*3.8f)
        turbulence=((abs(cells)*.65f+gust*.35f)*gustScale).coerceIn(0f,1f)
        power=(abs(air)/32f).coerceIn(0f,1f)
        airspeed=hypot(air-vx*.08f,windY-vy*.08f)
        lift=(abs(air)*1.08f+air*air*.022f)*(.72f+.28f*power)
        lineSag=((1f-tension)*34f+(1f-power)*16f+distance*.012f).coerceIn(0f,55f)
    }

    fun tick(dt:Float){
        if(over)return
        time+=dt
        cooldown=max(0f,cooldown-dt);flash=max(0f,flash-dt)
        cutStrength=max(0f,cutStrength-dt*.4f)

        // A slow pressure cycle rides under the two-wave breeze.
        wind=((sin(time*1.22f)*23f+sin(time*2.91f+1f)*11f)*windScale+9f+
            sin(time*.17f)*5f).coerceIn(-42f*windScale,46f*windScale)
        val front=sin(time*.63f+x*.008f+y*.004f)
        val cells=sin(x*.024f+time*1.9f)*cos(y*.017f-time*1.15f)
        val gustTarget=gustFrom(front,cells)
        gust+=(gustTarget-gust)*(1f-exp(-dt*1.8f))
        val air=localWind(x,y)
        val verticalAir=(sin(time*1.7f+x*.015f)+
            .5f*sin(time*3.1f+y*.02f))*(2.2f+gust*3.8f)
        windY=verticalAir
        turbulence=((abs(cells)*.65f+gust*.35f)*gustScale).coerceIn(0f,1f)

        val targetPower=(abs(air)/32f).coerceIn(0f,1f)
        power+=(targetPower-power)*(1f-exp(-dt*1.7f))
        val flowX=air*3.15f-vx*(6.8f+.8f*tension)
        val flowY=verticalAir*2.2f-vy*(6.5f+.7f*tension)
        airspeed=hypot(air-vx*.08f,verticalAir-vy*.08f)
        lift=(abs(air)*1.08f+air*air*.022f)*(.72f+.28f*power)

        // Pulling hauls line in: the kite climbs, comes closer and the line tightens.
        // Releasing feeds line out: the kite drifts back and sinks as the line slackens.
        distance=(distance+dt*(-reel*110f+wind*.10f+(gust-.5f)*5f)).coerceIn(345f,620f)
        if(snapped>0f){
            // The line was cut. The kite tumbles away until a new one is launched.
            snapped-=dt
            vy+=(95f-vy)*dt*1.4f
            vx+=(air*1.1f-vx)*dt
            x=(x+vx*dt).coerceIn(28f,372f)
            y=(y+vy*dt).coerceIn(120f,566f)
            tension+=(0f-tension)*(1f-exp(-dt*6f))
            lineSag=40f
            if(snapped<=0f)relaunch()
        }else{
            targetY=(targetY-reel*dt*195f).coerceIn(132f,556f)
            val control=(1.05f-.20f*tension).coerceIn(.78f,1.05f)*lineControl
            val response=(if(agile) 30f else 19f)*control
            val buffet=sin(time*12.7f+x*.07f)*cos(time*8.3f-y*.04f)*gust*8f
            vx+=( (targetX-x)*response+flowX+buffet )*dt
            vy+=( (targetY-y)*18f*control-lift+flowY+buffet*.55f )*dt

            // Soft airspace boundaries bleed speed instead of pinning the kite.
            val nx=x+vx*dt
            val ny=y+vy*dt
            if(nx<28f||nx>372f)vx*=-.16f
            if(ny<120f||ny>566f)vy*=-.16f
            x=nx.coerceIn(28f,372f)
            y=ny.coerceIn(120f,566f)

            val maneuver=hypot(vx,vy)
            val targetTension=((.10f+abs(air)/105f+maneuver/700f+max(0,reel)*.20f-max(0,-reel)*.12f+
                gust*.09f+abs(air-wind)/90f)*lineLoad).coerceIn(0f,1f)
            tension+=(targetTension-tension)*(1f-exp(-dt*5.5f))
            lineSag=((1f-tension)*34f+(1f-power)*16f+distance*.012f).coerceIn(0f,55f)
        }
        if(human)return
        if(!duel){
            if(hypot(x-ringX,y-ringY)<27f){
                points++;emit(EVENT_GATE);announce("Ring $points of 8")
                nextGate()
            }
        }else battleTick(dt)
    }

    private fun relaunch(){
        snapped=0f
        x=118f;y=520f;vx=0f;vy=-40f
        targetX=124f;targetY=320f
        tension=.2f
        grace=2.5f
        emit(EVENT_LAUNCH)
    }

    private fun loseKite(){
        rival++
        emit(EVENT_LOST)
        val name=opponent?.name
        announce(when{
            name!=null&&rival>=lives->"$name wins the match"
            name!=null->"$name cut your line  ·  You $points : $rival"
            rival>=lives->"Your last kite was cut"
            else->"Your kite was cut  ·  ${lives-rival} left"
        },1.8f)
        snapped=1.6f
        vx=wind*.6f;vy=12f
        for(o in rivals){o.contact=0f;o.hold=0f;if(o.attack>0f){o.attack=0f;o.rest=restTime()}}
    }

    private fun restTime()=opponent?.let{it.rest*(.7f+rng.nextFloat()*.6f)}
        ?:(3f+rng.nextFloat()*3f-level*.15f).coerceAtLeast(1.5f)
    private fun waitTime()=if(opponent!=null)1.2f+rng.nextFloat()*.8f else 2f+rng.nextFloat()*1.6f
    private fun aimFor()=if(opponent?.low==true).32f+rng.nextFloat()*.18f else .6f+rng.nextFloat()*.3f

    private fun spawnRivals(){
        val o=opponent
        if(o!=null){
            // A tournament match: one named flyer on the rooftop to the right.
            val r=Rival(0)
            r.design=o.design;r.depth=820f;r.phase=1.3f;r.pace=o.pace;r.reach=70f
            r.strength=o.strength;r.homeX=255f;r.homeY=235f
            r.anchorX=332f;r.anchorY=496f
            r.x=r.homeX;r.y=r.homeY;r.rest=2.5f+rng.nextFloat()*1.5f
            rivals.add(r)
            return
        }
        val count=battleKites(level)
        for(i in 0 until count){
            val r=Rival(i)
            val slot=(i+.5f)/count
            r.design=2+i%6
            r.depth=760f+(i*173%520)
            r.phase=i*1.9f
            r.pace=(.8f+.05f*level+rng.nextFloat()*.2f).coerceAtMost(1.45f)
            r.reach=45f+rng.nextFloat()*40f
            r.strength=(.22f+.012f*(level-1)+rng.nextFloat()*.03f).coerceAtMost(.38f)
            r.homeX=(50f+slot*300f+(rng.nextFloat()-.5f)*30f).coerceIn(60f,340f)
            r.homeY=165f+(i*97%190)
            r.anchorX=-40f+slot*480f+(rng.nextFloat()-.5f)*60f
            r.anchorY=472f+(i*37%56)
            r.x=r.homeX;r.y=r.homeY
            r.rest=2f+rng.nextFloat()*4f
            rivals.add(r)
        }
    }

    private fun battleTick(dt:Float){
        grace=max(0f,grace-dt)
        danger=0f
        for(r in rivals)r.cheer=max(0f,r.cheer-dt)
        var attackers=0
        for(r in rivals)if(r.state==Rival.FLYING&&r.attack>0f)attackers++
        for(r in rivals){
            when(r.state){
                Rival.FLYING->if(flyRival(r,dt,attackers))attackers++
                Rival.LOOSE->fallRival(r,dt)
                Rival.WAITING->{r.timer-=dt;if(r.timer<=0f)launchRival(r)}
                else->riseRival(r,dt)
            }
            if(over)return
        }
    }

    /** Moves one flying rival. Returns true when it starts a new attack. */
    private fun flyRival(r:Rival,dt:Float,attackers:Int):Boolean{
        var started=false
        r.rest=max(0f,r.rest-dt)
        if(r.attack>0f){
            r.attack-=dt
            if(r.attack<=0f){r.attack=0f;r.rest=restTime();r.contact=0f}
        }else if(!calm&&snapped<=0f&&grace<=0f&&r.rest<=0f&&attackers<maxAttackers&&
            rng.nextFloat()<attackChance*dt){
            r.attack=4f+rng.nextFloat()*3f
            r.aim=aimFor()
            started=true
        }
        val crossed=snapped<=0f&&crossingAt(r.anchorX,r.anchorY,r.x,r.y)>=0f
        if(crossed&&!r.crossed&&r.attack<=0f){
            // A crossed kite either slips away or turns to fight.
            val roll=rng.nextFloat()
            if(roll<dodgeChance)r.dodge=1.2f+rng.nextFloat()*.6f
            else if(!calm&&grace<=0f&&attackers<maxAttackers&&roll<dodgeChance+fightChance){
                r.attack=4f+rng.nextFloat()*2f;r.aim=aimFor();started=true
            }
        }
        r.crossed=crossed
        r.hold=if(crossed)r.hold+dt else max(0f,r.hold-dt*2f)
        r.dodge=max(0f,r.dodge-dt)
        var tx:Float; var ty:Float
        if(r.dodge>0f&&r.attack<=0f){
            // Move back to the rival's own side of the player's line.
            val lx=x-anchorX; val ly=y-anchorY
            val length=max(1f,hypot(lx,ly))
            var nx=-ly/length; var ny=lx/length
            if((r.anchorX-anchorX)*nx+(r.anchorY-anchorY)*ny<0f){nx=-nx;ny=-ny}
            tx=r.x+nx*70f; ty=r.y+ny*70f
        }else if(r.attack>0f&&snapped<=0f){
            // Put this kite's line across the player's line, close to the player's kite.
            val lx=x-anchorX; val ly=y-anchorY
            val length=max(1f,hypot(lx,ly))
            var nx=-ly/length; var ny=lx/length
            if((r.anchorX-anchorX)*nx+(r.anchorY-anchorY)*ny>0f){nx=-nx;ny=-ny}
            tx=anchorX+lx*r.aim+nx*48f
            ty=anchorY+ly*r.aim+ny*48f
        }else{
            tx=r.homeX+sin(time*.7f*r.pace+r.phase)*r.reach
            ty=r.homeY+sin(time*1.1f*r.pace+r.phase*1.7f)*r.reach*.55f
        }
        tx=tx.coerceIn(36f,364f); ty=ty.coerceIn(140f,470f)
        val k=(if(r.dodge>0f)6f else if(r.attack>0f)5.5f else 3.2f)*r.pace
        r.vx+=((tx-r.x)*k-r.vx*3.4f+wind*.6f)*dt
        r.vy+=((ty-r.y)*k-r.vy*3.4f)*dt
        r.x=(r.x+r.vx*dt).coerceIn(30f,370f)
        r.y=(r.y+r.vy*dt).coerceIn(130f,480f)
        r.angle=(-r.vx*.004f+sin(time*2.1f+r.phase)*.12f).coerceIn(-.7f,.7f)
        if(r.attack>0f&&grace<=0f&&crossed){
            // The lines rub. A slack line wears through faster; a moving line resists.
            val rate=(if(tension<.25f)1.35f else 1f)*(if(reel!=0).65f else 1f)*lineDefense
            r.contact+=dt*rate
            danger=max(danger,(r.contact/contactLimit).coerceAtMost(1f))
            if(r.contact>=contactLimit){loseKite();r.cheer=2.6f}
        }else r.contact=max(0f,r.contact-dt*1.5f)
        return started
    }

    private fun fallRival(r:Rival,dt:Float){
        r.timer-=dt
        r.vy+=(58f-r.vy)*dt*1.1f
        r.vx+=(wind*.8f-r.vx)*dt*.8f
        r.x+=r.vx*dt; r.y+=r.vy*dt
        r.angle+=dt*2.6f
        if(snapped<=0f&&hypot(x-r.x,y-r.y)<40f){
            caught++;emit(EVENT_CATCH);announce("Caught!  +50")
            r.state=Rival.WAITING;r.timer=waitTime()+.4f
        }else if(r.timer<=0f||r.y>560f||r.x< -60f||r.x>460f){
            r.state=Rival.WAITING;r.timer=waitTime()
        }
    }

    private fun launchRival(r:Rival){
        // A fresh kite climbs out of its rooftop toward a new patrol spot.
        r.homeX=(r.homeX+(rng.nextFloat()-.5f)*90f).coerceIn(60f,340f)
        r.homeY=165f+rng.nextFloat()*190f
        r.cheer=0f
        r.state=Rival.LAUNCHING
        r.x=r.anchorX.coerceIn(30f,370f); r.y=470f
        r.vx=0f; r.vy=-30f
        r.contact=0f; r.attack=0f; r.rest=2.5f+rng.nextFloat()*2f
        r.hold=0f; r.dodge=0f; r.crossed=false
    }

    private fun riseRival(r:Rival,dt:Float){
        r.vx+=((r.homeX-r.x)*2.4f-r.vx*2.8f)*dt
        r.vy+=((r.homeY-r.y)*2.4f-r.vy*2.8f)*dt
        r.x+=r.vx*dt; r.y+=r.vy*dt
        r.angle=sin(time*3f+r.phase)*.25f
        if(abs(r.y-r.homeY)<20f&&abs(r.vy)<60f)r.state=Rival.FLYING
    }

    companion object {
        const val EVENT_CUT=1
        const val EVENT_LOST=2
        const val EVENT_CATCH=4
        const val EVENT_MISS=8
        const val EVENT_GATE=16
        const val EVENT_LAUNCH=32
        /** Kites to cut to clear a Kite Battle level. */
        @JvmStatic fun battleGoal(level:Int)=min(8,2+max(1,level))
        /** CPU kites flying at once in a Kite Battle level. */
        @JvmStatic fun battleKites(level:Int)=min(6,2+max(1,level))
    }
}
