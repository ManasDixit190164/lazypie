package com.lazypie

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.*
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import com.facebook.react.bridge.*
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.*

class KiteFlight(context:ReactApplicationContext):ReactContextBaseJavaModule(context){
    override fun getName()="KiteFlight"
    @ReactMethod fun launch(){
        reactApplicationContext.runOnUiQueueThread {
            val a=reactApplicationContext.currentActivity ?: return@runOnUiQueueThread
            if(a !is KiteActivity) a.startActivity(Intent(a,KiteActivity::class.java))
        }
    }
}

private class MsaaConfigChooser(private val maxSamples:Int):GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl:EGL10,display:EGLDisplay):EGLConfig {
        fun attempt(samples:Int,highColor:Boolean,es2:Boolean):EGLConfig?{
            val spec=mutableListOf(
                EGL10.EGL_RED_SIZE,if(highColor)8 else 5,
                EGL10.EGL_GREEN_SIZE,if(highColor)8 else 6,
                EGL10.EGL_BLUE_SIZE,if(highColor)8 else 5,
                EGL10.EGL_ALPHA_SIZE,0,
                EGL10.EGL_DEPTH_SIZE,16
            )
            if(es2)spec.addAll(listOf(EGL10.EGL_RENDERABLE_TYPE,0x4))
            if(samples>1)spec.addAll(listOf(0x3030,1,0x3031,samples))
            spec.add(EGL10.EGL_NONE)
            val attributes=spec.toIntArray()
            val count=IntArray(1)
            if(!egl.eglChooseConfig(display,attributes,null,0,count)||count[0]==0)return null
            val configs=arrayOfNulls<EGLConfig>(count[0])
            if(!egl.eglChooseConfig(display,attributes,configs,count[0],count))return null
            return configs.firstOrNull()
        }
        val first=when(maxSamples){
            0->attempt(0,true,true)
            2->attempt(2,true,true)
            else->attempt(4,true,true)
        }
        val second=if(maxSamples>=4)attempt(2,true,true) else null
        return first ?: second ?: attempt(0,true,true)
            ?: attempt(0,true,false) ?: attempt(0,false,false)
            ?: throw IllegalStateException("No compatible OpenGL ES configuration")
    }
}

private fun renderScale(quality:Int)=when(quality){0->.72f;1->.85f;else->1f}

private fun applyRenderQuality(host:Activity,surface:GLSurfaceView,quality:Int){
    val metrics=host.resources.displayMetrics
    val width=if(surface.width>0)surface.width else metrics.widthPixels
    val height=if(surface.height>0)surface.height else metrics.heightPixels
    val scale=renderScale(quality)
    surface.holder.setFixedSize((width*scale).roundToInt(),(height*scale).roundToInt())
}

class KiteActivity:Activity(){
    private lateinit var sky:Sky
    private lateinit var surface:GLSurfaceView
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val initialQuality=getSharedPreferences("windward",Context.MODE_PRIVATE)
            .getInt("quality",2).coerceIn(0,2)
        val renderer=Rooftop(this)
        surface=GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setEGLConfigChooser(MsaaConfigChooser(when(initialQuality){0->0;1->2;else->4}))
            setRenderer(renderer)
            renderMode=GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
        applyRenderQuality(this,surface,initialQuality)
        sky=Sky(this,surface,renderer)
        if(android.os.Build.VERSION.SDK_INT>=33){
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ){sky.back()}
        }
        setContentView(FrameLayout(this).apply {
            addView(surface)
            addView(sky)
        })
        if(android.os.Build.VERSION.SDK_INT>=30){
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
    override fun onPause(){sky.pauseGame();sky.quiet();surface.onPause();super.onPause()}
    override fun onDestroy(){sky.dispose();super.onDestroy()}
    override fun onResume(){super.onResume();surface.onResume();sky.resume()}
    @Deprecated("Handle game navigation")
    override fun onBackPressed(){sky.back()}
}

private const val HOME=0
private const val FLIGHT=1
private const val PAUSE=2
private const val RESULT=3
private const val KITE=4
private const val PROFILE=5
private const val SETTINGS=6
private const val HELP=7
private const val COURSES=8
private const val LEVELS=9
private const val DAILY=10
private const val TOURNAMENT=11
private const val PLACES=12
private const val STEP=1f/120
private const val TAP=0
private const val HOLD_PULL=1
private const val HOLD_RELEASE=2
private const val INSTANT=3

/** A touch target registered while drawing. Rebuilt every frame in design units. */
private class Hit(val left:Float,val top:Float,val right:Float,val bottom:Float,
                  val label:String,val kind:Int,val action:()->Unit){
    fun contains(x:Float,y:Float)=x>=left&&x<=right&&y>=top&&y<=bottom
}

private class Sky(val host:Activity,val surface:GLSurfaceView,val rooftop:Rooftop):View(host){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val ui=Draw(paint)
    private val path=Path()
    private val bounds=RectF()
    private val hand=BitmapFactory.decodeResource(resources,R.drawable.hand)
    private val prefs=host.getSharedPreferences("windward",Context.MODE_PRIVATE)
    private val motion=Tilt(host)
    private val audio=KiteAudio()

    // Windward palette.
    private val ink=0xff192940.toInt()
    private val card=0xff22365a.toInt()
    private val white=0xfffffaf0.toInt()
    private val soft=0xb8fffaf0.toInt()
    private val faint=0x80fffaf0.toInt()
    private val coral=0xffff6446.toInt()
    private val sun=0xffffda80.toInt()
    private val mint=0xff9aebd6.toInt()
    private val lilac=0xffc2abff.toInt()
    private val pink=0xffffaac5.toInt()
    private val glass=0x8c101e32.toInt()
    private val edge=0x38ffffff
    private val featured=intArrayOf(0xff15395c.toInt(),0xff327ca8.toInt(),0xff93dce6.toInt())
    private val badge=intArrayOf(0xffff7a52.toInt(),0xffe8442e.toInt())
    private val rivalLines=intArrayOf(0xd0ffd2c6.toInt(),0xd0c8f5e6.toInt(),0xd0ffd0e2.toInt(),
        0xd0ffeab4.toInt(),0xd0c9e3ff.toInt(),0xd0ffdabb.toInt())

    // Camera and input.
    private var lens=Viewport()
    private var zoom=1f
    private var zoomTarget=1f
    private var pan=0f
    private var tilt=0f
    private var grip=0f
    private var pinch=0f
    private var pinchStart=1f
    private var scale=1f
    private var topPad=0f
    private var leftPad=0f
    private var last=0L
    private var accumulator=0f
    private var mode=HOME
    private var game=Flight(false,false)
    private var drag=-1
    private var spool=-1
    private val hits=ArrayList<Hit>(32)
    private var pressed:String?=null
    private var pressedPointer=-1

    // Saved settings.
    private var skin=prefs.getInt("skin",0).coerceIn(0,7)
    private var vibration=prefs.getBoolean("feedback",true)
    private var speed=prefs.getInt("speed",1).coerceIn(0,2)
    private var quality=prefs.getInt("quality",2).coerceIn(0,2)
    private var course=prefs.getInt("course",0).coerceIn(0,2)
    /** -1 lets each level choose. */
    private var place=prefs.getInt("place",-1).coerceIn(-1,Places.COUNT-1)
    private var daylight=prefs.getInt("daylight",-1).coerceIn(-1,3)
    private var weather=prefs.getInt("weather",-1).coerceIn(-1,3)
    private var line=prefs.getInt("line",1).coerceIn(0,2)
    private var tail=prefs.getInt("tail",1).coerceIn(0,3)
    /** The player's kite, an index into [Kites.all]. Older builds saved only the Fighter choice. */
    private var kiteType=prefs.getInt("kite",if(prefs.getBoolean("dart",false))Kites.FIGHTER else Kites.CLASSIC)
        .coerceIn(0,Kites.all.size-1)
    private val fighter get()=kiteType==Kites.FIGHTER
    /** Fight controls: 0 drags the kite, 1 steers its nose with taps and swipes. */
    private var steering=prefs.getInt("steering",0).coerceIn(0,1)
    /** Cutting in fights: 0 uses the Cut button, 1 settles cuts as soon as lines cross. */
    private var cutting=prefs.getInt("cutting",0).coerceIn(0,1)
    private var sound=prefs.getBoolean("sound",true)
    private var music=prefs.getBoolean("music",true)
    private var gyro=motion.available&&prefs.getBoolean("tilt",false)
    private var battleLevel=prefs.getInt("battleLevel",1).coerceAtLeast(1)

    private val lineNames=arrayOf("Light","Standard","Strong")
    private val lineNotes=arrayOf("Easy to steer, weaker cuts","Balanced steering and cutting",
        "Stronger cuts, harder to steer")
    private val tailNames=arrayOf("None","Short","Long","Ribbons")
    private val colorNames=arrayOf("Original","Teal","Pink","Blue","Gold","Orange","Green","Purple")
    private val swatches=intArrayOf(0xff0b2140.toInt(),0xff00736e.toInt(),0xffd10d54.toInt(),0xff1740e0.toInt(),
        0xffffad14.toInt(),0xffff780f.toInt(),0xff048c69.toInt(),0xff5c14a8.toInt())
    private val timeChoices=arrayOf("Auto","Morning","Day","Evening","Night")
    private val weatherChoices=arrayOf("Auto","Clear","Cloudy","Windy","Rain")
    private val qualityNames=arrayOf("Low","Medium","High")
    private val speedNames=arrayOf("Slow","Normal","Fast")
    private val steeringNames=arrayOf("Drag","Gestures")
    private val cuttingNames=arrayOf("Tap Cut","Automatic")
    private val courseNames=arrayOf("Easy","Zigzag","Sky high")
    private val medalNames=arrayOf("Completed","Bronze medal","Silver medal","Gold medal")
    private val gains=floatArrayOf(.65f,1f,1.4f)
    private val help=arrayOf(
        "Steer" to "Drag in the sky to fly your kite. With Gestures, tap beside the kite to turn its nose.",
        "Pull" to "Hold Pull or swipe down. A pulled kite climbs and flies where its nose points.",
        "Release" to "Hold Release or swipe up to give line. The kite drops back and starts to spin.",
        "Yank and run" to "With Gestures, press and hold for a hard yank. Three quick pulls then a release lets it run.",
        "Cut" to "Tap Cut once crossed lines lock. With Automatic cutting the stronger move wins as lines cross.",
        "Catch" to "Hook a falling kite's line and hold steady, or fly into it. Pull hard across it to slice it.",
        "Snags" to "From level 3 a pole stands by your roof. A line caught on it frays and breaks.",
        "Clear the level" to "Cut the target number of kites. You have 3 kites in each level.",
        "Sky Festival" to "Three minutes in a crowded sky. Every 5 cuts in a row sets off fireworks.",
        "Tournament" to "Beat six named rivals in a row. The first to cut 3 kites wins the match.")

    // Round state.
    private var high=false
    private var lastPulse=0L
    private var tutorial=false
    private var tutorialStep=0
    private var tutorialClock=0f
    private var played=1
    private var best=0
    private var lastMedal=0
    private var newBest=false
    private var resultXp=0
    private var stars=0
    private var match:LocalMatch?=null
    private var multiplayer=false
    /** Where, when and in what weather the current flight takes place. */
    private var scene=Scenes.forLevel(1)

    // Tournament ladder.
    private var season=prefs.getInt("tourSeason",1).coerceAtLeast(1)
    private var tourRound=prefs.getInt("tourRound",0).coerceIn(0,Tournament.ROUNDS-1)
    /** Round and season of the match just played, for the result screen. */
    private var playedRound=0
    private var playedSeason=1
    private var titleWon=false

    // Lightning in rainy weather.
    private var flash=0f
    private var boltClock=1f
    private var boltIn=4f
    private var lastScene=0L
    private val bolts=java.util.Random()
    private var otherPaused=false
    private var cuts=0
    private val reader=GestureReader()
    /** Fireworks, sky lanterns and line sparks. */
    private val party=Celebration()
    private var sparkClock=0f
    private val room=WifiRoom(host){session->
        match=session
        begin(true,1)
    }

    // Progress: unlocks, daily challenges and the level map.
    private var dailyDay=0
    private var challenges:List<Challenge> = emptyList()
    private val dailyProgress=IntArray(3)
    private val dailyDone=BooleanArray(3)
    private val finishedChallenges=ArrayList<Challenge>(3)
    private var dailyXp=0
    private var unlockedNow:List<IntArray> = emptyList()
    private var levelPage=-1
    private var notice=""
    private var noticeUntil=0L

    private val access=Access()
    init {
        isFocusable=true
        contentDescription="Windward kite battles"
        ViewCompat.setAccessibilityDelegate(this,access)
        if(!prefs.getBoolean("unlockMigrated",false)){
            // Players keep gear they already picked before unlocks existed.
            val editor=prefs.edit().putBoolean("unlockMigrated",true)
            if(fighter)editor.putBoolean("own.${Unlocks.KITE}.1",true)
            editor.putBoolean("own.${Unlocks.LINE}.$line",true)
            editor.putBoolean("own.${Unlocks.TAIL}.$tail",true)
            editor.putBoolean("own.${Unlocks.COLOR}.$skin",true)
            editor.apply()
        }
        if(!unlocked(Unlocks.KITE,kiteType))kiteType=Kites.CLASSIC
        if(!unlocked(Unlocks.LINE,line))line=1
        if(!unlocked(Unlocks.TAIL,tail))tail=1
        if(!unlocked(Unlocks.COLOR,skin))skin=0
    }

    private val xp get()=prefs.getInt("xp",0)
    private fun unlocked(category:Int,index:Int)=
        Unlocks.cost(category,index)<=xp||prefs.getBoolean("own.$category.$index",false)
    private fun itemName(category:Int,index:Int)=when(category){
        Unlocks.KITE->Kites.get(index).name+" kite"
        Unlocks.LINE->lineNames[index]+" line"
        Unlocks.TAIL->tailNames[index]+" tail"
        else->colorNames[index]+" color"
    }
    private fun notify(text:String){notice=text;noticeUntil=android.os.SystemClock.elapsedRealtime()+2400}
    private fun locked(category:Int,index:Int):Boolean{
        if(unlocked(category,index))return false
        notify(itemName(category,index)+" unlocks at "+String.format("%,d XP",Unlocks.cost(category,index)))
        return true
    }

