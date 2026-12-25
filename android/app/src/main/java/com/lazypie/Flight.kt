package com.lazypie

import kotlin.math.*

/** One computer-flown kite in a Kite Battle. Shares the 400 x 800 airspace with the player. */
class Rival internal constructor(val id:Int){
    var x=0f; var y=0f; var vx=0f; var vy=0f
    /** Rooftop point the rival's line runs down to. */
    var anchorX=0f; var anchorY=0f
    var depth=900f
    var design=2
    /** Sail shape, an index into [Kites.all]. */
    var shape=Kites.CLASSIC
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
    /** While [HOOKED]: where along the player's line the loose kite hangs, 0 at the hand. */
    var hookAt=0f
    /** Seconds this loose kite has hung on the player's line. */
    var hookTime=0f
    /** A sliced loose kite falls fast and can no longer be caught. */
    var sliced=false
    // Sky Festival: a looping routine of moves, and a line fight with another festival kite.
    internal var routine=FloatArray(0)
    internal var step=0
    internal var stepTime=0f
    internal var foe=-1
    internal var brawl=0f
    companion object {
        const val FLYING=0
        const val LOOSE=1
        const val WAITING=2
        const val LAUNCHING=3
        /** A cut kite whose loose line is caught on the player's line. */
        const val HOOKED=4
    }
}