    private fun today():Int{
        val c=java.util.Calendar.getInstance()
        return c.get(java.util.Calendar.YEAR)*10000+(c.get(java.util.Calendar.MONTH)+1)*100+c.get(java.util.Calendar.DAY_OF_MONTH)
    }
    private fun loadDaily(){
        val day=today()
        if(day==dailyDay&&challenges.size==3)return
        dailyDay=day
        var list=if(prefs.getInt("dailyDay",0)==day)Daily.decode(prefs.getString("dailySpec","")?:"") else null
        if(list==null){
            list=Daily.forDay(day,unlocked(Unlocks.KITE,1))
            val editor=prefs.edit().putInt("dailyDay",day).putString("dailySpec",Daily.encode(list))
            for(i in 0..2)editor.putInt("daily$i",0).putBoolean("dailyDone$i",false)
            editor.apply()
        }
        challenges=list
        for(i in 0..2){dailyProgress[i]=prefs.getInt("daily$i",0);dailyDone[i]=prefs.getBoolean("dailyDone$i",false)}
    }
    private fun challengeText(c:Challenge)=when(c.type){
        Daily.CUT->"Cut ${c.target} kites"
        Daily.CATCH->"Catch ${c.target} falling kites"
        Daily.CLEAR->"Clear ${c.target} Kite Battle levels"
        Daily.PERFECT->"Clear a level without losing a kite"
        Daily.GATE->if(c.target==1)"Finish a Gate Run" else "Finish ${c.target} Gate Runs"
        Daily.FAST_GATE->"Finish a Gate Run in ${Daily.FAST_SECONDS} s or less"
        Daily.AIR->"Fly for ${c.target/60} minutes"
        else->"Cut ${c.target} kites with the Fighter kite"
    }
    private fun progressText(c:Challenge,p:Int)=
        if(c.type==Daily.AIR)String.format("%d:%02d / %d:00",p/60,p%60,c.target/60) else "$p / ${c.target}"
    private fun untilTomorrow():String{
        val now=java.util.Calendar.getInstance()
        val next=(now.clone() as java.util.Calendar).apply{
            add(java.util.Calendar.DAY_OF_MONTH,1)
            set(java.util.Calendar.HOUR_OF_DAY,0);set(java.util.Calendar.MINUTE,0)
            set(java.util.Calendar.SECOND,0);set(java.util.Calendar.MILLISECOND,0)
        }
        val minutes=((next.timeInMillis-now.timeInMillis)/60000).coerceAtLeast(1)
        return if(minutes>=60)"${minutes/60} h ${minutes%60} m" else "$minutes m"
    }

    private val edgeTop get()=-topPad
    private val edgeBottom get()=800f+topPad
    private val edgeLeft get()=-leftPad
    private val edgeRight get()=400f+leftPad

    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        scale=min(w/400f,h/800f);topPad=(h/scale-800f)/2;leftPad=(w/scale-400f)/2
    }

    // ---- Lifecycle and navigation ----

    fun back(){
        when(mode){
            HOME->host.finish()
            FLIGHT->pauseGame()
            PAUSE->change(FLIGHT)
            PLACES->change(SETTINGS)
            else->goHome()
        }
    }
    fun pauseGame(){room.cancel();if(mode==FLIGHT)change(PAUSE)}
    fun resume(){applySound();invalidate()}
    fun quiet(){audio.stop()}
    fun dispose(){room.cancel();match?.close();match=null;motion.enable(false);audio.stop()}

    private fun applySound(){
        audio.effects=sound;audio.music=music
        if(sound||music)audio.start() else audio.stop()
    }
    private fun toast(text:String)=android.widget.Toast.makeText(host,text,android.widget.Toast.LENGTH_SHORT).show()
    private fun buzz(kind:Int){if(vibration)performHapticFeedback(kind)}

    private fun change(m:Int){
        mode=m;drag=-1;spool=-1;game.reel=0;pinch=0f;last=0;pressed=null;pressedPointer=-1
        if(m==HOME||m==RESULT){match?.close();match=null}
        if(m==HOME)multiplayer=false
        if(m==FLIGHT&&gyro){
            if(!motion.enable(true)){gyro=false;toast("Tilt is not available. Drag to steer.")}
        }else motion.enable(false)
        audio.flying=m==FLIGHT
        if(m!=FLIGHT){audio.reel=0;audio.rub=0f}
        if(m==HOME||m==DAILY)loadDaily()
        if(m==KITE)prefs.edit().putBoolean("unseenUnlocks",false).apply()
        if(m==LEVELS)levelPage=-1
        noticeUntil=0L
        syncPad()
        access.invalidateRoot()
        invalidate()
    }
    private fun goHome(){pan=0f;tilt=0f;zoom=1f;zoomTarget=1f;grip=0f;change(HOME)}

    private fun startBattle(level:Int)=begin(true,level)
    private fun startGate(index:Int){course=index;prefs.edit().putInt("course",index).apply();begin(false,1)}
    private fun startTournament()=begin(true,1,Tournament.flyer(tourRound,season))
    private fun startFestival()=begin(true,1,null,true)
    private fun restart(){
        val o=game.opponent
        when{
            o!=null->begin(true,1,Tournament.flyer(o.round,o.season))
            game.festival->startFestival()
            game.battle->startBattle(played)
            !game.duel->startGate(course)
        }
    }

    /** The player's place, time and weather choices applied to an automatic scene. */
    private fun chosen(auto:Scene)=Scenes.pick(place,daylight,weather,auto)
    /** The scene behind the menus: the next tournament match there, otherwise the next level. */
    private fun menuScene():Scene{
        val key=if(mode==TOURNAMENT)-1-(season*Tournament.ROUNDS+tourRound)
            else ((battleLevel*8+place+1)*5+daylight+1)*5+weather+1
        if(key!=menuKey){
            menuKey=key
            menuCache=if(mode==TOURNAMENT)Tournament.flyer(tourRound,season).scene
                else chosen(Scenes.forLevel(battleLevel))
        }
        return menuCache
    }
    private var menuKey=Int.MIN_VALUE
    private var menuCache=Scenes.forLevel(1)

    private fun begin(duel:Boolean,level:Int,opponent:Flyer?=null,festival:Boolean=false){
        high=false;motion.sensitivity=gains[speed]
        multiplayer=duel&&match!=null&&opponent==null&&!festival;otherPaused=false;cuts=0
        scene=when{
            opponent!=null->opponent.scene
            multiplayer->chosen(Scenes.forLevel(1))
            festival->{
                // Festival evenings rotate through the Indian rooftops; every third one is at night.
                val n=prefs.getInt("festivals",0)
                chosen(Scene(intArrayOf(Places.JAIPUR,Places.DELHI,Places.VARANASI,Places.JODHPUR)[n%4],
                    if(n%3==2)Daylight.NIGHT else Daylight.EVENING,Weather.CLEAR))
            }
            duel->chosen(Scenes.forLevel(level))
            else->{
                // Gate Run rotates places, but automatic weather stays clear so best times compare fairly.
                val rotate=Scenes.forLevel(1+prefs.getInt("games",0)%8)
                chosen(Scene(rotate.place,rotate.time,Weather.CLEAR))
            }
        }
        val type=Kites.get(kiteType)
        game=Flight(duel,type.agile,level,multiplayer,if(multiplayer)Weather.CLEAR else scene.weather,opponent,festival)
        game.course=course;game.line=line;game.tail=tail
        if(!multiplayer)game.kite=type
        // Gestures and automatic cutting apply to kite fights. Gate Runs and Wi-Fi duels keep dragging.
        game.gestures=game.battle&&steering==1
        game.autoCut=game.battle&&cutting==1
        game.hazardPlace=if(game.battle&&(festival||opponent!=null||level>=3))scene.place else -1
        played=level
        best=if(duel)0 else prefs.getInt(gateKey(course),0)
        tutorial=!multiplayer&&!festival&&!prefs.getBoolean(tutorialKey(),false)
        tutorialStep=0;tutorialClock=0f
        game.calm=tutorial&&game.battle
        reader.cancel();party.clear();sparkClock=0f
        lastMedal=0;newBest=false;resultXp=0;stars=0
        pan=0f;tilt=0f;zoom=1f;zoomTarget=1f;grip=0f
        change(FLIGHT)
        audio.play(KiteSynth.START)
        if(opponent!=null){
            game.message="${Tournament.roundName(opponent.round)}  ·  ${opponent.name}  ·  First to ${Tournament.FIRST_TO}"
            game.flash=2.8f
        }else if(festival){game.message="Sky Festival  ·  3 minutes  ·  Cut kites in a row";game.flash=2.8f}
        else if(game.battle){game.message="Level $level  ·  Cut ${game.goal} kites";game.flash=2.6f}
        else if(!duel){game.message=courseNames[course]+" course  ·  8 rings";game.flash=2.2f}
    }

    private fun gateKey(index:Int)=if(index==0)"gates" else "gates$index"
    /** The first fight with Gestures gets its own lesson, even after the drag lesson. */
    private fun tutorialKey()=when{
        !game.duel->"tutorialDone"
        game.gestures->"gestureTutorialDone"
        else->"battleTutorialDone"
    }
    private fun medalFor(seconds:Int)=when(course){
        1->when{seconds<=32->3;seconds<=44->2;seconds<=58->1;else->0}
        2->when{seconds<=36->3;seconds<=48->2;seconds<=62->1;else->0}
        else->when{seconds<=28->3;seconds<=38->2;seconds<=50->1;else->0}
    }

    private fun awardResult(g:Flight):Int{
        val editor=prefs.edit()
        fun add(key:String,amount:Int){editor.putInt(key,prefs.getInt(key,0)+amount)}
        add("games",1);add("flightSeconds",g.time.toInt())
        val xp:Int
        val o=g.opponent
        add("slices",g.slices)
        if(g.festival){
            add("cuts",g.points);add("catches",g.caught);add("lost",g.rival);add("festivals",1)
            if(g.bestStreak>prefs.getInt("festivalBest",0))editor.putInt("festivalBest",g.bestStreak)
            xp=g.points*100+g.caught*50+g.slices*30+g.bestStreak*40+(if(g.won)200 else 0)
        }else if(o!=null){
            add("cuts",g.points);add("catches",g.caught);add("lost",g.rival);add("matches",1)
            val title=g.won&&o.round>=Tournament.ROUNDS-1
            if(g.won)add("matchWins",1)
            if(title)add("titles",1)
            xp=g.points*100+g.caught*50+g.slices*30+(if(g.won)Tournament.winXp(o.round,o.season) else 0)+
                (if(title)Tournament.TITLE_XP else 0)
        }else if(g.battle){
            add("cuts",g.points);add("catches",g.caught);add("lost",g.rival);add("battles",1)
            if(g.won)add("cleared",1)
            xp=g.points*100+g.caught*50+g.slices*30+(if(g.won)200+100*(g.lives-g.rival) else 0)
        }else if(g.duel){
            add(if(g.won)"duelWins" else "duelLosses",1)
            xp=g.points*100+(if(g.won)250 else 0)
        }else{
            add("gatesPassed",g.points)
            xp=g.points*10+50
        }
        add("xp",xp)
        editor.apply()
        return xp
    }

    private fun finishRound(g:Flight){
        val before=xp
        val festivalBefore=prefs.getInt("festivalBest",0)
        resultXp=awardResult(g)
        // Daily challenges count every finished round and pay their XP straight away.
        loadDaily()
        val round=RoundResult(g.battle,g.duel&&!g.battle,!g.duel,g.won,g.points,g.caught,g.rival,
            ceil(g.time).toInt(),fighter,g.tournament,g.festival)
        finishedChallenges.clear();dailyXp=0
        val editor=prefs.edit()
        for(i in challenges.indices){
            if(dailyDone[i])continue
            dailyProgress[i]=Daily.advance(challenges[i],dailyProgress[i],round)
            editor.putInt("daily$i",dailyProgress[i])
            if(dailyProgress[i]>=challenges[i].target){
                dailyDone[i]=true;editor.putBoolean("dailyDone$i",true)
                dailyXp+=challenges[i].reward;finishedChallenges.add(challenges[i])
            }
        }
        if(dailyXp>0)editor.putInt("xp",xp+dailyXp)
        editor.apply()
        unlockedNow=Unlocks.crossed(before,xp).filter{!prefs.getBoolean("own.${it[0]}.${it[1]}",false)}
        if(unlockedNow.isNotEmpty())prefs.edit().putBoolean("unseenUnlocks",true).apply()
        newBest=false
        val o=g.opponent
        if(g.festival){
            newBest=g.bestStreak>festivalBefore
            stars=if(g.won)1 else 0
            audio.play(if(g.won)KiteSynth.WIN else KiteSynth.FAIL)
        }else if(o!=null){
            playedRound=o.round;playedSeason=o.season
            titleWon=g.won&&o.round>=Tournament.ROUNDS-1
            // Only the match at the top of the ladder moves it on.
            if(o.season==season&&o.round==tourRound){
                val next=Tournament.after(season,tourRound,g.won)
                season=next[0];tourRound=next[1]
                prefs.edit().putInt("tourSeason",season).putInt("tourRound",tourRound).apply()
            }
            audio.play(if(g.won)KiteSynth.WIN else KiteSynth.FAIL)
        }else if(g.battle){
            stars=if(g.won)(g.lives-g.rival).coerceIn(1,3) else 0
            if(g.won){
                if(played>=battleLevel){battleLevel=played+1;prefs.edit().putInt("battleLevel",battleLevel).apply()}
                if(stars>prefs.getInt("stars$played",0))prefs.edit().putInt("stars$played",stars).apply()
            }
            audio.play(if(g.won)KiteSynth.WIN else KiteSynth.FAIL)
        }else if(!g.duel){
            val seconds=ceil(g.time).toInt()
            if(best==0||seconds<best){newBest=true;best=seconds;prefs.edit().putInt(gateKey(course),seconds).apply()}
            lastMedal=medalFor(seconds)
            if(lastMedal>prefs.getInt("medal$course",0))prefs.edit().putInt("medal$course",lastMedal).apply()
            audio.play(KiteSynth.WIN)
        }else audio.play(if(g.won)KiteSynth.WIN else KiteSynth.FAIL)
        change(RESULT)
    }

    // ---- Settings ----

    private fun setKite(i:Int){
        if(locked(Unlocks.KITE,i))return
        kiteType=i
        prefs.edit().putInt("kite",i).putBoolean("dart",i==Kites.FIGHTER).apply()
    }
    private fun setSteering(i:Int){steering=i;prefs.edit().putInt("steering",i).apply()}
    private fun setCutting(i:Int){cutting=i;prefs.edit().putInt("cutting",i).apply()}
    private fun setLine(i:Int){if(locked(Unlocks.LINE,i))return;line=i;prefs.edit().putInt("line",i).apply()}
    private fun setTail(i:Int){if(locked(Unlocks.TAIL,i))return;tail=i;prefs.edit().putInt("tail",i).apply()}
    private fun setSkin(i:Int){if(locked(Unlocks.COLOR,i))return;skin=i;prefs.edit().putInt("skin",i).apply()}
    private fun setSound(on:Boolean){sound=on;prefs.edit().putBoolean("sound",on).apply();applySound()}
    private fun setMusic(on:Boolean){music=on;prefs.edit().putBoolean("music",on).apply();applySound()}
    private fun setTilt(on:Boolean){gyro=on&&motion.available;prefs.edit().putBoolean("tilt",gyro).apply()}
    private fun setVibration(on:Boolean){vibration=on;prefs.edit().putBoolean("feedback",on).apply()}
    private fun setSpeed(i:Int){speed=i;prefs.edit().putInt("speed",i).apply()}
    private fun setPlace(i:Int){place=i;prefs.edit().putInt("place",i).apply()}
    private fun setDaylight(i:Int){daylight=i;prefs.edit().putInt("daylight",i).apply()}
    private fun setWeather(i:Int){weather=i;prefs.edit().putInt("weather",i).apply()}
    private fun setQuality(i:Int){quality=i;prefs.edit().putInt("quality",i).apply();applyRenderQuality(host,surface,i)}

    // ---- Wi-Fi duel ----

    private fun disconnected(session:LocalMatch,reason:String){
        if(match!==session||game.over)return
        goHome()
        toast(reason)
    }
    private fun syncPad(){
        // Wi-Fi duels share one flight model, so other kites fly like the Classic or the Fighter
        // and ribbon tails travel as long tails.
        match?.pad=Pad(game.targetX,game.targetY,game.reel,cuts,Kites.get(kiteType).agile,mode==PAUSE).apply{
            line=game.line
            tail=min(game.tail,2)
        }
    }
    private fun networkFrame(g:Flight,session:LocalMatch){
        syncPad()
        val snapshot=session.latest ?: return
        otherPaused=snapshot.paused
        val me=if(session.hosting)snapshot.a else snapshot.b
        val them=if(session.hosting)snapshot.b else snapshot.a
        if(me.score!=g.points||them.score!=g.rival){
            val mine=me.score>g.points
            g.message=if(mine)"You cut their line!" else "Your friend cut your line"
            g.flash=1.3f
            g.targetX=124f;g.targetY=300f
            g.events=g.events or if(mine)Flight.EVENT_CUT else Flight.EVENT_LOST
        }
        g.x=me.x;g.y=me.y;g.vx=me.vx;g.distance=me.distance
        g.tension=me.tension;g.cooldown=me.cooldown
        g.rx=400f-them.x;g.ry=them.y
        g.time=snapshot.time;g.wind=snapshot.wind
        g.points=me.score;g.rival=them.score
        g.anchorX=150f;g.anchorY=636f;g.rivalAnchorY=636f
        g.syncAtmosphere()
    }

    // ---- Simulation step ----

    private fun simulate(g:Flight){
        val now=System.nanoTime()
        if(last!=0L)accumulator+=min(.05f,(now-last)*1e-9f)
        last=now
        // A still press in the sky becomes a yank once it has been held long enough.
        if(g.gestures&&drag>=0&&pinch==0f&&reader.poll(touchSeconds(android.os.SystemClock.uptimeMillis()))==GestureReader.HOLD)
            gesture(GestureReader.HOLD,0f)
        while(accumulator>=STEP){
            if(gyro&&!g.gestures&&drag<0&&pinch==0f&&!otherPaused)motion.steer(g,STEP)
            if(!multiplayer)g.tick(STEP)
            party.tick(STEP,g.wind)
            if(g.snagged){
                sparkClock-=STEP
                if(sparkClock<=0f){party.scrape(g.sparkX,g.sparkY);sparkClock=.12f}
            }
            else if(!otherPaused){
                g.targetY=(g.targetY-g.reel*195f*STEP).coerceIn(132f,556f)
                g.flash=max(0f,g.flash-STEP)
            }
            if(tutorial){
                tutorialClock+=STEP
                if(tutorialStep==3&&g.points>0){
                    tutorialStep=4;tutorialClock=0f;g.calm=false
                    prefs.edit().putBoolean(tutorialKey(),true).apply()
                }else if(tutorialStep==4&&(tutorialClock>4.5f||g.caught>0))tutorial=false
            }
            zoom+=(zoomTarget-zoom)*.08f
            val tracking=if(multiplayer)0f else if(g.duel).36f+(zoom-1)*.58f else .21f
            pan+=((g.x-200)*tracking-pan)*.042f
            if(!multiplayer)tilt+=((g.y-340)*.22f-tilt)*.04f
            grip+=((g.reel*19f+g.vy*.025f+sin(g.time*3)*2)-grip)*.12f
            if(!multiplayer){
                g.anchorX=200f+pan+(3f+(g.x-200)*.095f)/zoom
                g.anchorY=400f+tilt+(636f+grip-400f)/zoom
                g.rivalAnchorY=400f+tilt+155f/zoom
            }
            accumulator-=STEP
        }
        match?.let{networkFrame(g,it)}
        val e=g.events;g.events=0
        if(e and Flight.EVENT_CUT!=0){audio.play(KiteSynth.CUT);buzz(HapticFeedbackConstants.LONG_PRESS)}
        if(e and Flight.EVENT_LOST!=0){audio.play(KiteSynth.LOST);buzz(HapticFeedbackConstants.LONG_PRESS)}
        if(e and Flight.EVENT_CATCH!=0){audio.play(KiteSynth.CATCH);buzz(HapticFeedbackConstants.CLOCK_TICK)}
        if(e and Flight.EVENT_MISS!=0)audio.play(KiteSynth.MISS)
        if(e and Flight.EVENT_GATE!=0){audio.play(KiteSynth.GATE);buzz(HapticFeedbackConstants.CLOCK_TICK)}
        if(e and Flight.EVENT_LAUNCH!=0)audio.play(KiteSynth.LAUNCH)
        if(e and Flight.EVENT_SLICE!=0){audio.play(KiteSynth.SLICE);buzz(HapticFeedbackConstants.CLOCK_TICK)}
        if(e and Flight.EVENT_HOOK!=0)audio.play(KiteSynth.HOOK)
        if(e and Flight.EVENT_SNAG!=0){audio.play(KiteSynth.SNAG);buzz(HapticFeedbackConstants.LONG_PRESS)}
        if(e and Flight.EVENT_FAR_CUT!=0)audio.play(KiteSynth.FAR_CUT)
        if(e and Flight.EVENT_YANK!=0){audio.play(KiteSynth.YANK);buzz(HapticFeedbackConstants.CLOCK_TICK)}
        if(e and Flight.EVENT_STREAK!=0){
            // Every five cuts in a row: rockets, then lanterns from the tenth, and a bigger show after that.
            audio.play(KiteSynth.STREAK)
            val tier=g.streak/Festival.MILESTONE
            party.fireworks(4+2*min(tier,3))
            if(tier>=2)party.lanterns(6+4*min(tier-2,2))
        }
        repeat(min(2,party.takeBursts())){audio.play(KiteSynth.FIREWORK)}
        val rising=!high&&g.tension>.83f
        if(g.tension<.60f)high=false else if(rising)high=true
        val clock=android.os.SystemClock.elapsedRealtime()
        if(rising&&!otherPaused&&clock-lastPulse>900){buzz(HapticFeedbackConstants.CLOCK_TICK);lastPulse=clock}
        audio.flying=!otherPaused
        audio.wind=((abs(g.wind)/46f)*.8f+g.gust*.2f).coerceIn(0f,1f)
        audio.gust=g.gust;audio.turbulence=g.turbulence;audio.tension=g.tension
        audio.reel=when{
            g.snapped>0f->0
            g.gestures&&g.surge>.3f->1
            g.gestures&&g.slack>.3f->-1
            else->g.reel
        }
        audio.near=(1f-(g.distance-345f)/275f).coerceIn(0f,1f)
        audio.rub=if(g.battle){
            val i=g.engagedRival()
            if(i<0)0f else .35f+.65f*min(1f,max(g.rivals[i].contact/g.contactLimit,g.lockProgress()*.5f))
        }else if(g.duel&&g.crossing).5f else 0f
        if(g.over)finishRound(g)
    }

    // ---- Drawing ----

    override fun onDraw(c:Canvas){
        val g=game
        if(mode==FLIGHT)simulate(g)
        hits.clear()
        c.save()
        c.scale(scale,scale);c.translate(leftPad,topPad)
        renderScene(c,game)
        when(mode){
            HOME->drawHome(c)
            KITE->drawKite(c)
            PROFILE->drawProfile(c)
            SETTINGS->drawSettings(c)
            HELP->drawHelp(c)
            COURSES->drawCourses(c)
            LEVELS->drawLevels(c)
            DAILY->drawDaily(c)
            TOURNAMENT->drawTournament(c)
            PLACES->drawPlaces(c)
            else->{
                drawHud(c,game,mode==FLIGHT)
                if(mode==PAUSE)drawPause(c,game)
                if(mode==RESULT)drawResult(c,game)
            }
        }
        c.restore()
        if(mode!=PAUSE&&mode!=RESULT)postInvalidateOnAnimation()
    }

    private fun hit(c:Canvas,x:Float,y:Float,w:Float,h:Float,r:Float,label:String,kind:Int=TAP,action:()->Unit){
        hits.add(Hit(x,y,x+w,y+h,label,kind,action))
        if(label==pressed)ui.round(c,x,y,w,h,r,0x24ffffff)
    }
    private fun hitAt(x:Float,y:Float):Hit?{
        for(i in hits.indices.reversed())if(hits[i].contains(x,y))return hits[i]
        return null
    }

    private fun tether(c:Canvas,ax:Float,ay:Float,x:Float,y:Float,color:Int,bend:Float,sag:Float=0f,width:Float=1.08f){
        path.reset()
        path.moveTo(ax,ay)
        val length=hypot(x-ax,y-ay)
        val drop=sag.coerceIn(0f,max(2f,length*.18f))
        path.cubicTo(
            ax+(x-ax)*.33f+bend*.35f,ay+(y-ay)*.33f+drop,
            ax+(x-ax)*.67f+bend,ay+(y-ay)*.67f+drop*.72f,
            x,y)
        paint.shader=null
        paint.style=Paint.Style.STROKE
        paint.strokeCap=Paint.Cap.ROUND
        paint.strokeWidth=width*2.2f
        paint.color=0x93061629.toInt()
        c.drawPath(path,paint)
        paint.color=color
        paint.strokeWidth=width
        c.drawPath(path,paint)
        paint.strokeCap=Paint.Cap.BUTT
        paint.style=Paint.Style.FILL
    }
    private fun dangle(c:Canvas,x:Float,y:Float,phase:Float){
        path.reset();path.moveTo(x,y)
        path.quadTo(x+12f*sin(phase),y+40f,x-8f*sin(phase*1.3f),y+78f)
        paint.shader=null;paint.style=Paint.Style.STROKE;paint.strokeWidth=.9f;paint.color=0x99ffffff.toInt()
        c.drawPath(path,paint);paint.style=Paint.Style.FILL
    }

    private fun packRivals(g:Flight):FloatArray{
        if(g.battle){
            var n=0
            for(r in g.rivals)if(r.state!=Rival.WAITING)n++
            if(n==0)return NO_RIVALS
            val a=FloatArray(n*RIVAL_STRIDE)
            var o=0
            for(r in g.rivals){
                if(r.state==Rival.WAITING)continue
                a[o]=r.x;a[o+1]=r.y;a[o+2]=r.depth;a[o+3]=r.angle
                a[o+4]=r.design.toFloat();a[o+5]=(1+r.id%2).toFloat();a[o+6]=r.shape.toFloat()
                o+=RIVAL_STRIDE
            }
            return a
        }
        if(g.duel)return floatArrayOf(g.rx,g.ry,635f+sin(g.time)*60f,-.45f*cos(g.time),2f,1f,0f)
        return NO_RIVALS
    }

    // ---- Rooftop flyers, lanterns and lightning ----

    private val shirts=intArrayOf(0xffe8903a.toInt(),0xffeeeae0.toInt(),0xff3f8f5a.toInt(),0xff9a2f44.toInt(),
        0xff3d64b0.toInt(),0xffe6c040.toInt(),0xffd8577a.toInt())
    private val skinTones=intArrayOf(0xff9c6844.toInt(),0xff7e5236.toInt(),0xffb27b52.toInt())
    private val crowd=FloatArray(Crowd.STRIDE)
    private val uiLook=Look()
    private var glow:RadialGradient?=null

    private fun lookFor(sc:Scene):Look{
        if(uiLook.place!=sc.place||uiLook.time!=sc.time||uiLook.weather!=sc.weather)uiLook.set(sc.place,sc.time,sc.weather)
        return uiLook
    }
    private fun shade(color:Int,light:Float):Int{
        val r=(((color shr 16) and 255)*light).toInt().coerceIn(0,255)
        val g=(((color shr 8) and 255)*light).toInt().coerceIn(0,255)
        val b=((color and 255)*light).toInt().coerceIn(0,255)
        return (color and 0xff000000.toInt()) or (r shl 16) or (g shl 8) or b
    }

    /**
     * A kite flyer on a far rooftop, seen from the waist up, whose raised hand holds the line
     * at (hx, hy). [toward] is the side the kite is on. Mood 0 is flying with a spool in the other
     * hand, 1 has lost the kite and 2 cheers.
     */
    private fun flyer(c:Canvas,hx:Float,hy:Float,s:Float,toward:Float,id:Int,mood:Int,light:Float,t:Float){
        val f=if(toward>=0f)1f else -1f
        val fx=hx-f*7f*s
        val bob=sin(t*1.7f+id*1.3f)*.6f*s
        val waist=hy+27f*s
        val shoulder=hy+11f*s+bob
        val head=hy+5.4f*s+bob
        paint.shader=null
        paint.strokeCap=Paint.Cap.ROUND
        paint.strokeJoin=Paint.Join.ROUND
        paint.style=Paint.Style.FILL
        paint.color=shade(shirts[id%shirts.size],light)
        path.reset()
        path.moveTo(fx-4.6f*s,shoulder);path.lineTo(fx+4.6f*s,shoulder)
        path.lineTo(fx+5.6f*s,waist);path.lineTo(fx-5.6f*s,waist);path.close()
        c.drawPath(path,paint)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=2.4f*s
        val near=fx+f*3.8f*s;val far=fx-f*3.8f*s;val arm=shoulder+1.2f*s
        val spoolX=fx-f*1.5f*s;val spoolY=waist-5f*s
        when(mood){
            1->{
                c.drawLine(near,arm,fx+f*5.6f*s,waist-1f*s,paint)
                c.drawLine(far,arm,fx-f*5.6f*s,waist-1f*s,paint)
            }
            else->{
                path.reset();path.moveTo(near,arm);path.quadTo(near+f*4f*s,(arm+hy)/2+2f*s,hx,hy)
                c.drawPath(path,paint)
                if(mood==2)c.drawLine(far,arm,fx-f*7.5f*s,shoulder-12f*s,paint)
                else c.drawLine(far,arm,spoolX,spoolY,paint)
            }
        }
        paint.style=Paint.Style.FILL
        paint.color=shade(skinTones[id%skinTones.size],light)
        c.drawCircle(fx,head,4f*s,paint)
        paint.color=shade(0xff1d1510.toInt(),light)
        bounds.set(fx-4.3f*s,head-4.5f*s,fx+4.3f*s,head+1.2f*s)
        c.drawArc(bounds,180f,180f,true,paint)
        if(mood==0){
            paint.color=shade(0xffc28a3e.toInt(),light)
            c.drawCircle(spoolX,spoolY,2.7f*s,paint)
            paint.color=shade(0xff6b4420.toInt(),light)
            c.drawCircle(spoolX,spoolY,1.1f*s,paint)
        }
        paint.strokeCap=Paint.Cap.BUTT;paint.strokeJoin=Paint.Join.MITER
    }

    /** A paper lantern glowing under a kite on night flights. */
    private fun lantern(c:Canvas,x:Float,y:Float,r:Float){
        val shader=glow?:RadialGradient(0f,0f,1f,intArrayOf(0xfffff1c4.toInt(),0xb3ffb347.toInt(),0x00ff9a30),
            floatArrayOf(0f,.22f,1f),Shader.TileMode.CLAMP).also{glow=it}
        c.save();c.translate(x,y);c.scale(r,r)
        paint.style=Paint.Style.FILL;paint.color=Color.WHITE;paint.shader=shader
        c.drawCircle(0f,0f,1f,paint)
        c.restore();paint.shader=null
    }
    private fun kiteLantern(c:Canvas,l:Viewport,x:Float,y:Float,depth:Float){
        val k=520f/max(depth,200f)*l.zoom
        lantern(c,l.x(x),l.y(y)+50f*k,max(4f,13f*k))
    }

    /** Background kites with their lines running down to people on far rooftops. */
    private fun drawCrowd(c:Canvas,l:Viewport,t:Float,look:Look){
        val light=look.people*.9f
        for(i in 0 until Crowd.count(quality)){
            Crowd.kite(i,t,crowd)
            val ax=l.x(crowd[5]);val ay=l.y(crowd[6])
            if(ax< edgeLeft-30f||ax>edgeRight+30f)continue
            val kx=l.x(crowd[0]);val ky=l.y(crowd[1])
            tether(c,ax,ay,kx,ky,shade(0xb0fffaf0.toInt(),max(.55f,light)),0f,4f,.55f)
            flyer(c,ax,ay,.26f*l.zoom,kx-ax,i+3,0,light,t)
            if(look.lanterns)kiteLantern(c,l,crowd[0],crowd[1],crowd[2])
        }
    }

    /** Advances lightning in rainy scenes and returns the flash level, 0..1. */
    private fun weatherTick(sc:Scene,inFlight:Boolean):Float{
        val now=android.os.SystemClock.elapsedRealtime()
        val dt=if(lastScene==0L)0f else ((now-lastScene)/1000f).coerceIn(0f,.1f)
        lastScene=now
        audio.rain=if(sc.weather==Weather.RAIN)(if(inFlight)1f else .5f) else 0f
        if(sc.weather!=Weather.RAIN||mode!=FLIGHT){boltClock=1f;return 0f}
        boltIn-=dt;boltClock+=dt
        if(boltIn<=0f){boltIn=7f+bolts.nextFloat()*12f;boltClock=0f;audio.play(KiteSynth.THUNDER)}
        return if(boltClock<.6f)exp(-boltClock*6f)*(.62f+.38f*cos(boltClock*46f)) else 0f
    }

    private fun renderScene(c:Canvas,g:Flight){
        val inFlight=mode==FLIGHT||mode==PAUSE||mode==RESULT
        val clock=android.os.SystemClock.elapsedRealtime()*1e-3f
        lens=if(inFlight)Viewport(width/scale,height/scale,pan,tilt,zoom) else Viewport(width/scale,height/scale)
        val l=lens
        val sc=if(inFlight)scene else menuScene()
        val look=lookFor(sc)
        flash=weatherTick(sc,inFlight)
        if(!inFlight){
            var px=290f;var py=edgeTop+232f;var range=430f;var show=true
            when(mode){
                KITE->{px=200f;py=edgeTop+215f;range=330f}
                PROFILE,COURSES,DAILY,TOURNAMENT->{px=322f;py=edgeTop+175f;range=640f}
                SETTINGS,HELP,LEVELS,PLACES->show=false
            }
            rooftop.frame=AirFrame(lens=l,time=clock,dart=Kites.get(kiteType).paint==1,x=px,y=py,
                bank=-.18f+.08f*sin(clock*.6f),range=range,skin=skin,
                power=.62f+.12f*sin(clock*.31f),gust=.12f+.08f*sin(clock*.19f),turbulence=.12f,wind=5f,
                quality=quality,place=sc.place,daylight=sc.time,weather=sc.weather,flash=flash,
                tail=tail,player=show,form=kiteType)
            surface.requestRender()
            drawCrowd(c,l,clock,look)
            if(show){
                tether(c,px-70f,edgeBottom+10f,px,py,white,4f,10f)
                if(look.lanterns)kiteLantern(c,l,px,py,range)
            }
            return
        }
        // With nose steering the sail shows where the nose points; otherwise it leans with the wind.
        val bank=when{
            g.snapped>0f->g.time*4f
            g.nose->g.heading
            else->(-g.vx*.0018f+g.wind*.006f).coerceIn(-.78f,.78f)
        }
        rooftop.frame=AirFrame(lens=l,time=g.time,dart=Kites.get(kiteType).paint==1,x=g.x,y=g.y,
            bank=bank,
            range=g.distance,gate=!g.duel,gx=g.ringX,gy=g.ringY,skin=skin,power=g.power,gust=g.gust,
            turbulence=g.turbulence,wind=g.wind,quality=quality,place=sc.place,daylight=sc.time,
            weather=sc.weather,flash=flash,tail=tail,rivals=packRivals(g),form=kiteType)
        surface.requestRender()
        drawCrowd(c,l,g.time,look)
        drawParty(c,l)
        if(g.battle){
            val light=look.people
            for(r in g.rivals){
                val mood=when{
                    r.state==Rival.LOOSE||r.state==Rival.WAITING||r.state==Rival.HOOKED->1
                    r.cheer>0f->2
                    else->0
                }
                val ax=l.x(r.anchorX);val ay=l.y(r.anchorY)
                flyer(c,ax,ay,.4f*l.zoom,l.x(r.x)-ax,r.id,mood,light,g.time)
            }
            for(r in g.rivals){
                when(r.state){
                    Rival.FLYING,Rival.LAUNCHING->tether(c,l.x(r.anchorX),l.y(r.anchorY),l.x(r.x),l.y(r.y),
                        if(r.attack>0f&&r.contact>0f)coral else rivalLines[(r.design-2).coerceIn(0,5)],0f,5f,.9f)
                    Rival.LOOSE->dangle(c,l.x(r.x),l.y(r.y),g.time*3f+r.phase)
                    Rival.HOOKED->{
                        // The loose kite hangs from the player's line; the ring fills as it is reeled in.
                        val hx=l.x(g.anchorX+(g.x-g.anchorX)*r.hookAt)
                        val hy=l.y(g.anchorY+(g.y-g.anchorY)*r.hookAt)
                        tether(c,hx,hy,l.x(r.x),l.y(r.y),0xd0fffaf0.toInt(),5f,6f,.8f)
                        dangle(c,l.x(r.x),l.y(r.y),g.time*3f+r.phase)
                        ui.ring(c,hx,hy,10f,1.5f,0x66ffffff)
                        ui.arc(c,hx,hy,10f,3f,sun,g.hookProgress(r))
                    }
                    else->{}
                }
                if(look.lanterns&&(r.state==Rival.FLYING||r.state==Rival.LAUNCHING))kiteLantern(c,l,r.x,r.y,r.depth)
            }
            val o=g.opponent
            if(o!=null&&g.rivals.isNotEmpty()){
                // Name tag over the rival's rooftop.
                val r=g.rivals[0]
                val s=.4f*l.zoom
                val nx=l.x(r.anchorX)-7f*s*(if(r.x>=r.anchorX)1f else -1f)
                // Just below the flyer's waist, clear of the line.
                val ny=l.y(r.anchorY)+27f*s+14f
                val w=ui.measure(o.name,11f,ui.bold)+20f
                ui.round(c,nx-w/2,ny-11f,w,22f,11f,0xd9101e32.toInt())
                ui.text(c,o.name,nx,ny+4f,11f,white,ui.bold,Paint.Align.CENTER)
            }
        }else if(g.duel){
            tether(c,l.x(g.anchorX+100),l.y(g.rivalAnchorY),l.x(g.rx),l.y(g.ry),0xffffaa94.toInt(),0f,9f)
        }
        if(g.battle&&g.hazardPlace>=0)drawPole(c,l,g.hazardPlace,look,g.time)
        val hx=l.x(g.anchorX)
        val hy=l.y(g.anchorY)
        if(g.snapped>0f){
            tether(c,hx,hy,hx+26f,hy-110f,faint,-24f,30f)
        }else{
            // The line meets a short bridle in front of the sail.
            val kx=l.x(g.x);val ky=l.y(g.y)
            val k=520f/max(g.distance,200f)*l.zoom*Kites.get(kiteType).form[3]
            val ddx=hx-kx;val ddy=hy-ky;val dd=max(1f,hypot(ddx,ddy))
            val bx=kx+ddx/dd*10f*k;val by=ky+ddy/dd*10f*k
            tether(c,hx,hy,bx,by,if(g.cutReady())sun else white,
                if(g.duel)0f else (1-g.tension)*g.wind*.36f,
                if(g.duel)min(g.lineSag,8f) else g.lineSag)
            bridle(c,kx,ky,bx,by,bank,k)
            if(g.snagged){
                val sx=l.x(g.sparkX);val sy=l.y(g.sparkY)
                ui.ring(c,sx,sy,12f,1.5f,0x66ffffff)
                ui.arc(c,sx,sy,12f,3f,coral,g.snagWear/Hazards.BREAK)
            }
            if(look.lanterns)kiteLantern(c,l,g.x,g.y,g.distance)
        }
        tether(c,hx,hy,hx-28,edgeBottom+20f,white,6f,10f)
        if(g.battle&&mode==FLIGHT){
            val i=g.engagedRival()
            if(i>=0){
                val r=g.rivals[i]
                val t=g.crossingAt(r.anchorX,r.anchorY,r.x,r.y)
                if(t>=0f){
                    val px=l.x(g.anchorX+(g.x-g.anchorX)*t)
                    val py=l.y(g.anchorY+(g.y-g.anchorY)*t)
                    if(r.attack>0f&&r.contact>0f){
                        ui.circle(c,px,py,13f,0x55ff6446)
                        ui.arc(c,px,py,15f,3f,coral,r.contact/g.contactLimit)
                    }else{
                        ui.ring(c,px,py,8f+2.5f*sin(clock*9f),2f,sun)
                        ui.arc(c,px,py,15f,3f,sun,g.lockProgress())
                    }
                }
            }
        }
        paint.color=Color.WHITE
        paint.isFilterBitmap=true
        // The hand is close to the camera, so it is lit a little more than far rooftops.
        val light=.35f+.65f*look.people
        if(light!=handLight){
            handLight=light
            handFilter=if(light>=.99f)null else LightingColorFilter(shade(0xffffffff.toInt(),light) and 0xffffff,0)
        }
        paint.colorFilter=handFilter
        val armWidth=max(230f,425+leftPad-hx)
        bounds.set(hx-6,hy-armWidth*.103f,hx-6+armWidth,hy+armWidth*.564f)
        c.drawBitmap(hand,null,bounds,paint)
        paint.colorFilter=null
    }
    private var handLight=1f
    private var handFilter:LightingColorFilter?=null

    /** Two bridle strings from the line to the nose and the lower spine of the player's sail. */
    private fun bridle(c:Canvas,kx:Float,ky:Float,bx:Float,by:Float,bank:Float,k:Float){
        val f=Kites.get(kiteType).form
        val sb=sin(bank);val cb=cos(bank)
        val up=f[1]*.7f*k;val down=f[2]*.5f*k
        paint.shader=null;paint.style=Paint.Style.STROKE;paint.strokeWidth=.7f;paint.color=0xccfffaf0.toInt()
        c.drawLine(bx,by,kx+up*sb,ky-up*cb,paint)
        c.drawLine(bx,by,kx-down*sb,ky+down*cb,paint)
        paint.style=Paint.Style.FILL
    }

    /** The antenna or pole on the next roof, drawn in front of the city and behind the hand. */
    private fun drawPole(c:Canvas,l:Viewport,place:Int,look:Look,t:Float){
        // The pole stands beyond the player's parapet, so it disappears behind the wall top.
        val px=l.x(Hazards.x(place));val top=l.y(Hazards.top(place));val bottom=l.y(Places.WALL_TOP)
        val light=.45f+.55f*look.people
        val toward=if(Hazards.x(place)>200f)-1f else 1f
        paint.shader=null;paint.style=Paint.Style.STROKE;paint.strokeCap=Paint.Cap.ROUND
        when(Hazards.kind(place)){
            Hazards.ANTENNA->{
                paint.color=shade(0xff8e959e.toInt(),light);paint.strokeWidth=2.6f*l.zoom
                c.drawLine(px,top,px,bottom,paint)
                paint.strokeWidth=1.5f*l.zoom
                for(i in 0..3){
                    val w=(26f-i*5f)*l.zoom;val y=top+(6f+i*11f)*l.zoom
                    c.drawLine(px-w/2,y,px+w/2,y,paint)
                }
                c.drawLine(px,top+6f*l.zoom,px+toward*16f*l.zoom,top-4f*l.zoom,paint)
            }
            Hazards.FLAG->{
                paint.color=shade(0xffa37a45.toInt(),light);paint.strokeWidth=3f*l.zoom
                c.drawLine(px,top,px,bottom,paint)
                paint.style=Paint.Style.FILL;paint.color=shade(0xffff8a1e.toInt(),light)
                val wave=sin(t*4.2f)*4f*l.zoom
                path.reset();path.moveTo(px,top)
                path.quadTo(px+toward*18f*l.zoom,top+4f*l.zoom+wave,px+toward*34f*l.zoom,top+9f*l.zoom+wave)
                path.quadTo(px+toward*18f*l.zoom,top+14f*l.zoom+wave,px,top+20f*l.zoom)
                path.close();c.drawPath(path,paint)
            }
            Hazards.TOWER->{
                paint.color=shade(0xff9aa1a8.toInt(),light);paint.strokeWidth=1.8f*l.zoom
                val spread=9f*l.zoom
                c.drawLine(px-spread,bottom,px-1.5f*l.zoom,top,paint)
                c.drawLine(px+spread,bottom,px+1.5f*l.zoom,top,paint)
                paint.strokeWidth=1f*l.zoom
                // Zigzag bracing between the two legs, widening toward the base.
                val rung=18f*l.zoom
                var y=top+14f*l.zoom;var side=-1f
                while(y<bottom){
                    val w1=1.5f*l.zoom+(spread-1.5f*l.zoom)*((y-top)/max(1f,bottom-top))
                    val w2=1.5f*l.zoom+(spread-1.5f*l.zoom)*((y+rung-top)/max(1f,bottom-top))
                    c.drawLine(px+side*w1,y,px-side*w2,y+rung,paint)
                    side=-side
                    y+=rung
                }
                paint.style=Paint.Style.FILL
                paint.color=if(sin(t*3f)>0f)0xffff4a3a.toInt() else 0x66ff4a3a
                c.drawCircle(px,top-2f*l.zoom,2.6f*l.zoom,paint)
            }
            else->{
                paint.color=shade(0xff6f7880.toInt(),light);paint.strokeWidth=3f*l.zoom
                c.drawLine(px,top,px,bottom,paint)
                paint.strokeWidth=2f*l.zoom
                c.drawLine(px,top,px+toward*16f*l.zoom,top+5f*l.zoom,paint)
                paint.style=Paint.Style.FILL;paint.color=0xffffe2a0.toInt()
                c.drawCircle(px+toward*16f*l.zoom,top+8f*l.zoom,3.4f*l.zoom,paint)
                if(look.lanterns)lantern(c,px+toward*16f*l.zoom,top+8f*l.zoom,16f*l.zoom)
            }
        }
        paint.style=Paint.Style.FILL;paint.strokeCap=Paint.Cap.BUTT
    }

    /** Fireworks, sky lanterns and line sparks. */
    private fun drawParty(c:Canvas,l:Viewport){
        if(!party.busy)return
        paint.shader=null
        for(s in party.sparks){
            if(s.age<0f)continue
            val f=s.fade
            val px=l.x(s.x);val py=l.y(s.y)
            when(s.kind){
                Celebration.LANTERN->{
                    val a=min(1f,s.age/1.2f)*min(1f,f*4f)
                    if(a<.02f)continue
                    val shader=glow?:RadialGradient(0f,0f,1f,intArrayOf(0xfffff1c4.toInt(),0xb3ffb347.toInt(),0x00ff9a30),
                        floatArrayOf(0f,.22f,1f),Shader.TileMode.CLAMP).also{glow=it}
                    c.save();c.translate(px,py);c.scale(s.size*l.zoom,s.size*l.zoom)
                    paint.style=Paint.Style.FILL;paint.shader=shader;paint.color=Color.argb((a*255).toInt(),255,255,255)
                    c.drawCircle(0f,0f,1f,paint)
                    c.restore();paint.shader=null
                    paint.color=tint(0xffffd27a.toInt(),(a*230).toInt())
                    c.drawRoundRect(px-2.4f*l.zoom,py-3.2f*l.zoom,px+2.4f*l.zoom,py+3.2f*l.zoom,1.4f,1.4f,paint)
                }
                Celebration.ROCKET->{
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=1.6f;paint.strokeCap=Paint.Cap.ROUND
                    paint.color=tint(s.color,220)
                    c.drawLine(px,py,px-s.vx*.03f*l.zoom,py-s.vy*.03f*l.zoom,paint)
                    paint.style=Paint.Style.FILL;paint.strokeCap=Paint.Cap.BUTT
                }
                else->{
                    paint.style=Paint.Style.FILL
                    paint.color=tint(s.color,(255*f).toInt().coerceIn(0,255))
                    c.drawCircle(px,py,max(.6f,s.size*(.5f+.5f*f))*l.zoom,paint)
                }
            }
        }
        paint.style=Paint.Style.FILL
    }

    // ---- Shared pieces ----

    private fun scrim(c:Canvas,height:Float){
        ui.vertical(c,edgeLeft,edgeTop,edgeRight-edgeLeft,height,0xa6101e32.toInt(),0x00101e32)
    }
    private fun iconButton(c:Canvas,cx:Float,cy:Float,label:String,kind:Int=TAP,action:()->Unit,icon:()->Unit){
        ui.circle(c,cx,cy,23f,glass)
        ui.ring(c,cx,cy,23f,1f,edge)
        icon()
        hit(c,cx-24f,cy-24f,48f,48f,24f,label,kind,action)
    }
    private fun backButton(c:Canvas,label:String,action:()->Unit){
        iconButton(c,43f,edgeTop+42f,label,TAP,action){ui.chevron(c,41.5f,edgeTop+42f,16f,white,true)}
    }
    private fun topBar(c:Canvas,title:String,back:()->Unit={goHome()}){
        scrim(c,150f)
        backButton(c,"Back",back)
        ui.shadow(8f,2f,0x66101e32)
        ui.text(c,title,200f,edgeTop+49f,19f,white,ui.bold,Paint.Align.CENTER)
        ui.noShadow()
    }
    private fun sheet(c:Canvas,top:Float){
        ui.sheet(c,edgeLeft,top,edgeRight-edgeLeft,edgeBottom-top+4f,32f,ink)
    }
    private fun label(c:Canvas,text:String,y:Float,x:Float=20f){
        ui.text(c,text,x,y,11f,mint,ui.bold,spacing=.18f)
    }
    /** Draws a small label pill and returns its right edge. */
    private fun chip(c:Canvas,x:Float,y:Float,text:String):Float{
        val w=ui.measure(text,11f,ui.bold,.12f)+22f
        ui.round(c,x,y,w,24f,12f,0x33ffffff)
        ui.text(c,text,x+11f,y+16.5f,11f,white,ui.bold,spacing=.12f)
        return x+w
    }
    private fun ellipsize(text:String,maxWidth:Float,size:Float,face:Typeface=ui.regular):String{
        if(ui.measure(text,size,face)<=maxWidth)return text
        var end=text.length
        while(end>1&&ui.measure(text.substring(0,end)+"…",size,face)>maxWidth)end--
        return text.substring(0,end).trimEnd()+"…"
    }
    private fun tint(color:Int,alpha:Int)=(color and 0xffffff) or (alpha shl 24)
    private fun button(c:Canvas,x:Float,y:Float,w:Float,h:Float,text:String,primary:Boolean,
                       icon:((Float,Float,Int)->Unit)?,action:()->Unit){
        if(primary)ui.round(c,x,y,w,h,h/2,mint)
        else{ui.round(c,x,y,w,h,h/2,0x1affffff);ui.outline(c,x,y,w,h,h/2,0x2effffff)}
        val color=if(primary)ink else white
        val textWidth=ui.measure(text,16f,ui.bold)
        val total=textWidth+(if(icon!=null)30f else 0f)
        var tx=x+(w-total)/2
        if(icon!=null){icon(tx+10f,y+h/2,color);tx+=30f}
        ui.text(c,text,tx,y+h/2+5.8f,16f,color,ui.bold)
        hit(c,x,y,w,h,h/2,text,TAP,action)
    }

    // ---- Home ----

    private fun drawHome(c:Canvas){
        scrim(c,230f)
        backButton(c,"Back to games"){host.finish()}
        iconButton(c,301f,edgeTop+42f,"Profile",TAP,{change(PROFILE)}){
            ui.person(c,301f,edgeTop+42f,22f,white)
        }
        iconButton(c,357f,edgeTop+42f,"Settings",TAP,{change(SETTINGS)}){
            ui.sliders(c,357f,edgeTop+42f,white,0xff27344d.toInt())
        }
        ui.shadow(12f,3f,0x8c101e32.toInt())
        ui.text(c,"Windward",20f,edgeTop+126f,42f,white,ui.heavy,spacing=-.02f)
        val titleWidth=ui.measure("Windward",42f,ui.heavy,-.02f)
        ui.text(c,".",22f+titleWidth,edgeTop+126f,42f,mint,ui.heavy)
        ui.text(c,"KITE BATTLES",22f,edgeTop+152f,11.5f,mint,ui.bold,spacing=.28f)
        ui.noShadow()

        val top=edgeBottom-560f
        // Daily challenges, just above the sheet. Reloads after a cold start or at midnight.
        loadDaily()
        val done=dailyDone.count{it}
        val dailyText=if(done==3)"Daily challenges done" else "Daily challenges  ·  $done of 3"
        val dw=ui.measure(dailyText,13f,ui.bold)+76f
        ui.round(c,20f,top-62f,dw,44f,22f,0xd9101e32.toInt())
        ui.outline(c,20f,top-62f,dw,44f,22f,edge)
        ui.calendar(c,44f,top-40f,18f,sun)
        ui.text(c,dailyText,62f,top-35.5f,13f,white,ui.bold)
        ui.chevron(c,20f+dw-20f,top-40f,10f,faint,false)
        hit(c,20f,top-62f,dw,44f,22f,"Daily challenges, $done of 3 done"){change(DAILY)}

        sheet(c,top)
        val fy=top+24f
        ui.gradient(c,20f,fy,360f,140f,26f,featured)
        val chipEnd=chip(c,38f,fy+20f,"LEVEL $battleLevel")
        // The level's own rooftop, time of day and weather, as shown behind the menu.
        ui.text(c,ellipsize(Scenes.describe(menuScene()),284f-chipEnd,12f,ui.medium),chipEnd+10f,fy+36.5f,12f,
            0xdcffffff.toInt(),ui.medium)
        ui.text(c,"Cut ${Flight.battleGoal(battleLevel)} kites",38f,fy+80f,25f,white,ui.heavy)
        ui.text(c,"${Flight.battleKites(battleLevel)} rival kites  ·  3 lives",38f,fy+106f,13f,0xdcffffff.toInt(),ui.medium)
        ui.text(c,"All levels",38f,fy+128f,12f,white,ui.bold)
        ui.chevron(c,38f+ui.measure("All levels",12f,ui.bold)+8f,fy+124f,8f,white,false)
        hit(c,20f,fy,268f,140f,26f,"Kite Battle levels"){change(LEVELS)}
        ui.shadow(10f,3f,0x40101e32)
        ui.circle(c,324f,fy+70f,32f,mint)
        ui.noShadow()
        ui.play(c,327f,fy+70f,24f,ink)
        hit(c,288f,fy+30f,72f,80f,36f,"Play level $battleLevel"){startBattle(battleLevel)}

        val gy=fy+154f
        modeCard(c,20f,gy,"Tournament","${Tournament.roundName(tourRound)}  ·  ${Tournament.name(tourRound)}",sun,
            {x,y->ui.trophy(c,x,y,24f,sun)}){change(TOURNAMENT)}
        modeCard(c,206f,gy,"Gate Run","Fly through 8 rings",lilac,{x,y->ui.target(c,x,y,24f,lilac)}){change(COURSES)}
        modeCard(c,20f,gy+120f,"Wi-Fi Duel","Play a friend nearby",mint,{x,y->ui.wifi(c,x,y,24f,mint)}){
            room.open(Kites.get(kiteType).agile,::disconnected)
        }
        modeCard(c,206f,gy+120f,"My Kite","${Kites.get(kiteType).name}  ·  ${lineNames[line]} line",pink,
            {x,y->ui.kite(c,x,y-2f,20f,24f,pink,ink)}){change(KITE)}
        if(prefs.getBoolean("unseenUnlocks",false)){
            ui.round(c,272f,gy+120f+24f,42f,20f,10f,sun)
            ui.text(c,"NEW",293f,gy+120f+38f,10f,ink,ui.bold,Paint.Align.CENTER,.12f)
        }
        // Sky Festival: a full-width card under the grid.
        val sy=gy+240f
        ui.round(c,20f,sy,360f,96f,22f,card)
        ui.outline(c,20f,sy,360f,96f,22f,0x14ffffff)
        ui.round(c,34f,sy+28f,40f,40f,13f,tint(coral,0x2e))
        ui.star(c,54f,sy+48f,11f,coral,true)
        ui.text(c,"Sky Festival",88f,sy+42f,16f,white,ui.bold)
        val festivalBest=prefs.getInt("festivalBest",0)
        // The note has to end before the play button at x 326.
        ui.text(c,ellipsize(if(festivalBest>0)"3 minutes  ·  Best streak $festivalBest" else "3 minutes  ·  Cut kites in a row",
            228f,12f),88f,sy+62f,12f,soft,ui.regular)
        ui.circle(c,346f,sy+48f,20f,coral)
        ui.play(c,348f,sy+48f,14f,white)
        hit(c,20f,sy,360f,96f,22f,"Sky Festival"){startFestival()}
    }

    private fun modeCard(c:Canvas,x:Float,y:Float,title:String,note:String,accent:Int,
                         icon:(Float,Float)->Unit,action:()->Unit){
        val w=174f;val h=108f
        ui.round(c,x,y,w,h,22f,card)
        ui.outline(c,x,y,w,h,22f,0x14ffffff)
        ui.round(c,x+14f,y+14f,40f,40f,13f,tint(accent,0x2e))
        icon(x+34f,y+34f)
        ui.chevron(c,x+w-22f,y+30f,12f,faint,false)
        ui.text(c,title,x+14f,y+80f,16f,white,ui.bold)
        ui.text(c,ellipsize(note,w-28f,12f),x+14f,y+98f,12f,soft,ui.regular)
        hit(c,x,y,w,h,22f,title,TAP,action)
    }

    // ---- My Kite ----

    private fun drawKite(c:Canvas){
        topBar(c,"My Kite")
        val next=Unlocks.next(xp)
        heroPill(c,if(next==null)"Everything unlocked" else
            "Next: ${itemName(next[0],next[1])}  ·  "+String.format("%,d XP to go",next[2]-xp),edgeTop+100f)
        val top=edgeBottom-440f
        sheet(c,top)
        var y=top+32f
        label(c,"KITE",y)
        y+=12f
        // Icon proportions follow each sail's shape.
        val icons=arrayOf(floatArrayOf(24f,30f),floatArrayOf(18f,30f),floatArrayOf(27f,26f),floatArrayOf(16f,21f),floatArrayOf(31f,32f))
        for(i in Kites.all.indices){
            val x=20f+i*74f
            val selected=kiteType==i
            val open=unlocked(Unlocks.KITE,i)
            val type=Kites.all[i]
            ui.round(c,x,y,64f,82f,18f,if(selected)tint(mint,0x2e) else card)
            if(selected)ui.outline(c,x,y,64f,82f,18f,mint,2f)
            ui.round(c,x+12f,y+10f,40f,42f,13f,if(open)0xe6fffaf0.toInt() else 0x33fffaf0)
            if(open)ui.kite(c,x+32f,y+31f,icons[i][0],icons[i][1],if(skin==0)(if(type.paint==1)0xff5c14a8.toInt() else 0xff16305a.toInt()) else swatches[skin],sun)
            else ui.lock(c,x+32f,y+33f,18f,soft)
            ui.text(c,type.name,x+32f,y+71f,11.5f,if(open)white else soft,ui.bold,Paint.Align.CENTER)
            hit(c,x,y,64f,82f,18f,"Kite: "+type.name+", "+type.note+if(open)"" else ", locked"){setKite(i)}
        }
        y+=82f+22f
        val chosenKite=Kites.get(kiteType)
        ui.text(c,chosenKite.name+"  ·  "+chosenKite.note,20f,y,12.5f,soft,ui.regular)
        y+=28f
        label(c,"LINE",y);y+=12f
        segments(c,20f,y,360f,40f,lineNames,line,"Line",Unlocks.LINE){setLine(it)}
        y+=40f+22f
        ui.text(c,lineNotes[line],20f,y,12.5f,soft,ui.regular)
        y+=30f
        label(c,"TAIL",y);y+=12f
        segments(c,20f,y,360f,40f,tailNames,tail,"Tail",Unlocks.TAIL){setTail(it)}
        y+=40f+30f
        label(c,"COLOR",y);y+=14f
        for(i in swatches.indices){
            val cx=37f+i*46.5f;val cy=y+18f
            val open=unlocked(Unlocks.COLOR,i)
            ui.circle(c,cx,cy,16f,swatches[i])
            ui.ring(c,cx,cy,16f,1.5f,0x66ffffff)
            if(!open){ui.circle(c,cx,cy,16f,0x8c101e32.toInt());ui.lock(c,cx,cy+1f,14f,white)}
            if(skin==i){ui.ring(c,cx,cy,21f,2.5f,mint);ui.check(c,cx,cy,13f,white)}
            hit(c,cx-23f,cy-24f,46f,48f,23f,"Color: "+colorNames[i]+if(open)"" else ", locked"){setSkin(i)}
        }
    }

    private fun segments(c:Canvas,x:Float,y:Float,w:Float,h:Float,labels:Array<String>,selected:Int,
                         noun:String,category:Int=-1,pick:(Int)->Unit){
        val locks=if(category<0)null else BooleanArray(labels.size){!unlocked(category,it)}
        ui.segmented(c,x,y,w,h,labels,selected,mint,ink,soft,locks)
        val seg=w/labels.size
        for(i in labels.indices)
            hit(c,x+i*seg,y,seg,h,h/2,"$noun: ${labels[i]}"+if(locks!=null&&locks[i])", locked" else ""){pick(i)}
    }

    /** A pill over the sky; shows the latest notice instead while one is active. */
    private fun heroPill(c:Canvas,text:String,cy:Float){
        val active=android.os.SystemClock.elapsedRealtime()<noticeUntil
        pill(c,if(active)notice else text,cy,if(active)sun else white)
    }

    // ---- Level map ----

    private fun drawLevels(c:Canvas){
        topBar(c,"Kite Battle")
        val stars=(1 until battleLevel).sumOf{prefs.getInt("stars$it",0)}
        heroPill(c,"Level $battleLevel reached  ·  $stars stars",edgeTop+108f)
        val top=edgeTop+146f
        sheet(c,top)
        val last=max(20,battleLevel+3)
        val pages=(last+19)/20
        if(levelPage<0)levelPage=(battleLevel-1)/20
        levelPage=levelPage.coerceIn(0,pages-1)
        for(k in 0 until 20){
            val level=levelPage*20+k+1
            if(level>last)break
            val x=20f+(k%4)*94f;val y=top+26f+(k/4)*98f
            val open=level<=battleLevel
            val current=level==battleLevel
            ui.round(c,x,y,78f,86f,18f,if(current)tint(mint,0x2e) else card)
            if(current)ui.outline(c,x,y,78f,86f,18f,mint,2f)
            if(open){
                val s=prefs.getInt("stars$level",0)
                ui.text(c,"$level",x+39f,y+45f,24f,white,ui.heavy,Paint.Align.CENTER)
                for(i in 0..2)ui.star(c,x+21f+i*18f,y+67f,7f,if(i<s)sun else 0x40ffffff,i<s)
                hit(c,x,y,78f,86f,18f,"Level $level"+(if(s>0)", $s stars" else if(current)", next to play" else "")){startBattle(level)}
            }else{
                ui.lock(c,x+39f,y+38f,20f,faint)
                ui.text(c,"$level",x+39f,y+70f,13f,faint,ui.bold,Paint.Align.CENTER)
                hit(c,x,y,78f,86f,18f,"Level $level, locked"){notify("Clear level ${level-1} first")}
            }
        }
        val by=top+26f+5*98f+4f
        val playX=if(pages>1)104f else 52f
        val playW=if(pages>1)192f else 296f
        button(c,playX,by,playW,52f,"Play level $battleLevel",true,{x,yy,color->ui.play(c,x,yy,16f,color)}){
            startBattle(battleLevel)
        }
        if(pages>1){
            if(levelPage>0)iconButton(c,64f,by+26f,"Previous levels",TAP,{levelPage--}){ui.chevron(c,62.5f,by+26f,14f,white,true)}
            if(levelPage<pages-1)iconButton(c,336f,by+26f,"More levels",TAP,{levelPage++}){ui.chevron(c,337.5f,by+26f,14f,white,false)}
        }
    }

    // ---- Daily challenges ----

    private fun drawDaily(c:Canvas){
        topBar(c,"Daily challenges")
        loadDaily()
        heroPill(c,"New challenges in ${untilTomorrow()}",edgeTop+108f)
        val top=edgeBottom-420f
        sheet(c,top)
        for(i in challenges.indices){
            val ch=challenges[i];val p=dailyProgress[i];val done=dailyDone[i]
            val y=top+28f+i*124f
            ui.round(c,20f,y,360f,110f,22f,if(done)tint(mint,0x24) else card)
            if(done)ui.outline(c,20f,y,360f,110f,22f,tint(mint,0x99),1.5f)
            ui.round(c,36f,y+18f,44f,44f,14f,tint(if(done)mint else sun,0x2e))
            when(ch.type){
                Daily.GATE,Daily.FAST_GATE->ui.target(c,58f,y+40f,24f,if(done)mint else sun)
                Daily.CATCH->ui.star(c,58f,y+40f,11f,if(done)mint else sun,true)
                Daily.AIR->ui.calendar(c,58f,y+40f,22f,if(done)mint else sun)
                else->ui.scissors(c,58f,y+41f,22f,if(done)mint else sun)
            }
            ui.wrap(c,challengeText(ch),94f,y+36f,15f,white,190f,19f,ui.bold)
            val chipText=if(done)"Done" else "+${ch.reward} XP"
            val cw=ui.measure(chipText,11f,ui.bold)+20f
            ui.round(c,364f-cw,y+18f,cw,24f,12f,if(done)mint else tint(sun,0x33))
            ui.text(c,chipText,364f-cw/2,y+34.5f,11f,if(done)ink else sun,ui.bold,Paint.Align.CENTER)
            val fraction=(p.toFloat()/ch.target).coerceIn(0f,1f)
            ui.round(c,94f,y+80f,190f,8f,4f,0x26ffffff)
            ui.round(c,94f,y+80f,max(8f,190f*fraction),8f,4f,if(done)mint else sun)
            ui.text(c,progressText(ch,p),364f,y+89f,12.5f,soft,ui.bold,Paint.Align.RIGHT)
            val gate=ch.type==Daily.GATE||ch.type==Daily.FAST_GATE
            hit(c,20f,y,360f,110f,22f,challengeText(ch)+", "+progressText(ch,p)+if(done)", done" else ""){
                if(gate)change(COURSES) else startBattle(battleLevel)
            }
        }
    }

    // ---- Tournament ----

    private val trophyCard=intArrayOf(0xff4a2c10.toInt(),0xff9a5a1a.toInt(),0xffd9a03a.toInt())
    private val designColors=intArrayOf(0xffff3614.toInt(),0xff048c69.toInt(),0xfff51a61.toInt(),
        0xffffad14.toInt(),0xff1a85f2.toInt(),0xffff780f.toInt())

    private fun avatar(c:Canvas,cx:Float,cy:Float,r:Float,f:Flyer){
        ui.circle(c,cx,cy,r,designColors[(f.design-2).coerceIn(0,5)])
        ui.ring(c,cx,cy,r,1.5f,0x66ffffff)
        ui.text(c,f.name.substringAfterLast(' ').take(1),cx,cy+r*.36f,r,white,ui.heavy,Paint.Align.CENTER)
    }

    private fun drawTournament(c:Canvas){
        topBar(c,"Tournament")
        val titles=prefs.getInt("titles",0)
        heroPill(c,"Season $season  ·  "+(if(titles==1)"1 title" else "$titles titles"),edgeTop+108f)
        val top=edgeBottom-550f
        sheet(c,top)
        val next=Tournament.flyer(tourRound,season)
        val fy=top+24f
        ui.gradient(c,20f,fy,360f,156f,26f,trophyCard)
        chip(c,38f,fy+20f,Tournament.roundName(tourRound).uppercase())
        avatar(c,62f,fy+92f,24f,next)
        ui.text(c,next.name,98f,fy+90f,23f,white,ui.heavy)
        ui.text(c,Tournament.styleNames[next.style]+"  ·  "+Tournament.styleNotes[next.style],98f,fy+112f,12f,0xe6ffffff.toInt(),ui.medium)
        ui.text(c,ellipsize(Scenes.describe(next.scene),200f,12f),98f,fy+134f,12f,0xc7ffffff.toInt(),ui.regular)
        hit(c,20f,fy,268f,156f,26f,"${Tournament.roundName(tourRound)}: ${next.name}, ${Tournament.styleNames[next.style]}"){startTournament()}
        ui.shadow(10f,3f,0x40101e32)
        ui.circle(c,328f,fy+60f,30f,sun)
        ui.noShadow()
        ui.play(c,331f,fy+60f,22f,ink)
        hit(c,292f,fy+24f,72f,72f,36f,"Fly the match against ${next.name}"){startTournament()}

        val ly=fy+172f
        for(r in 0 until Tournament.ROUNDS){
            val f=Tournament.flyer(r,season)
            val ry=ly+r*52f
            val beaten=r<tourRound;val current=r==tourRound
            ui.round(c,20f,ry,360f,44f,14f,if(current)tint(sun,0x2e) else card)
            if(current)ui.outline(c,20f,ry,360f,44f,14f,tint(sun,0xb3),1.5f)
            avatar(c,44f,ry+22f,13f,f)
            ui.text(c,f.name,66f,ry+20f,14f,if(r>tourRound)soft else white,ui.bold)
            ui.text(c,Tournament.styleNames[f.style],66f,ry+36f,11.5f,soft,ui.regular)
            ui.text(c,Tournament.roundName(r),326f,ry+27f,12f,soft,ui.medium,Paint.Align.RIGHT)
            when{
                beaten->ui.check(c,353f,ry+22f,15f,mint)
                current->ui.play(c,354f,ry+22f,13f,sun)
                else->ui.lock(c,353f,ry+23f,14f,faint)
            }
            val status=when{beaten->"beaten";current->"next match";else->"locked"}
            hit(c,20f,ry,360f,44f,14f,"${Tournament.roundName(r)}: ${f.name}, $status"){
                when{
                    current->startTournament()
                    beaten->notify("You beat ${f.name} this season")
                    else->notify("Beat ${Tournament.name(tourRound)} first")
                }
            }
        }
    }

    // ---- Location & weather ----

    private var thumbs:Array<BitmapShader?>?=null
    private val thumbSize=IntArray(Places.COUNT)
    private val thumbMatrix=Matrix()

    /** Square crops of each place, decoded once when the screen first opens. */
    private fun thumbnails():Array<BitmapShader?>{
        thumbs?.let{return it}
        val ids=intArrayOf(R.drawable.old_delhi,R.drawable.loc_jaipur,R.drawable.loc_jodhpur,R.drawable.loc_varanasi,
            R.drawable.env_rooftop,R.drawable.env_coast,R.drawable.env_dusk)
        val list=Array<BitmapShader?>(ids.size){i->
            val options=BitmapFactory.Options().apply{inSampleSize=4;inScaled=false}
            val full=BitmapFactory.decodeResource(resources,ids[i],options)
            if(full==null)null else{
                val side:Int;val left:Int;val top:Int
                if(Places.photo(i)){
                    val f=Places.frames[i]
                    val ppu=full.width/f[2]
                    side=min(min(full.width,full.height),(330f*ppu).roundToInt())
                    left=((200f-f[0])*ppu-side/2f).roundToInt().coerceIn(0,full.width-side)
                    top=((f[4]+40f-f[1])*ppu-side/2f).roundToInt().coerceIn(0,full.height-side)
                }else{
                    side=full.height/2;left=(full.width-side)/2;top=full.height/4
                }
                val crop=Bitmap.createBitmap(full,left,top,side,side)
                if(crop!==full)full.recycle()
                thumbSize[i]=side
                BitmapShader(crop,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
            }
        }
        thumbs=list
        return list
    }

    private fun thumb(c:Canvas,i:Int,x:Float,y:Float,size:Float,r:Float){
        val shader=thumbnails()[i]
        if(shader==null){ui.round(c,x,y,size,size,r,0x33ffffff);return}
        val k=size/thumbSize[i]
        thumbMatrix.setScale(k,k);thumbMatrix.postTranslate(x,y)
        shader.setLocalMatrix(thumbMatrix)
        paint.style=Paint.Style.FILL;paint.color=Color.WHITE;paint.shader=shader
        bounds.set(x,y,x+size,y+size);c.drawRoundRect(bounds,r,r,paint)
        paint.shader=null
    }

    private fun drawPlaces(c:Canvas){
        topBar(c,"Location & weather"){change(SETTINGS)}
        val top=edgeBottom-566f
        sheet(c,top)
        var y=top+30f
        label(c,"LOCATION",y)
        y+=12f
        for(k in 0..Places.COUNT){
            val i=k-1
            val x=20f+(k%2)*186f;val cy=y+(k/2)*70f
            val selected=place==i
            ui.round(c,x,cy,174f,60f,18f,if(selected)tint(mint,0x2e) else card)
            if(selected)ui.outline(c,x,cy,174f,60f,18f,mint,2f)
            if(i<0)for(q in 0..3)thumb(c,q,x+9f+(q%2)*22f,cy+8f+(q/2)*22f,21f,6f)
            else thumb(c,i,x+9f,cy+8f,44f,12f)
            val name=if(i<0)"Each level" else Places.names[i]
            val note=when{i<0->"Changes as you play";Places.photo(i)->"Live sky";else->"360° view"}
            ui.text(c,name,x+64f,cy+27f,14.5f,white,ui.bold)
            ui.text(c,note,x+64f,cy+45f,11.5f,soft,ui.regular)
            hit(c,x,cy,174f,60f,18f,"Location: $name"+if(selected)", selected" else ""){setPlace(i)}
        }
        y+=4*70f+20f
        val ownLight=place>=0&&!Places.photo(place)
        label(c,"TIME OF DAY",y);y+=12f
        if(ownLight)ui.segmented(c,20f,y,360f,40f,timeChoices,-1,mint,ink,faint)
        else segments(c,20f,y,360f,40f,timeChoices,daylight+1,"Time of day"){setDaylight(it-1)}
        y+=40f+30f
        label(c,"WEATHER",y);y+=12f
        segments(c,20f,y,360f,40f,weatherChoices,weather+1,"Weather"){setWeather(it-1)}
        y+=40f+28f
        val note=if(ownLight)"360° places keep the light they were photographed in."
            else "Auto changes with each Kite Battle level."
        ui.text(c,note,20f,y,12.5f,soft,ui.regular)
        ui.text(c,"Tournament matches are flown at each rival's rooftop.",20f,y+20f,12.5f,soft,ui.regular)
    }

    // ---- Profile ----

    private fun drawProfile(c:Canvas){
        topBar(c,"Profile")
        val cy=edgeTop+150f
        ui.round(c,104f,cy-72f,192f,198f,28f,0xc7101e32.toInt())
        ui.circle(c,200f,cy,48f,0x33ffffff)
        ui.ring(c,200f,cy,48f,3f,mint)
        ui.shadow(8f,2f,0x66101e32)
        ui.text(c,"$battleLevel",200f,cy+14f,40f,white,ui.heavy,Paint.Align.CENTER)
        ui.text(c,"LEVEL REACHED",200f,cy+82f,11f,mint,ui.bold,Paint.Align.CENTER,.2f)
        ui.text(c,String.format("%,d XP",prefs.getInt("xp",0)),200f,cy+106f,15f,white,ui.bold,Paint.Align.CENTER)
        ui.noShadow()
        val top=edgeBottom-520f
        sheet(c,top)
        val seconds=prefs.getInt("flightSeconds",0)
        val air=if(seconds>=3600)"${seconds/3600} h ${seconds%3600/60} m" else String.format("%d:%02d",seconds/60,seconds%60)
        val gate=(0..2).map{prefs.getInt(gateKey(it),0)}.filter{it>0}.minOrNull()
        val stats=arrayOf(
            "Kites cut" to prefs.getInt("cuts",0).toString(),
            "Kites caught" to prefs.getInt("catches",0).toString(),
            "Kites lost" to prefs.getInt("lost",0).toString(),
            "Levels cleared" to prefs.getInt("cleared",0).toString(),
            "Duel wins" to prefs.getInt("duelWins",0).toString(),
            "Air time" to air,
            "Best gate time" to (gate?.let{"$it s"}?:"—"),
            "Flights" to prefs.getInt("games",0).toString(),
            "Matches won" to prefs.getInt("matchWins",0).toString(),
            "Tournament titles" to prefs.getInt("titles",0).toString(),
            "Lines sliced" to prefs.getInt("slices",0).toString(),
            "Best festival streak" to prefs.getInt("festivalBest",0).toString())
        for(i in stats.indices){
            val x=20f+(i%2)*186f;val y=top+26f+(i/2)*80f
            ui.round(c,x,y,174f,70f,18f,card)
            ui.text(c,stats[i].second,x+16f,y+34f,22f,white,ui.heavy)
            ui.text(c,stats[i].first,x+16f,y+55f,12f,soft,ui.regular)
        }
    }

    // ---- Settings ----

    private fun drawSettings(c:Canvas){
        topBar(c,"Settings")
        val top=edgeTop+88f
        sheet(c,top)
        var y=top+30f
        var rows=group(c,y,"SOUND",2)
        toggleRow(c,rows,0,"Sound effects",sound,icon={x,yy->ui.speaker(c,x,yy,20f,mint)}){setSound(!sound)}
        toggleRow(c,rows,1,"Background music",music,icon={x,yy->ui.note(c,x,yy,20f,mint)}){setMusic(!music)}
        y=rows+2*56f+24f
        rows=group(c,y,"CONTROLS",5)
        segmentRow(c,rows,0,"Fight controls",steeringNames,steering){setSteering(it)}
        segmentRow(c,rows,1,"Cutting",cuttingNames,cutting){setCutting(it)}
        toggleRow(c,rows,2,"Tilt steering",gyro,enabled=motion.available,
            note=if(!motion.available)"Not available on this phone" else if(steering==1)"Used when dragging" else null){setTilt(!gyro)}
        segmentRow(c,rows,3,"Tilt speed",speedNames,speed){setSpeed(it)}
        toggleRow(c,rows,4,"Vibration",vibration){setVibration(!vibration)}
        y=rows+5*56f+24f
        rows=group(c,y,"GAME",3)
        linkRow(c,rows,0,"Location & weather",if(place<0)"Each level" else Places.names[place]){change(PLACES)}
        segmentRow(c,rows,1,"Graphics",qualityNames,quality){setQuality(it)}
        linkRow(c,rows,2,"How to play",""){change(HELP)}
    }

    private fun group(c:Canvas,y:Float,title:String,rows:Int):Float{
        label(c,title,y)
        val top=y+12f
        ui.round(c,20f,top,360f,rows*56f,20f,card)
        for(i in 1 until rows)ui.round(c,36f,top+i*56f,328f,1f,0f,0x17ffffff)
        return top
    }
    private fun toggleRow(c:Canvas,top:Float,index:Int,title:String,on:Boolean,enabled:Boolean=true,
                          note:String?=null,icon:((Float,Float)->Unit)?=null,action:()->Unit){
        val y=top+index*56f
        var tx=36f
        if(icon!=null){icon(49f,y+28f);tx=72f}
        val color=if(enabled)white else faint
        if(note==null)ui.text(c,title,tx,y+33f,15f,color,ui.medium)
        else{ui.text(c,title,tx,y+25f,15f,color,ui.medium);ui.text(c,note,tx,y+43f,11.5f,faint,ui.regular)}
        ui.toggle(c,318f,y+14f,on,enabled,mint,ink)
        if(enabled)hit(c,20f,y,360f,56f,if(index==0)20f else 0f,"$title: "+if(on)"On" else "Off",TAP,action)
    }
    private fun linkRow(c:Canvas,top:Float,index:Int,title:String,value:String,action:()->Unit){
        val y=top+index*56f
        ui.text(c,title,36f,y+33f,15f,white,ui.medium)
        ui.text(c,value,338f,y+33f,14f,soft,ui.regular,Paint.Align.RIGHT)
        ui.chevron(c,354f,y+28f,12f,faint,false)
        hit(c,20f,y,360f,56f,if(index==0)20f else 0f,"$title: $value",TAP,action)
    }
    private fun segmentRow(c:Canvas,top:Float,index:Int,title:String,labels:Array<String>,selected:Int,pick:(Int)->Unit){
        val y=top+index*56f
        ui.text(c,title,36f,y+33f,15f,white,ui.medium)
        segments(c,148f,y+10f,216f,36f,labels,selected,title,pick=pick)
    }

    // ---- How to play ----

    private fun drawHelp(c:Canvas){
        topBar(c,"How to play")
        val top=edgeTop+88f
        sheet(c,top)
        for(i in help.indices){
            val y=top+22f+i*68f
            ui.circle(c,42f,y+22f,20f,tint(mint,0x2e))
            when(i){
                0->ui.finger(c,42f,y+21f,22f,mint)
                1->ui.arrow(c,42f,y+22f,18f,mint,false)
                2->ui.arrow(c,42f,y+22f,18f,mint,true)
                3->ui.restart(c,42f,y+22f,18f,mint)
                4->ui.scissors(c,42f,y+23f,20f,mint)
                5->ui.star(c,42f,y+22f,10f,mint,true)
                6->ui.warning(c,42f,y+22f,20f,mint)
                7->ui.flag(c,43f,y+22f,20f,mint)
                8->ui.calendar(c,42f,y+22f,18f,mint)
                else->ui.trophy(c,42f,y+22f,20f,mint)
            }
            ui.text(c,help[i].first,76f,y+15f,14.5f,white,ui.bold)
            ui.wrap(c,help[i].second,76f,y+33f,12f,soft,296f)
        }
    }

    // ---- Gate Run ----

    private fun drawCourses(c:Canvas){
        topBar(c,"Gate Run")
        pill(c,"Fly through 8 gold rings as fast as you can",edgeTop+120f)
        val top=edgeBottom-360f
        sheet(c,top)
        for(i in 0..2){
            val y=top+28f+i*106f
            ui.round(c,20f,y,360f,92f,22f,card)
            ui.round(c,36f,y+22f,48f,48f,15f,tint(sun,0x2e))
            ui.target(c,60f,y+46f,26f,sun)
            ui.text(c,courseNames[i],100f,y+42f,17f,white,ui.bold)
            val time=prefs.getInt(gateKey(i),0)
            val medal=prefs.getInt("medal$i",0)
            ui.text(c,if(time>0)"Best $time s  ·  ${medalNames[medal]}" else "Not flown yet",100f,y+64f,12.5f,soft,ui.regular)
            ui.circle(c,346f,y+46f,20f,mint)
            ui.play(c,348f,y+46f,14f,ink)
            hit(c,20f,y,360f,92f,22f,"Fly the ${courseNames[i]} course"){startGate(i)}
        }
    }

    // ---- In flight ----

    private fun coach():String?=if(!tutorial)null else if(game.duel&&game.gestures)when(tutorialStep){
        0->"Tap left or right of your kite to turn its nose"
        1->"Swipe down to pull. It flies where the nose points"
        2->"Swipe up to give line. The kite drops back and spins"
        3->if(game.autoCut)"Cross a rival's line while pulling to cut it" else "Cross a line, wait for the lock, then tap Cut"
        else->"Great cut! Hook the falling kite with your line"
    }else if(game.duel)when(tutorialStep){
        0->"Drag in the sky to steer your kite"
        1->"Hold Pull to tighten the line"
        2->"Hold Release to let out line"
        3->if(game.autoCut)"Cross a rival's line while holding Pull" else "Cross a line, wait for the lock, then tap Cut"
        else->"Great cut! Hook or fly into the falling kite"
    }else when(tutorialStep){
        0->"Drag in the sky to steer your kite"
        1->"Hold Pull — your kite climbs"
        2->"Hold Release — your kite drifts down"
        3->"Fly through the gold ring"
        else->"Nice flying!"
    }

    private fun pill(c:Canvas,text:String,cy:Float,color:Int=white,width:Float=0f){
        val w=if(width>0f)width else ui.measure(text,13.5f,ui.bold)+40f
        ui.round(c,200f-w/2,cy-19f,w,38f,19f,0xd9101e32.toInt())
        ui.text(c,text,200f,cy+5f,13.5f,color,ui.bold,Paint.Align.CENTER)
    }

    private fun drawHud(c:Canvas,g:Flight,active:Boolean){
        val y=edgeTop+42f
        ui.circle(c,43f,y,23f,glass);ui.ring(c,43f,y,23f,1f,edge)
        ui.pause(c,43f,y,18f,white)
        if(active)hit(c,19f,y-24f,48f,48f,24f,"Pause",INSTANT){pauseGame()}
        if(gyro&&active){
            ui.round(c,20f,y+34f,82f,30f,15f,glass)
            ui.text(c,"Center",61f,y+54f,12.5f,mint,ui.bold,Paint.Align.CENTER)
            hit(c,20f,y+34f,82f,30f,15f,"Center tilt",INSTANT){motion.center()}
        }

        // Wind, in kilometres per hour as a person on the roof would feel it.
        val kmh=(6f+abs(g.wind)*.55f).roundToInt()
        val state=when{
            scene.weather==Weather.RAIN->"Rain"
            g.gust>.62f->"Gusty"
            g.power<.35f->"Light wind"
            else->"Steady wind"
        }
        ui.round(c,148f,y-21f,104f,42f,21f,glass)
        ui.chevron(c,if(g.wind<0)166f else 168f,y,10f,mint,g.wind<0)
        ui.text(c,"$kmh km/h",182f,y-1f,13f,white,ui.bold)
        ui.text(c,state,182f,y+13f,10f,soft,ui.regular)

        // Score badge, top right.
        val bx=294f;val by=edgeTop+19f
        ui.shadow(8f,2f,0x40000000)
        ui.gradient(c,bx,by,86f,48f,14f,badge)
        ui.noShadow()
        val big:String;val small:String;val strip:String
        when{
            g.festival->{
                val left=ceil(g.timeLeft).toInt()
                big="${g.streak}";small="STREAK";strip=String.format("%d:%02d",left/60,left%60)
            }
            g.tournament->{big="${g.points} : ${g.rival}";small="MATCH";strip="FIRST TO ${g.goal}"}
            g.battle->{big="${g.points}";small="CUT";strip="GOAL ${g.goal}"}
            g.duel->{big="${g.points} : ${g.rival}";small="SCORE";strip="FIRST TO 3"}
            else->{big="${g.points}/8";small="RINGS";strip="${ceil(g.time).toInt()} s"}
        }
        ui.text(c,big,bx+43f,by+29f,22f,white,ui.heavy,Paint.Align.CENTER)
        ui.text(c,small,bx+43f,by+42f,9f,white,ui.bold,Paint.Align.CENTER,.18f)
        ui.round(c,bx+6f,by+44f,74f,20f,10f,mint)
        ui.text(c,strip,bx+43f,by+58f,10f,ink,ui.bold,Paint.Align.CENTER,.1f)
        val livesRow=g.battle&&!g.tournament&&!g.festival
        if(livesRow){
            // Kites left in this level.
            ui.round(c,bx+6f,by+70f,74f,26f,13f,glass)
            for(i in 0 until g.lives){
                val left=i<g.lives-g.rival
                ui.kite(c,bx+21f+i*22f,by+82f,12f,15f,if(left)sun else 0x33ffffff,if(left)ink else 0x33ffffff)
            }
        }
        if(g.battle&&(g.festival||g.caught>0||g.slices>0)){
            // Catches, slices and, in a festival, the best streak and total cuts.
            val parts=ArrayList<String>(4)
            if(g.festival){parts.add("Best ${g.bestStreak}");parts.add("${g.points} cut")}
            if(g.caught>0)parts.add("${g.caught} caught")
            if(g.slices>0)parts.add("${g.slices} sliced")
            val text=parts.joinToString("  ·  ")
            val w=ui.measure(text,10.5f,ui.bold)+22f
            val right=if(livesRow)bx+2f else bx+80f
            ui.round(c,right-w,by+70f,w,26f,13f,glass)
            ui.text(c,text,right-w/2,by+87f,10.5f,white,ui.bold,Paint.Align.CENTER)
        }

        val message=when{
            otherPaused->"Waiting for your friend to resume"
            g.flash>0f->g.message
            else->null
        }
        if(message!=null)pill(c,message,edgeTop+150f,if(g.flash>0f&&g.events==0&&message.startsWith("Your"))coral else white)

        val tip=coach()
        if(tip!=null)pill(c,tip,edgeBottom-196f,if(tutorialStep==4)sun else white,344f)

        // Reel buttons and line tension, bottom left.
        val bottom=edgeBottom-100f
        val tension=g.tension
        ui.text(c,"TENSION",20f,bottom-24f,9.5f,soft,ui.bold,spacing=.16f)
        ui.round(c,20f,bottom-16f,156f,6f,3f,0x33ffffff)
        ui.round(c,20f,bottom-16f,max(6f,156f*tension),6f,3f,
            if(tension>.83f)coral else if(tension<.25f)sun else mint)
        holdButton(c,20f,bottom,"Pull",false,g.reel==1||tutorial&&tutorialStep==1,HOLD_PULL,active)
        holdButton(c,104f,bottom,"Release",true,g.reel==-1||tutorial&&tutorialStep==2,HOLD_RELEASE,active)

        if(g.duel&&!(g.battle&&g.autoCut)){
            val cx=336f;val cy=bottom+34f
            val ready=g.cutReady()&&!otherPaused
            val clock=android.os.SystemClock.elapsedRealtime()*1e-3f
            if(ready)ui.ring(c,cx,cy,44f+3f*sin(clock*10f),3f,tint(sun,0xaa))
            ui.shadow(10f,3f,0x50000000)
            ui.circle(c,cx,cy,40f,if(ready)sun else coral)
            ui.noShadow()
            ui.scissors(c,cx,cy-7f,22f,if(ready)ink else white)
            ui.text(c,"CUT",cx,cy+22f,11f,if(ready)ink else white,ui.bold,Paint.Align.CENTER,.14f)
            if(g.battle&&!ready&&g.engagedRival()>=0)ui.arc(c,cx,cy,46f,4f,sun,g.lockProgress())
            if(active)hit(c,cx-42f,cy-42f,84f,84f,42f,"Cut",INSTANT){cut()}
        }
    }

    private fun holdButton(c:Canvas,x:Float,y:Float,text:String,up:Boolean,on:Boolean,kind:Int,active:Boolean){
        ui.round(c,x,y,72f,72f,24f,if(on)sun else glass)
        ui.outline(c,x,y,72f,72f,24f,if(on)sun else edge)
        ui.arrow(c,x+36f,y+28f,22f,if(on)ink else white,up)
        ui.text(c,text,x+36f,y+58f,11.5f,if(on)ink else white,ui.bold,Paint.Align.CENTER)
        if(active)hits.add(Hit(x,y,x+72f,y+72f,text,kind){})
    }

    private fun cut(){
        if(otherPaused)return
        if(multiplayer){if(game.cooldown<=0)cuts++}else game.pull()
    }

    private fun dim(c:Canvas){ui.round(c,edgeLeft,edgeTop,edgeRight-edgeLeft,edgeBottom-edgeTop,0f,0xb30a1222.toInt())}
    private fun panel(c:Canvas,y:Float,h:Float){
        ui.shadow(24f,8f,0x66000000)
        ui.round(c,28f,y,344f,h,28f,ink)
        ui.noShadow()
        ui.outline(c,28f,y,344f,h,28f,0x1affffff)
    }

    private fun drawPause(c:Canvas,g:Flight){
        dim(c)
        val buttons=if(multiplayer)2 else 3
        val h=124f+buttons*62f
        val y=400f-h/2
        panel(c,y,h)
        ui.text(c,"Paused",200f,y+56f,26f,white,ui.heavy,Paint.Align.CENTER)
        val o=g.opponent
        val summary=when{
            g.festival->{
                val left=ceil(g.timeLeft).toInt()
                "Sky Festival  ·  Streak ${g.streak}  ·  "+String.format("%d:%02d left",left/60,left%60)
            }
            o!=null->"${Tournament.roundName(o.round)}  ·  You ${g.points} : ${g.rival} ${o.name}"
            g.battle->"Level $played  ·  ${g.points} of ${g.goal} kites cut"
            g.duel->"Wi-Fi Duel  ·  You ${g.points} : ${g.rival} Friend"
            else->"Gate Run  ·  ${g.points} of 8 rings"
        }
        ui.text(c,summary,200f,y+84f,13f,soft,ui.regular,Paint.Align.CENTER)
        if(!multiplayer)ui.text(c,Scenes.describe(scene),200f,y+102f,11.5f,faint,ui.regular,Paint.Align.CENTER)
        var by=y+112f
        button(c,52f,by,296f,52f,"Resume",true,{x,yy,color->ui.play(c,x,yy,16f,color)}){change(FLIGHT)}
        by+=62f
        if(!multiplayer){
            button(c,52f,by,296f,52f,"Restart",false,{x,yy,color->ui.restart(c,x,yy,18f,color)}){restart()}
            by+=62f
        }
        button(c,52f,by,296f,52f,if(multiplayer)"Leave duel" else "Main menu",false,
            {x,yy,color->ui.home(c,x,yy,18f,color)}){goHome()}
    }

    private fun drawResult(c:Canvas,g:Flight){
        dim(c)
        val o=g.opponent
        val buttons=if(g.battle&&g.won&&o==null&&!g.festival)3 else 2
        val rows=ArrayList<Pair<String,String>>(8)
        when{
            g.festival->{
                rows.add("Best streak" to if(newBest)"${g.bestStreak}  ·  New best!" else "${g.bestStreak}")
                rows.add("Kites cut" to "${g.points}")
                rows.add("Kites caught" to "${g.caught}")
                if(g.slices>0)rows.add("Lines sliced" to "${g.slices}")
                rows.add("Kites lost" to "${g.rival}")
                rows.add("XP earned" to "+$resultXp")
            }
            o!=null->{
                rows.add("Kites caught" to "${g.caught}")
                if(g.slices>0)rows.add("Lines sliced" to "${g.slices}")
                if(titleWon)rows.add("Title bonus" to "+${Tournament.TITLE_XP} XP")
                rows.add("XP earned" to "+$resultXp")
            }
            g.battle->{
                rows.add("Kites caught" to "${g.caught}")
                if(g.slices>0)rows.add("Lines sliced" to "${g.slices}")
                rows.add("Kites lost" to "${g.rival}")
                rows.add("XP earned" to "+$resultXp")
            }
            g.duel->{
                rows.add("Result" to if(g.won)"Win" else "Loss")
                rows.add("XP earned" to "+$resultXp")
            }
            else->{
                rows.add("Best time" to if(newBest)"New best!" else "$best s")
                rows.add("Medal" to medalNames[lastMedal])
                rows.add("XP earned" to "+$resultXp")
            }
        }
        val plain=rows.size
        if(dailyXp>0)rows.add((if(finishedChallenges.size>1)"Daily challenges" else "Daily challenge") to "+$dailyXp XP")
        for(item in unlockedNow.take(2))rows.add("Unlocked" to itemName(item[0],item[1]))
        val h=180f+rows.size*28f+buttons*62f+14f
        val y=400f-h/2
        panel(c,y,h)
        val title:String;val subtitle:String
        when{
            g.festival->{
                title=if(g.won)"Festival star!" else "Festival over"
                subtitle="Sky Festival  ·  A streak of ${g.goal} earns the star"
            }
            o!=null->{
                title=when{titleWon->"Tournament champion!";g.won->"You beat ${o.name}!";else->"${o.name} wins"}
                subtitle=if(titleWon)"Season $playedSeason complete" else Tournament.roundName(playedRound)+"  ·  "+Tournament.styleNames[o.style]+" flyer"
            }
            g.battle->{
                title=if(g.won)"Level $played cleared!" else "Out of kites"
                subtitle=if(g.won)"You cut all ${g.goal} kites" else "You cut ${g.points} of ${g.goal} kites"
            }
            g.duel->{title=if(g.won)"You win!" else "Your friend wins";subtitle="Wi-Fi Duel  ·  ${g.points} : ${g.rival}"}
            else->{title="Course complete";subtitle=courseNames[course]+" course"}
        }
        ui.text(c,title,200f,y+58f,25f,white,ui.heavy,Paint.Align.CENTER)
        ui.text(c,subtitle,200f,y+84f,13f,soft,ui.regular,Paint.Align.CENTER)
        when{
            g.festival->{
                ui.star(c,148f,y+124f,15f,if(g.won)sun else 0x40ffffff,g.won)
                ui.text(c,"${g.bestStreak} in a row",214f,y+138f,32f,white,ui.heavy,Paint.Align.CENTER)
            }
            o!=null->if(titleWon)ui.trophy(c,200f,y+126f,40f,sun)
                else ui.text(c,"${g.points} : ${g.rival}",200f,y+138f,38f,white,ui.heavy,Paint.Align.CENTER)
            g.battle->for(i in 0..2)ui.star(c,154f+i*46f,y+124f,17f,if(i<stars)sun else 0x40ffffff,i<stars)
            g.duel->ui.text(c,"${g.points} : ${g.rival}",200f,y+138f,38f,white,ui.heavy,Paint.Align.CENTER)
            else->ui.text(c,"${ceil(g.time).toInt()} s",200f,y+138f,38f,white,ui.heavy,Paint.Align.CENTER)
        }
        for(i in rows.indices){
            val ry=y+176f+i*28f
            val highlight=i>=plain
            ui.text(c,rows[i].first,64f,ry,14f,if(highlight)sun else soft,if(highlight)ui.bold else ui.regular)
            ui.text(c,rows[i].second,336f,ry,15f,if(highlight)sun else white,ui.bold,Paint.Align.RIGHT)
        }
        var by=y+180f+rows.size*28f
        when{
            o!=null&&titleWon->button(c,52f,by,296f,52f,"Next season",true,{x,yy,color->ui.trophy(c,x,yy,18f,color)}){
                change(TOURNAMENT)
            }
            o!=null&&g.won->button(c,52f,by,296f,52f,"Next match",true,{x,yy,color->ui.play(c,x,yy,16f,color)}){startTournament()}
            o!=null->button(c,52f,by,296f,52f,"Try again",true,{x,yy,color->ui.restart(c,x,yy,18f,color)}){restart()}
            g.festival->button(c,52f,by,296f,52f,"Fly again",true,{x,yy,color->ui.restart(c,x,yy,18f,color)}){startFestival()}
            g.battle&&g.won->{
                button(c,52f,by,296f,52f,"Next level",true,{x,yy,color->ui.play(c,x,yy,16f,color)}){startBattle(played+1)}
                by+=62f
                button(c,52f,by,296f,52f,"Replay",false,{x,yy,color->ui.restart(c,x,yy,18f,color)}){startBattle(played)}
            }
            g.battle->button(c,52f,by,296f,52f,"Try again",true,{x,yy,color->ui.restart(c,x,yy,18f,color)}){startBattle(played)}
            g.duel->button(c,52f,by,296f,52f,"New Wi-Fi room",true,{x,yy,color->ui.wifi(c,x,yy,18f,color)}){
                room.open(Kites.get(kiteType).agile,::disconnected)
            }
            else->button(c,52f,by,296f,52f,"Fly again",true,{x,yy,color->ui.restart(c,x,yy,18f,color)}){startGate(course)}
        }
        by+=62f
        button(c,52f,by,296f,52f,"Main menu",false,{x,yy,color->ui.home(c,x,yy,18f,color)}){goHome()}
    }

    // ---- Input ----

    private fun steer(e:MotionEvent,i:Int){
        if(tutorial&&tutorialStep==0){tutorialStep=1;tutorialClock=0f}
        game.targetX=lens.worldX(e.getX(i)/scale-leftPad).coerceIn(30f,370f)
        game.targetY=lens.worldY(e.getY(i)/scale-topPad-44f).coerceIn(127f,548f)
    }

    private fun flightDown(e:MotionEvent,i:Int,id:Int,x:Float,y:Float){
        val h=hitAt(x,y)
        when{
            h!=null&&h.kind==HOLD_PULL->if(!otherPaused){
                spool=id;game.reel=1
                if(tutorial&&tutorialStep==1){tutorialStep=2;tutorialClock=0f}
            }
            h!=null&&h.kind==HOLD_RELEASE->if(!otherPaused){
                spool=id;game.reel=-1
                if(tutorial&&tutorialStep==2){tutorialStep=3;tutorialClock=0f}
            }
            h!=null->h.action()
            otherPaused->Unit
            !multiplayer&&game.duel&&e.pointerCount==2&&spool<0&&drag>=0->{
                pinch=max(1f,hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0)))
                pinchStart=zoom
                reader.cancel()
            }
            drag<0->{
                drag=id
                if(game.gestures)reader.down(x,y,touchSeconds(e.eventTime)) else steer(e,i)
            }
        }
    }

    /** Seconds since the view was made. Kept small so float time stays precise. */
    private val epoch=android.os.SystemClock.uptimeMillis()
    private fun touchSeconds(ms:Long)=(ms-epoch)*1e-3f

    /** Applies a tap, swipe or press from the sky to the kite's nose. */
    private fun gesture(code:Int,strength:Float){
        val g=game
        if(mode!=FLIGHT||otherPaused||!g.nose)return
        when(code){
            GestureReader.TAP,GestureReader.SWIPE_LEFT,GestureReader.SWIPE_RIGHT->{
                val side=when(code){
                    GestureReader.SWIPE_LEFT->-1
                    GestureReader.SWIPE_RIGHT->1
                    else->if(reader.startX<lens.x(g.x))-1 else 1
                }
                g.turn(side,code!=GestureReader.TAP)
                if(tutorial&&tutorialStep==0){tutorialStep=1;tutorialClock=0f}
            }
            GestureReader.SWIPE_DOWN->{
                g.swipePull(strength)
                if(tutorial&&tutorialStep==1){tutorialStep=2;tutorialClock=0f}
            }
            GestureReader.SWIPE_UP->{
                g.swipeGive(strength)
                if(tutorial&&tutorialStep==2){tutorialStep=3;tutorialClock=0f}
            }
            GestureReader.HOLD->g.yank()
        }
    }

    override fun onTouchEvent(e:MotionEvent):Boolean{
        val i=e.actionIndex;val id=e.getPointerId(i)
        val x=e.getX(i)/scale-leftPad;val y=e.getY(i)/scale-topPad
        when(e.actionMasked){
            MotionEvent.ACTION_CANCEL->{drag=-1;spool=-1;game.reel=0;pinch=0f;pressed=null;pressedPointer=-1;reader.cancel()}
            MotionEvent.ACTION_MOVE->if(mode==FLIGHT){
                val j=if(drag>=0)e.findPointerIndex(drag) else -1
                if(pinch>0&&e.pointerCount==2){
                    val d=hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0))
                    zoomTarget=(pinchStart*d/pinch).coerceIn(.85f,1.26f)
                }else if(j>=0){
                    if(game.gestures){
                        val moved=reader.move(e.getX(j)/scale-leftPad,e.getY(j)/scale-topPad,touchSeconds(e.eventTime))
                        if(moved!=GestureReader.NONE)gesture(moved,reader.strength)
                    }else steer(e,j)
                }
            }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_POINTER_UP->{
                if(mode==FLIGHT){
                    if(pinch>0){pinch=0f;drag=-1}
                    if(id==drag){
                        if(game.gestures){
                            val lifted=reader.up(x,y,touchSeconds(e.eventTime))
                            if(lifted!=GestureReader.NONE)gesture(lifted,reader.strength)
                        }
                        drag=-1
                    }
                    if(id==spool){spool=-1;game.reel=0}
                }else if(id==pressedPointer){
                    val target=hitAt(x,y)
                    val label=pressed
                    pressed=null;pressedPointer=-1
                    if(target!=null&&target.label==label){audio.play(KiteSynth.TAP);target.action()}
                }
            }
            MotionEvent.ACTION_DOWN,MotionEvent.ACTION_POINTER_DOWN->{
                if(mode==FLIGHT)flightDown(e,i,id,x,y)
                else if(pressedPointer<0){
                    val target=hitAt(x,y)
                    if(target!=null){pressed=target.label;pressedPointer=id}
                }
            }
        }
        invalidate()
        return true
    }

    // ---- Accessibility: expose the drawn buttons to TalkBack ----

    override fun dispatchHoverEvent(event:MotionEvent)=access.dispatchHoverEvent(event)||super.dispatchHoverEvent(event)
    override fun dispatchKeyEvent(event:KeyEvent)=access.dispatchKeyEvent(event)||super.dispatchKeyEvent(event)
    override fun onFocusChanged(gain:Boolean,direction:Int,previous:Rect?){
        super.onFocusChanged(gain,direction,previous)
        access.onFocusChanged(gain,direction,previous)
    }

    private inner class Access:ExploreByTouchHelper(this@Sky){
        override fun getVirtualViewAt(x:Float,y:Float):Int{
            val vx=x/scale-leftPad;val vy=y/scale-topPad
            for(i in hits.indices.reversed())if(hits[i].contains(vx,vy))return i
            return HOST_ID
        }
        override fun getVisibleVirtualViews(ids:MutableList<Int>){for(i in hits.indices)ids.add(i)}
        @Suppress("DEPRECATION")
        override fun onPopulateNodeForVirtualView(id:Int,node:AccessibilityNodeInfoCompat){
            val h=hits.getOrNull(id)
            if(h==null){node.contentDescription="";node.setBoundsInParent(Rect(0,0,1,1));return}
            node.contentDescription=h.label
            node.className="android.widget.Button"
            node.isClickable=true
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
            node.setBoundsInParent(Rect(((h.left+leftPad)*scale).toInt(),((h.top+topPad)*scale).toInt(),
                ((h.right+leftPad)*scale).toInt(),((h.bottom+topPad)*scale).toInt()))
        }
        override fun onPerformActionForVirtualView(id:Int,action:Int,arguments:Bundle?):Boolean{
            if(action!=AccessibilityNodeInfoCompat.ACTION_CLICK)return false
            val h=hits.getOrNull(id)?:return false
            when(h.kind){
                HOLD_PULL,HOLD_RELEASE->{
                    game.reel=if(h.kind==HOLD_PULL)1 else -1
                    postDelayed({if(spool<0)game.reel=0},600)
                }
                else->{audio.play(KiteSynth.TAP);h.action()}
            }
            invalidate()
            return true
        }
    }
}