// Coordinates in a 400 x 800 airspace. Advance in 1/120 s steps.
// The forces are tuned for touch steering while keeping lift, drag, gusts and line load.
// [weather] scales the breeze and gusts. With an [opponent] the battle is a tournament match:
// one named rival, and the first to cut three kites wins. A [festival] is a timed sky full of
// kites that also fight each other; the best streak of cuts counts.
class Flight @JvmOverloads constructor(val duel:Boolean, val agile:Boolean, val level:Int = 1,
    val human:Boolean = false, val weather:Int = Weather.CLEAR, val opponent:Flyer? = null,
    val festival:Boolean = false) {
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
    /** Loose lines cut in two by pulling hard across them. */
    var slices=0
    /** Cuts in a row since the player last lost a kite, and the best such run. */
    var streak=0; var bestStreak=0
    var flash=0f; var message=""
    var ringX=252f; var ringY=235f
    var course=0
    var line=1
    var tail=0
    /** Handling of the player's kite. */
    var kite=Kites.get(if(agile)Kites.FIGHTER else Kites.CLASSIC)
    /** While true, rival kites never attack. Used by the first-flight lesson. */
    var calm=false
    /** Nose steering with taps and swipes instead of dragging. Only used in kite fights. */
    var gestures=false
    /** Crossed lines settle the cut by the moves of both kites, without the Cut button. */
    var autoCut=false
    /** Place whose antenna or pole can snag the player's line, or -1 for none. */
    var hazardPlace=-1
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

    // Nose steering. The kite flies where its nose points while the line is pulled.
    /** Direction of the nose in radians, clockwise from straight up. */
    var heading=0f; private set
    /** Turn rate of the nose in radians per second. */
    var spin=0f; private set
    /** Pull left from the last swipe, 0..1.6. It fades in about half a second. */
    var surge=0f; private set
    /** Line being given from the last upward swipe, 0..1.8. */
    var slack=0f; private set
    /** Seconds left in a yank or a run. Either one beats any other move when lines cross. */
    var burst=0f; private set
    /** True while [burst] is a run: line racing out after quick pulls. */
    var running=false; private set
    /** Seconds left of the climb after a launch, before nose steering takes over. */
    var climbing=0f; private set
    private var pullsInRow=0
    private var lastPullAt=-9f
    private var lastMove=Clash.IDLE
    private var moveTime=0f
    /** Turning since a loose kite was hooked. A full turn wraps it and secures it. */
    var wrap=0f; private set
    /** Seconds left of recent steering by drag or tilt. A loose line only hooks a line being flown. */
    private var steered=0f
    private var lastTargetX=targetX
    private var lastTargetY=targetY

    // Line snags on the hazard pole.
    var snagged=false; private set
    /** Seconds of rubbing on the pole; the line breaks at [Hazards.BREAK]. */
    var snagWear=0f; private set
    var sparkX=0f; private set
    var sparkY=0f; private set

    val battle get()=duel&&!human
    val tournament get()=opponent!=null&&battle
    val rivals=ArrayList<Rival>()
    val goal=if(festival)Festival.GOAL else if(duel&&!human&&opponent!=null)Tournament.FIRST_TO
        else if(duel&&!human)battleGoal(level) else if(duel)3 else 8
    val lives=3
    val contactLimit=opponent?.bite?:(3f-.2f*(level-1)).coerceAtLeast(1f)
    /** Seconds the lines must stay crossed before a cut can succeed. */
    val lockTime=opponent?.lock?:(.3f+.05f*level).coerceAtMost(.85f)
    private val maxAttackers=if(festival)2 else if(opponent!=null||level<4)1 else 2
    private val attackChance=opponent?.attack?:(.05f+.03f*level).coerceAtMost(.35f)
    private val dodgeChance=opponent?.dodge?:(.25f+.06f*level).coerceAtMost(.75f)
    private val fightChance=opponent?.fight?:(.15f+.04f*level).coerceAtMost(.5f)
    private val rng=java.util.Random(7919L*level+13L+(opponent?.let{it.round*31L+it.season*977L}?:0L)+
        (if(festival)424243L else 0L))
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
        festival->time>=Festival.SECONDS
        else->points>=goal||rival>=lives
    }
    val won get()=if(festival)bestStreak>=goal else if(battle)points>=goal else points>rival
    val crossing get()=if(battle)engagedRival()>=0
        else loose<=0f&&crossingAt(anchorX+100f,rivalAnchorY,rx,ry)>=0f
    /** Seconds left in a Sky Festival. */
    val timeLeft get()=max(0f,Festival.SECONDS-time)
    /** True while taps and swipes steer the nose rather than the climb after a launch. */
    val nose get()=gestures&&battle&&climbing<=0f&&snapped<=0f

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
        return if(i<0)0f else (rivals[i].hold/(if(autoCut)AUTO_LOCK else lockTime)).coerceIn(0f,1f)
    }

    /** True when a tap on Cut can succeed right now. */
    fun cutReady():Boolean{
        if(over||cooldown>0f||snapped>0f||!duel||snagged)return false
        if(!battle)return crossing
        if(autoCut)return false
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
        if(battle&&autoCut)return
        cooldown=.65f
        vy-=82f
        cutStrength=((tension*(.72f+min(1f,abs(vy)/240f))+abs(reel)*.1f+max(0,reel)*.06f)*linePower*kite.cut)
            .coerceIn(0f,1f)
        if(battle){
            if(snagged){announce("Free your line from the ${poleName()} first");emit(EVENT_MISS);return}
            val i=engagedRival()
            if(i<0){announce("Cross a kite's line first");emit(EVENT_MISS);return}
            val r=rivals[i]
            if(r.hold<lockTime){announce("Wait for the lines to lock");emit(EVENT_MISS);return}
            if(cutStrength<r.strength){announce("Too much slack — pull tighter");emit(EVENT_MISS);return}
            cutRival(r,null)
        }else if(crossing){
            if(cutStrength>=.26f){points++;contact=0f;emit(EVENT_CUT);announce("Clean cut")}
            else{announce("Too much slack — pull tighter");emit(EVENT_MISS)}
        }else{announce("Cross the line first");emit(EVENT_MISS)}
    }

    // ---- Nose steering moves ----

    /** Turns the nose toward [side]: -1 is left, 1 is right. [hard] is a sideways swipe. */
    fun turn(side:Int,hard:Boolean=false){
        if(!nose||side==0)return
        val s=if(side<0)-1f else 1f
        spin=(spin+s*kite.turn*(if(hard)3.6f else 2.3f)).coerceIn(-9f,9f)
        // The flick of the wrist also dips the kite a little toward that side.
        val push=if(hard)70f else 46f
        vx+=cos(heading)*s*push; vy+=sin(heading)*s*push
        move(Clash.PULL,.3f)
    }

    /** A pull from a swipe down. [strength] 0..1 is how hard the swipe was. */
    fun swipePull(strength:Float){
        if(!nose)return
        pullsInRow=if(time-lastPullAt<.55f)pullsInRow+1 else 1
        lastPullAt=time
        surge=(surge*.5f+.55f+.7f*strength.coerceIn(0f,1f)).coerceAtMost(1.6f)
        spin*=.35f
        move(Clash.PULL,.55f)
    }

    /** Line given from a swipe up. Right after three quick pulls the kite runs instead. */
    fun swipeGive(strength:Float){
        if(!nose)return
        if(pullsInRow>=3&&time-lastPullAt<.7f){
            pullsInRow=0
            burst=.8f;running=true;slack=1.1f;surge=0f;spin*=.3f
            move(Clash.BURST,.8f)
            announce("Let it run!",.9f)
            emit(EVENT_YANK)
            return
        }
        pullsInRow=0
        slack=(slack+.6f+.6f*strength.coerceIn(0f,1f)).coerceAtMost(1.8f)
        surge=0f
        // A slack kite falls over the way it leans. A tail keeps it steadier.
        val lean=if(abs(heading)<.08f)(if(spin>=0f)1f else -1f) else sign(heading)
        spin=(spin+lean*kite.sway*(if(tail>0)1.1f else 2.4f)).coerceIn(-9f,9f)
        move(Clash.GIVE,.8f)
    }

    /** A hard yank from a long press. It straightens the kite and drives it along the nose. */
    fun yank(){
        if(!nose)return
        burst=.7f;running=false;spin=0f;surge=0f;pullsInRow=0
        move(Clash.BURST,.7f)
        emit(EVENT_YANK)
    }

    private fun move(kind:Int,seconds:Float){lastMove=kind;moveTime=seconds}

    /** What the player's kite is doing for a line clash. */
    fun playerMove():Int{
        if(burst>0f)return Clash.BURST
        val pulling=reel==1||(gestures&&(surge>.25f||(moveTime>0f&&lastMove==Clash.PULL)))||
            (!gestures&&hypot(vx,vy)>220f)
        val giving=reel==-1||(gestures&&(slack>.2f||(moveTime>0f&&lastMove==Clash.GIVE)))
        return when{
            pulling&&vy>120f->Clash.DIVE
            pulling->Clash.PULL
            giving->Clash.GIVE
            else->Clash.IDLE
        }
    }

    private fun playerPower(move:Int)=when(move){
        Clash.IDLE->0f
        Clash.GIVE->(.3f+.45f*min(1f,slack)+(if(reel==-1).25f else 0f)+(1f-tension)*.2f)*lineDefense*kite.defense
        else->(tension*(.6f+.5f*min(1f,hypot(vx,vy)/260f))+surge*.25f+(if(burst>0f).5f else 0f))*linePower*kite.cut
    }

    /** A rival fights with its line only while attacking; a dodging rival gives line to slip away. */
    private fun rivalMove(r:Rival)=when{
        r.dodge>0f->Clash.GIVE
        r.attack>0f&&r.vy>120f->Clash.DIVE
        r.attack>0f->Clash.PULL
        else->Clash.IDLE
    }

    private fun rivalPower(r:Rival,move:Int)=when(move){
        Clash.IDLE->0f
        Clash.GIVE->r.strength*1.6f
        else->r.strength*(if(r.attack>0f)1.45f else 1.1f)
    }*streakBoost

    /** Festival kites fight harder against a player on a long streak. */
    private val streakBoost get()=if(festival)(1f+.12f*streak).coerceAtMost(3f) else 1f

    /** Festival kites flying their routines keep their lines taut, so they are never idle in a clash. */
    private fun festivalMove(move:Int)=if(festival&&move==Clash.IDLE)Clash.PULL else move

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
        steered=if(abs(targetX-lastTargetX)>.5f||abs(targetY-lastTargetY)>.5f).5f else max(0f,steered-dt)
        lastTargetX=targetX;lastTargetY=targetY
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
        // Swipes, yanks and runs move the line the same way.
        val feed=if(gestures)slack*120f-surge*45f+(if(burst>0f)(if(running)230f else -90f) else 0f) else 0f
        distance=(distance+dt*(-reel*110f+wind*.10f+(gust-.5f)*5f+feed)).coerceIn(345f,620f)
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
        }else if(gestures&&battle&&climbing<=0f){
            noseTick(dt,air,verticalAir)
        }else{
            targetY=(targetY-reel*dt*195f).coerceIn(132f,556f)
            val control=(1.05f-.20f*tension).coerceIn(.78f,1.05f)*lineControl
            val response=kite.response*control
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
            if(climbing>0f){
                climbing-=dt
                if(y<345f){climbing=0f;heading=0f;spin=0f}
            }
        }
        if(human)return
        if(!duel){
            if(hypot(x-ringX,y-ringY)<27f){
                points++;emit(EVENT_GATE);announce("Ring $points of 8")
                nextGate()
            }
        }else{
            snagTick(dt)
            battleTick(dt)
        }
    }

    /**
     * Nose steering. A pull drives the kite along its nose and holds the nose steady. Without a
     * pull the nose rocks, slowly rights itself and turns with taps, and giving line drops the
     * kite back with the wind and sets it spinning.
     */
    private fun noseTick(dt:Float,air:Float,verticalAir:Float){
        val k=kite
        val nx=sin(heading);val ny=-cos(heading)
        var thrust=surge*1050f*k.pull
        if(reel==1)thrust+=560f*k.pull
        if(burst>0f)thrust+=if(running)420f else 2100f*k.pull*(burst/.7f)
        if(snagged)thrust*=.4f
        val steady=(surge+(if(reel==1).6f else 0f)+(if(burst>0f)1f else 0f)).coerceAtMost(1.5f)
        spin*=exp(-dt*(2.4f+6f*steady))
        if(steady<.2f){
            spin+=sin(time*(2.1f+.4f*k.sway)+1.3f)*k.sway*1.5f*dt
            spin-=sin(heading)*.8f*dt
        }
        heading+=spin*dt
        heading=((heading+PI.toFloat())%TWO_PI+TWO_PI)%TWO_PI-PI.toFloat()
        if(rivals.any{it.state==Rival.HOOKED})wrap+=abs(spin)*dt
        val give=slack+(if(reel==-1).7f else 0f)
        val sink=40f-lift*.9f+give*230f
        val drag=3.1f+tension*1.4f
        val buffet=sin(time*12.7f+x*.07f)*cos(time*8.3f-y*.04f)*gust*8f
        vx+=(nx*thrust+air*(1.5f+give*1.4f)+buffet-vx*drag)*dt
        vy+=(ny*thrust+sink+verticalAir*1.2f+buffet*.55f-vy*drag)*dt
        surge=max(0f,surge-dt*2.3f)
        slack=max(0f,slack-dt*1.3f)
        if(burst>0f){burst=max(0f,burst-dt);if(burst<=0f)running=false}
        moveTime=max(0f,moveTime-dt)

        val nextX=x+vx*dt
        val nextY=y+vy*dt
        if(nextX<28f||nextX>372f)vx*=-.16f
        if(nextY<120f||nextY>566f)vy*=-.16f
        x=nextX.coerceIn(28f,372f)
        y=nextY.coerceIn(120f,566f)
        targetX=x;targetY=y

        val speed=hypot(vx,vy)
        val targetTension=((.12f+abs(air)/105f+speed/650f+surge*.35f+(if(burst>0f&&!running).6f else 0f)+
            max(0,reel)*.2f-give*.3f+gust*.09f)*lineLoad).coerceIn(0f,1f)
        tension+=(targetTension-tension)*(1f-exp(-dt*5.5f))
        lineSag=((1f-tension)*34f+(1f-power)*16f+distance*.012f).coerceIn(0f,55f)
    }

    private fun poleName()=Hazards.names[Hazards.kind(max(0,hazardPlace))]

    /** An antenna or pole beside the roof catches the line. A snag drags at the kite and frays the line. */
    private fun snagTick(dt:Float){
        if(hazardPlace<0||snapped>0f){snagged=false;return}
        val px=Hazards.x(hazardPlace)
        val t=Lines.cross(anchorX,anchorY,x,y,px,Hazards.top(hazardPlace),px,Hazards.BOTTOM)
        if(t<0f){
            snagged=false
            snagWear=max(0f,snagWear-dt*.6f)
            return
        }
        if(!snagged){emit(EVENT_SNAG);announce("Line snagged on the ${poleName()}!  Fly clear",1.6f)}
        snagged=true
        sparkX=px;sparkY=anchorY+(y-anchorY)*t
        snagWear+=dt
        surge=0f;if(!running)burst=0f
        vx*=exp(-dt*2.2f);vy+=60f*dt
        if(snagWear>=Hazards.BREAK){snagWear=0f;snagged=false;loseKite(true)}
    }

    private fun relaunch(){
        snapped=0f
        x=118f;y=520f;vx=0f;vy=-40f
        targetX=124f;targetY=320f
        tension=.2f
        grace=2.5f
        heading=0f;spin=0f;surge=0f;slack=0f;burst=0f;running=false
        if(gestures&&battle)climbing=3f
        emit(EVENT_LAUNCH)
    }

    private fun cutRival(r:Rival,how:String?){
        points++
        streak++
        if(streak>bestStreak)bestStreak=streak
        r.state=Rival.LOOSE;r.timer=5f;r.vx=wind*.4f;r.vy=-14f;r.sliced=false
        r.contact=0f;r.attack=0f;r.hold=0f;r.dodge=0f;r.crossed=false;r.cheer=0f;r.foe=-1;r.brawl=0f
        emit(EVENT_CUT)
        if(festival&&streak%Festival.MILESTONE==0)emit(EVENT_STREAK)
        val lead=how?:"Cut!"
        announce(when{
            festival&&streak%Festival.MILESTONE==0->"$streak in a row!  The sky celebrates"
            festival->"$lead  Streak $streak"
            tournament&&points>=goal->"You win the match!"
            tournament->"$lead  You $points : $rival ${opponent?.name}"
            points>=goal->"Level cleared!"
            points==1&&caught==0->"$lead Catch the falling kite"
            else->"$lead  $points of $goal"
        })
    }

    private fun loseKite(broke:Boolean=false){
        rival++
        val streakLost=festival&&streak>0
        streak=0
        emit(EVENT_LOST)
        val name=opponent?.name
        announce(when{
            name!=null&&rival>=lives->"$name wins the match"
            broke&&name!=null->"Your line broke  ·  You $points : $rival"
            name!=null->"$name cut your line  ·  You $points : $rival"
            festival&&broke->"Your line broke on the ${poleName()}"
            festival->if(streakLost)"Your kite was cut  ·  Streak lost" else "Your kite was cut"
            rival>=lives->if(broke)"Your last line broke" else "Your last kite was cut"
            broke->"Your line broke on the ${poleName()}  ·  ${lives-rival} left"
            else->"Your kite was cut  ·  ${lives-rival} left"
        },1.8f)
        snapped=1.6f
        vx=wind*.6f;vy=12f
        surge=0f;slack=0f;burst=0f;running=false;spin=0f;snagged=false;snagWear=0f
        for(o in rivals){
            o.contact=0f;o.hold=0f;if(o.attack>0f){o.attack=0f;o.rest=restTime()}
            // A kite hooked on the cut line falls away with it.
            if(o.state==Rival.HOOKED){o.state=Rival.LOOSE;o.timer=3f;o.vy=40f;o.sliced=true}
        }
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
        if(festival){
            // A crowded sky: kites from rooftops all along the skyline, each with its own routine.
            val count=Festival.KITES
            for(i in 0 until count){
                val r=Rival(i)
                val slot=(i+.5f)/count
                r.design=2+i%6
                r.shape=intArrayOf(Kites.CLASSIC,Kites.PATANG,Kites.FIGHTER,Kites.TUKKAL,Kites.GUDDI)[i%5]
                r.depth=720f+(i*173%640)
                r.phase=i*1.9f
                r.pace=.9f+rng.nextFloat()*.35f
                r.reach=45f+rng.nextFloat()*45f
                r.strength=.24f+rng.nextFloat()*.1f
                r.homeX=(40f+slot*320f+(rng.nextFloat()-.5f)*24f).coerceIn(50f,350f)
                r.homeY=150f+(i*67%220)
                r.anchorX=-60f+slot*520f+(rng.nextFloat()-.5f)*40f
                r.anchorY=468f+(i*41%64)
                r.x=r.homeX;r.y=r.homeY
                r.rest=1.5f+rng.nextFloat()*3f
                r.routine=Festival.routine(i,level.toLong())
                r.step=i%8;r.stepTime=r.routine[r.step*2+1]
                rivals.add(r)
            }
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
                Rival.HOOKED->hangRival(r,dt)
                Rival.WAITING->{r.timer-=dt;if(r.timer<=0f)launchRival(r)}
                else->riseRival(r,dt)
            }
            if(over)return
        }
        if(festival)brawls(dt)
    }

    /** Moves one flying rival. Returns true when it starts a new attack. */
    private fun flyRival(r:Rival,dt:Float,attackers:Int):Boolean{
        var started=false
        r.rest=max(0f,r.rest-dt)
        if(r.attack>0f){
            r.attack-=dt
            if(r.attack<=0f){r.attack=0f;r.rest=restTime();r.contact=0f}
        }else if(festival){
            started=festivalStep(r,dt,attackers)
        }else if(!calm&&snapped<=0f&&grace<=0f&&r.rest<=0f&&attackers<maxAttackers&&
            rng.nextFloat()<attackChance*dt){
            r.attack=4f+rng.nextFloat()*3f
            r.aim=aimFor()
            started=true
        }
        val crossed=snapped<=0f&&crossingAt(r.anchorX,r.anchorY,r.x,r.y)>=0f
        if(crossed&&!r.crossed&&r.attack<=0f){
            // A crossed kite either slips away or turns to fight. With automatic cutting a crossing
            // settles by itself, so during the launch grace every crossed kite slips away.
            val roll=rng.nextFloat()
            if(roll<dodgeChance||autoCut&&grace>0f)r.dodge=1.2f+rng.nextFloat()*.6f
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
        }else if(festival&&r.routine.isNotEmpty()){
            val aim=festivalTarget(r)
            tx=aim[0]; ty=aim[1]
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
        if(autoCut){
            // Crossed lines settle the cut as soon as they bite.
            r.contact=0f
            if(crossed&&grace<=0f&&!calm&&!snagged&&r.hold>=AUTO_LOCK)clash(r)
        }else if(r.attack>0f&&grace<=0f&&crossed){
            // The lines rub. A slack line wears through faster; a moving line resists.
            val rate=(if(tension<.25f)1.35f else 1f)*(if(reel!=0).65f else 1f)*lineDefense/kite.defense
            r.contact+=dt*rate
            danger=max(danger,(r.contact/contactLimit).coerceAtMost(1f))
            if(r.contact>=contactLimit){loseKite();r.cheer=2.6f}
        }else r.contact=max(0f,r.contact-dt*1.5f)
        return started
    }

    /**
     * Settles an automatic cut between the player's line and [r]'s line. An idle line stays crossed
     * with an idle or slipping one until somebody fights, so a cut always comes from a real move.
     */
    private fun clash(r:Rival){
        val me=playerMove()
        val them=festivalMove(rivalMove(r))
        if(me==Clash.IDLE&&(them==Clash.IDLE||them==Clash.GIVE))return
        var mine=Clash.firstWins(me,playerPower(me),them,rivalPower(r,them),rng.nextFloat())
        // Early in a festival streak the crowd forgives a player who was fighting back.
        if(!mine&&festival&&me!=Clash.IDLE&&rng.nextFloat()<Festival.assist(streak))mine=true
        r.hold=0f
        if(mine)cutRival(r,Clash.names[me]) else {loseKite();r.cheer=2.6f}
    }

    /** Advances a festival kite's routine. Returns true when a hunt starts an attack. */
    private fun festivalStep(r:Rival,dt:Float,attackers:Int):Boolean{
        r.stepTime-=dt
        if(r.stepTime>0f)return false
        r.step=(r.step+1)%(r.routine.size/2)
        r.stepTime=r.routine[r.step*2+1]
        if(r.routine[r.step*2].toInt()==Festival.HUNT&&!calm&&snapped<=0f&&grace<=0f&&r.rest<=0f&&
            attackers<maxAttackers){
            r.attack=3f+rng.nextFloat()*2f
            r.aim=aimFor()
            return true
        }
        return false
    }

    private val aim=FloatArray(2)
    private fun festivalTarget(r:Rival):FloatArray{
        when(r.routine[r.step*2].toInt()){
            Festival.CLIMB->{aim[0]=r.homeX+sin(time*.9f+r.phase)*30f;aim[1]=r.homeY-95f}
            Festival.SWOOP->{
                val side=if(r.id%2==0)1f else -1f
                aim[0]=r.homeX+side*110f*sin(time*1.3f+r.phase);aim[1]=r.homeY+105f
            }
            Festival.DRIFT->{aim[0]=r.x+wind*1.2f;aim[1]=r.y+45f}
            Festival.BRAWL->{
                // Cross the nearest festival kite's line from this kite's own side.
                var o:Rival?=null;var best=1e9f
                for(other in rivals){
                    if(other===r||other.state!=Rival.FLYING)continue
                    val d=hypot(other.x-r.x,other.y-r.y)
                    if(d<best){best=d;o=other}
                }
                if(o==null){aim[0]=r.homeX;aim[1]=r.homeY}
                else{
                    val lx=o.x-o.anchorX;val ly=o.y-o.anchorY
                    val length=max(1f,hypot(lx,ly))
                    var nx=-ly/length;var ny=lx/length
                    if((r.anchorX-o.anchorX)*nx+(r.anchorY-o.anchorY)*ny>0f){nx=-nx;ny=-ny}
                    aim[0]=o.anchorX+lx*.62f+nx*44f;aim[1]=o.anchorY+ly*.62f+ny*44f
                }
            }
            else->{
                aim[0]=r.homeX+sin(time*.7f*r.pace+r.phase)*r.reach
                aim[1]=r.homeY+sin(time*1.1f*r.pace+r.phase*1.7f)*r.reach*.55f
            }
        }
        return aim
    }

    /** Festival kites whose lines stay crossed fight it out. The loser falls and can be caught. */
    private fun brawls(dt:Float){
        for(i in rivals.indices){
            val a=rivals[i]
            if(a.state!=Rival.FLYING)continue
            for(j in i+1 until rivals.size){
                val b=rivals[j]
                if(b.state!=Rival.FLYING)continue
                if(Lines.cross(a.anchorX,a.anchorY,a.x,a.y,b.anchorX,b.anchorY,b.x,b.y)<0f){
                    if(a.foe==j){a.brawl=max(0f,a.brawl-dt*2f);if(a.brawl<=0f)a.foe=-1}
                    continue
                }
                if(a.foe!=j){a.foe=j;a.brawl=0f}
                a.brawl+=dt
                if(a.brawl<.9f)continue
                val aWins=rng.nextFloat()*(a.strength+b.strength)<a.strength
                val loser=if(aWins)b else a
                val winner=if(aWins)a else b
                loser.state=Rival.LOOSE;loser.timer=5f;loser.vx=wind*.4f;loser.vy=-10f;loser.sliced=false
                loser.attack=0f;loser.contact=0f;loser.hold=0f;loser.dodge=0f;loser.crossed=false
                loser.foe=-1;loser.brawl=0f
                winner.cheer=2f;a.foe=-1;a.brawl=0f
                emit(EVENT_FAR_CUT)
                break
            }
        }
    }

    /** True when the player is pulling hard enough to slice a loose line or shake off a hooked kite. */
    private fun hardPull()=burst>0f||surge>1.05f||(reel==1&&tension>.86f)

    /** A loose line only catches on a line that is being flown, not on one left idle. */
    private fun lineMoving()=reel!=0||
        if(gestures&&climbing<=0f)surge>.1f||slack>.1f||burst>0f||abs(spin)>.6f else steered>0f

    private fun fallRival(r:Rival,dt:Float){
        r.timer-=dt
        r.vy+=(58f-r.vy)*dt*1.1f
        r.vx+=(wind*.8f-r.vx)*dt*.8f
        r.x+=r.vx*dt; r.y+=r.vy*dt
        r.angle+=dt*2.6f
        if(snapped<=0f&&!r.sliced&&r.timer<4f){
            // The loose line trails below the falling kite, as drawn. Near the hand it would
            // only brush the roof, so only the upper part of the player's line can hook it.
            val sway=sin((time*3f+r.phase)*1.3f)
            val t=if(lineMoving())crossingAt(r.x,r.y,r.x-8f*sway,r.y+78f) else -1f
            if(t>=.2f){
                if(hardPull()){
                    slices++;r.sliced=true;r.timer=min(r.timer,1.6f);r.vy=max(r.vy,150f)
                    emit(EVENT_SLICE);announce("Sliced!  +1")
                }else{
                    r.state=Rival.HOOKED;r.hookAt=t.coerceIn(.15f,.92f);r.hookTime=0f;wrap=0f
                    emit(EVENT_HOOK)
                    announce(if(gestures)"Hooked!  Hold steady or spin to wrap it" else "Hooked!  Hold steady to reel it in")
                }
                return
            }
        }
        if(snapped<=0f&&!r.sliced&&lineMoving()&&hypot(x-r.x,y-r.y)<40f){
            caught++;emit(EVENT_CATCH);announce("Caught!  +50")
            r.state=Rival.WAITING;r.timer=waitTime()+.4f
        }else if(r.timer<=0f||r.y>560f||r.x< -60f||r.x>460f){
            r.state=Rival.WAITING;r.timer=waitTime()
        }
    }

    /** A hooked kite hangs below the player's line. Holding steady or a full turn of the nose reels it in. */
    private fun hangRival(r:Rival,dt:Float){
        val hx=anchorX+(x-anchorX)*r.hookAt
        val hy=anchorY+(y-anchorY)*r.hookAt
        r.vx+=((hx-r.x)*16f-r.vx*6f)*dt
        r.vy+=((hy+30f-r.y)*16f-r.vy*6f)*dt
        r.x+=r.vx*dt; r.y+=r.vy*dt
        r.angle+=dt*1.2f
        r.hookTime+=dt
        if(hardPull()&&r.hookTime<HOOK_SECURE&&wrap<WRAP_SECURE){
            r.state=Rival.LOOSE;r.timer=3f;r.vy=60f;r.sliced=true
            emit(EVENT_MISS);announce("It slipped off your line")
            return
        }
        if(r.hookTime>=HOOK_SECURE||wrap>=WRAP_SECURE){
            caught++;emit(EVENT_CATCH);announce("Reeled in!  +50")
            r.state=Rival.WAITING;r.timer=waitTime()+.4f
        }
    }

    /** How far the hooked kite is toward being reeled in, 0..1, or -1 when none is hooked. */
    fun hookProgress(r:Rival)=if(r.state!=Rival.HOOKED)-1f
        else max(r.hookTime/HOOK_SECURE,wrap/WRAP_SECURE).coerceIn(0f,1f)

    private fun launchRival(r:Rival){
        // A fresh kite climbs out of its rooftop toward a new patrol spot.
        r.homeX=(r.homeX+(rng.nextFloat()-.5f)*90f).coerceIn(60f,340f)
        r.homeY=165f+rng.nextFloat()*190f
        r.cheer=0f
        r.state=Rival.LAUNCHING
        r.x=r.anchorX.coerceIn(30f,370f); r.y=470f
        r.vx=0f; r.vy=-30f
        r.contact=0f; r.attack=0f; r.rest=2.5f+rng.nextFloat()*2f
        r.hold=0f; r.dodge=0f; r.crossed=false; r.sliced=false; r.foe=-1; r.brawl=0f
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
        const val EVENT_SLICE=64
        const val EVENT_HOOK=128
        const val EVENT_SNAG=256
        /** A festival streak reached a multiple of [Festival.MILESTONE]. */
        const val EVENT_STREAK=512
        /** Two festival kites fought and one fell. */
        const val EVENT_FAR_CUT=1024
        const val EVENT_YANK=2048
        /** Seconds crossed lines need before an automatic cut. */
        const val AUTO_LOCK=.16f
        /** Seconds a hooked kite must hang on the line before it is reeled in. */
        const val HOOK_SECURE=2.2f
        /** Radians of turning that wrap a hooked kite onto the line. */
        const val WRAP_SECURE=6.2832f
        private const val TWO_PI=6.2831855f
        /** Kites to cut to clear a Kite Battle level. */
        @JvmStatic fun battleGoal(level:Int)=min(8,2+max(1,level))
        /** CPU kites flying at once in a Kite Battle level. */
        @JvmStatic fun battleKites(level:Int)=min(6,2+max(1,level))
    }
}
