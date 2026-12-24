package com.lazypie

import android.app.Activity
import android.app.AlertDialog
import android.opengl.GLSurfaceView
import android.widget.FrameLayout
import android.content.Intent
import android.os.Bundle
import android.graphics.*
import android.view.*
import android.content.Context
import com.facebook.react.bridge.*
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

class KiteActivity:Activity(){
    private lateinit var sky:Sky
    private lateinit var surface:GLSurfaceView
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val renderer=Rooftop(this)
        surface=GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8,8,8,0,16,0)
            setRenderer(renderer)
            renderMode=GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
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
    override fun onPause(){sky.pauseGame();surface.onPause();super.onPause()}
    override fun onDestroy(){sky.dispose();super.onDestroy()}
    override fun onResume(){super.onResume();surface.onResume();sky.invalidate()}
    @Deprecated("Handle game navigation")
    override fun onBackPressed(){sky.back()}
}

private class Sky(val host:Activity,val surface:GLSurfaceView,val rooftop:Rooftop):View(host){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path()
    private val bounds=RectF()
    private val ink=0xff192940.toInt()
    private val white=0xfffffaf0.toInt()
    private val coral=0xffff6446.toInt()
    private val teal=0xff006f76.toInt()
    private val sun=0xffffda80.toInt()
    private val bold=Typeface.create("sans-serif-medium",Typeface.BOLD)
    private val regular=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    private val hand=BitmapFactory.decodeResource(resources,R.drawable.hand)
    private var lens=Viewport()
    private var zoom=1f
    private var zoomTarget=1f
    private var pan=0f
    private var tilt=0f
    private var grip=0f
    private var pinch=0f
    private var pinchStart=1f
    private var scale=1f
    private var top=0f
    private var leftPad=0f
    private var last=0L
    private var accumulator=0f
    private var agile=false
    private var hard=false
    private var evening=false
    private var mode=0 // hangar, flight, pause, result
    private var game=Flight(false,false)
    private var drag=-1
    private var spool=-1
    private val prefs=host.getSharedPreferences("windward",Context.MODE_PRIVATE)
    private var best=0
    private val motion=Tilt(host)
    private var skin=prefs.getInt("skin",0)
    private var feedback=prefs.getBoolean("feedback",true)
    private var speed=prefs.getInt("speed",1)
    private val gains=floatArrayOf(.65f,1f,1.4f)
    private val speedNames=arrayOf("Gentle","Normal","Fast")
    private val colors=arrayOf("Original","Jade","Berry","Cobalt")
    private var high=false
    private var lastPulse=0L
    private fun customize(){
        val items=arrayOf("Sail color · "+colors[skin],"Tilt speed · "+speedNames[speed],
            "Vibration · "+if(feedback)"On" else "Off")
        AlertDialog.Builder(host).setTitle("Customize flight").setItems(items){_,choice->
            when(choice){
                0->AlertDialog.Builder(host).setTitle("Sail color").setSingleChoiceItems(colors,skin){d,i->
                    skin=i;prefs.edit().putInt("skin",i).apply();invalidate();d.dismiss()
                }.show()
                1->AlertDialog.Builder(host).setTitle("Tilt speed").setSingleChoiceItems(speedNames,speed){d,i->
                    speed=i;prefs.edit().putInt("speed",i).apply();d.dismiss()
                }.show()
                else->{feedback=!feedback;prefs.edit().putBoolean("feedback",feedback).apply();customize()}
            }
        }.setNegativeButton("Done",null).show()
    }
    private fun pulse(g:Flight,scored:Boolean){
        val rising=!high && g.tension>.83f
        if(g.tension<.60f)high=false else if(rising)high=true
        val now=android.os.SystemClock.elapsedRealtime()
        if(feedback && !otherPaused && (scored || rising && now-lastPulse>900)){
            performHapticFeedback(if(scored)HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK)
            lastPulse=now
        }
    }
    private var gyro=motion.available && prefs.getBoolean("tilt",false)
    private var match:LocalMatch?=null
    private var multiplayer=false
    private var otherPaused=false
    private var cuts=0
    private val room=WifiRoom(host){session->
        match=session
        start(true)
    }
    private fun disconnected(session:LocalMatch,reason:String){
        if(match!==session || game.over)return
        change(0)
        android.widget.Toast.makeText(host,reason,android.widget.Toast.LENGTH_LONG).show()
    }
    fun dispose(){room.cancel();match?.close();match=null;motion.enable(false)}
    private fun syncPad(){
        match?.pad=Pad(game.targetX,game.targetY,game.reel,cuts,agile,mode==2)
    }
    private fun networkFrame(g:Flight,session:LocalMatch){
        syncPad()
        val snapshot=session.latest ?: return
        otherPaused=snapshot.paused
        val me=if(session.hosting)snapshot.a else snapshot.b
        val them=if(session.hosting)snapshot.b else snapshot.a
        if(me.score!=g.points || them.score!=g.rival){
            g.message=if(me.score>g.points)"You cut their line!" else "Your friend scored"
            g.flash=1.1f
            g.targetX=124f;g.targetY=300f
        }
        g.x=me.x;g.y=me.y;g.vx=me.vx;g.distance=me.distance
        g.tension=me.tension;g.cooldown=me.cooldown
        g.rx=400f-them.x;g.ry=them.y
        g.time=snapshot.time;g.wind=snapshot.wind
        g.points=me.score;g.rival=them.score
        g.anchorX=150f;g.anchorY=636f;g.rivalAnchorY=636f
    }
    private val labels=Array(1000){it.toString()}
    init { isFocusable=true;contentDescription="Windward kite flying. Drag to steer, pull or release to change height." }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        scale=min(w/400f,h/800f);top=(h/scale-800f)/2;leftPad=(w/scale-400f)/2
    }
    fun back(){when(mode){0->host.finish();1->pauseGame();else->change(0)}}
    fun pauseGame(){room.cancel();if(mode==1)change(2)}
    private fun change(m:Int){
        mode=m;drag=-1;spool=-1;game.reel=0;pinch=0f;last=0
        if(m==0 || m==3){match?.close();match=null}
        if(m==0)multiplayer=false
        if(m==1 && gyro){
            if(!motion.enable(true)){
                gyro=false
                android.widget.Toast.makeText(host,"Motion unavailable. Drag to steer.",android.widget.Toast.LENGTH_SHORT).show()
            }
        }else motion.enable(false)
        syncPad()
        invalidate()
    }
    private fun start(duel:Boolean){
        high=false;motion.sensitivity=gains[speed]
        multiplayer=match!=null;otherPaused=false;cuts=0
        game=Flight(duel,agile,if(hard)2 else 1,multiplayer)
        best=prefs.getInt(if(duel)"duel" else "gates",0)
        pan=0f;tilt=0f;zoom=1f;zoomTarget=1f;grip=0f
        change(1)
    }
    private fun box(c:Canvas,x:Float,y:Float,w:Float,h:Float,r:Float,color:Int){
        paint.color=color;paint.style=Paint.Style.FILL
        bounds.set(x,y,x+w,y+h);c.drawRoundRect(bounds,r,r,paint)
    }
    private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int=white,strong:Boolean=false){
        paint.style=Paint.Style.FILL;paint.color=color;paint.textSize=size;paint.textAlign=Paint.Align.CENTER
        paint.typeface=if(strong)bold else regular
        c.drawText(s,x,y,paint)
    }
    private fun button(c:Canvas,x:Float,y:Float,w:Float,s:String,bg:Int=white,fg:Int=ink){
        box(c,x,y,w,50f,17f,bg);text(c,s,x+w/2,y+31,16f,fg,true)
    }
    private fun tether(c:Canvas,ax:Float,ay:Float,x:Float,y:Float,color:Int,bend:Float){
        path.reset()
        path.moveTo(ax,ay)
        path.quadTo((ax+x)*.5f+bend,(ay+y)*.5f+abs(bend),x,y)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=2.15f
        paint.color=0x93061629.toInt()
        c.drawPath(path,paint)
        paint.color=color
        paint.strokeWidth=1.06f
        c.drawPath(path,paint)
        paint.style=Paint.Style.FILL
    }

    private fun renderScene(c:Canvas,g:Flight){
        val preview=mode==0
        lens=if(preview)Viewport(width/scale,height/scale)
             else Viewport(width/scale,height/scale,pan,tilt,zoom)
        val l=lens
        rooftop.frame=if(preview)AirFrame(l,dusk=evening,dart=agile,skin=skin)
            else AirFrame(l,g.time,evening,agile,g.x,g.y,
                (-g.vx*.0018f+g.wind*.006f).coerceIn(-.78f,.78f),
                g.distance,g.duel,g.rx,g.ry,g.loose>0,!g.duel,g.ringX,g.ringY,skin)
        surface.requestRender()
        if(preview){
            tether(c,158f,350f,200f,235f,white,3f)
            return
        }
        val crossed=g.duel&&g.crossing
        if(g.duel && g.loose<=0)
            tether(c,l.x(g.anchorX+100),l.y(g.rivalAnchorY),l.x(g.rx),l.y(g.ry),0xffffaa94.toInt(),0f)
        val hx=l.x(g.anchorX)
        val hy=l.y(g.anchorY)
        tether(c,hx,hy,l.x(g.x),l.y(g.y),if(crossed)sun else white,
            if(g.duel)0f else (1-g.tension)*g.wind*.36f)
        tether(c,hx,hy,hx-28,820+top,white,6f)
        paint.color=Color.WHITE
        paint.isFilterBitmap=true
        val armWidth=max(230f,425+leftPad-hx)
        bounds.set(hx-6,hy-armWidth*.103f,hx-6+armWidth,hy+armWidth*.564f)
        c.drawBitmap(hand,null,bounds,paint)
    }
    override fun onDraw(c:Canvas){
        val g=game
        if(mode==1){
            val before=g.points+g.rival
            val now=System.nanoTime()
            if(last!=0L)accumulator+=min(.05f,(now-last)*1e-9f)
            last=now
            while(accumulator>=1f/120){
                if(gyro && drag<0 && pinch==0f && !otherPaused)motion.steer(g,1f/120)
                if(!multiplayer)g.tick(1f/120)
                else if(!otherPaused){
                    g.targetY=(g.targetY+g.reel*183f/120).coerceIn(132f,556f)
                    g.flash=max(0f,g.flash-1f/120)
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
                accumulator-=1f/120
            }
            match?.let{networkFrame(g,it)}
            pulse(g,before!=g.points+g.rival)
            if(g.over){
                val score=if(g.duel) g.points*100+g.caught*50 else ceil(g.time).toInt()
                if(!multiplayer && (best==0||if(g.duel)score>best else score<best)){
                    best=score;prefs.edit().putInt(if(g.duel)"duel" else "gates",score).apply()
                }
                change(3)
            }
        }
        c.scale(scale,scale);c.translate(leftPad,top)
        renderScene(c,g)
        if(mode==0){
            paint.setShadowLayer(10f,0f,3f,0x66163251)
            text(c,"D E L H I    /    R O O F T O P S",200f,60f,12f)
            text(c,"Windward",200f,125f,49f,white,true)
            paint.clearShadowLayer()
            box(c,16f,323f,368f,457f,29f,ink)
            text(c,"Your kite",108f,370f,21f,white,true)
            button(c,206f,339f,160f,"Customize",0xff324666.toInt(),white)
            button(c,34f,401f,160f,"Delta · steady",if(!agile)mint else white)
            button(c,206f,401f,160f,"Dart · agile",if(agile)mint else white)
            button(c,34f,462f,160f,if(evening)"Dusk" else "Daylight",sun)
            button(c,206f,462f,160f,if(hard)"Rival · expert" else "Rival · easy",sun)
            button(c,34f,520f,160f,if(!motion.available)"Touch only" else if(gyro)"Tilt · on" else "Tilt · off",if(gyro)mint else white)
            button(c,206f,520f,160f,"Wi-Fi duel",mint)
            text(c,if(gyro)"Hold steady at launch. Center resets tilt." else "Drag to steer. Tap Cut when lines cross.",200f,591f,13f)
            button(c,34f,603f,332f,"Gate run   /   Fly through 8 rings",white)
            button(c,34f,663f,332f,"Sky duel   /   First to 3 cuts",mint)
            text(c,"‹   Back to games",200f,748f,15f)
            return
        }
        val dark=0xdc101e32.toInt()
        box(c,16f,26f,143f,42f,21f,dark)
        text(c,if(g.duel)"YOU  "+labels[g.points]+"   :   "+labels[g.rival]+(if(multiplayer)"  P2" else "  CPU") else "GATES    "+labels[g.points]+" / 8",87f,52f,14f,white,true)
        button(c,330f,22f,52f,"Ⅱ",dark,white)
        if(gyro&&mode==1)button(c,168f,22f,94f,"Center",dark,mint)
        val ready=!otherPaused&&g.duel&&g.crossing&&g.cooldown<=0
        if(otherPaused||g.flash>0||ready||g.time<4){
            box(c,50f,540f,300f,38f,19f,dark)
            text(c,if(otherPaused)"Waiting for your friend to resume" else if(ready)"Lines crossed   ·   Cut now!" else if(g.flash>0)g.message else if(g.duel)"Move right to cross the coral line" else "Drag toward the gold ring",200f,564f,15f,white,true)
        }
        if(!multiplayer&&g.duel&&g.crossing){
            val fraction=(g.contact/(if(hard).85f else 1.65f)).coerceIn(0f,1f)
            box(c,70f,574f,260f*fraction,4f,2f,coral)
        }
        box(c,16f,707f,368f,79f,26f,dark)
        text(c,if(g.wind<0)"←  Wind" else "Wind  →",67f,727f,12f,mint)
        box(c,105f,719f,250f,4f,2f,0x44ffffff)
        box(c,105f,719f,250*g.tension,4f,2f,if(g.tension>.83f)coral else mint)
        text(c,"↓  Pull",76f,761f,17f,if(g.reel==1)sun else white,true)
        text(c,"↑  Release",193f,761f,17f,if(g.reel== -1)sun else white,true)
        box(c,270f,735f,101f,40f,17f,if(ready)sun else if(g.duel)coral else mint)
        text(c,if(g.duel)"Cut" else labels[ceil(g.time).toInt()%1000]+" s",320f,761f,16f,ink,true)
        if(mode>1){
            box(c,-leftPad,-top,width/scale,height/scale,0f,0x990d1733.toInt())
            box(c,27f,248f,346f,296f,25f,ink)
            text(c,if(mode==2)"Paused" else if(!g.duel)"Course complete" else if(g.won)"Duel won" else "Rival wins",200f,308f,29f,white,true)
            text(c,if(mode==2)"Your flight is on hold" else if(multiplayer)"Wi-Fi duel   ·   "+g.points+" / "+g.rival else if(g.duel)"Score "+(g.points*100+g.caught*50)+"   ·   Best "+best else "Time "+ceil(g.time).toInt()+" s   ·   Best "+best+" s",200f,350f,17f,mint)
            button(c,48f,383f,304f,if(mode==2)"Resume" else if(multiplayer)"New Wi-Fi room" else "Fly again",mint)
            button(c,48f,450f,304f,"Hangar")
        }
        if(mode==1)postInvalidateOnAnimation()
    }
    private val mint=0xff9aebd6.toInt()
    private fun steer(e:MotionEvent,i:Int){
        game.targetX=lens.worldX(e.getX(i)/scale-leftPad).coerceIn(30f,370f)
        game.targetY=lens.worldY(e.getY(i)/scale-top-44f).coerceIn(127f,548f)
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        val i=e.actionIndex;val id=e.getPointerId(i)
        val x=e.getX(i)/scale-leftPad;val y=e.getY(i)/scale-top
        when(e.actionMasked){
            MotionEvent.ACTION_CANCEL->{drag=-1;spool=-1;game.reel=0;pinch=0f}
            MotionEvent.ACTION_MOVE->{
                val j=if(drag>=0)e.findPointerIndex(drag) else -1
                if(pinch>0&&e.pointerCount==2){
                    val d=hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0))
                    zoomTarget=(pinchStart*d/pinch).coerceIn(.85f,1.26f)
                }else if(j>=0&&mode==1)steer(e,j)
            }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_POINTER_UP->{
                if(pinch>0){pinch=0f;drag=-1}
                if(id==drag)drag=-1
                if(id==spool){spool=-1;game.reel=0}
            }
            MotionEvent.ACTION_DOWN,MotionEvent.ACTION_POINTER_DOWN->{
                when(mode){
                    0->if(x in 34f..366f)when{
                        y in 339f..389f&&x>=206f->customize()
                        y in 401f..451f->agile=x>200
                        y in 462f..512f->if(x<200){evening=!evening}else hard=!hard
                        y in 520f..570f->if(x>200)room.open(agile,::disconnected) else if(motion.available){
                            gyro=!gyro;prefs.edit().putBoolean("tilt",gyro).apply()
                        }
                        y in 603f..653f->start(false)
                        y in 663f..713f->start(true)
                        y in 714f..760f->host.finish()
                    }
                    1->when{
                        y<94&&x>315->pauseGame()
                        gyro&&y<94&&x in 163f..267f->motion.center()
                        otherPaused->Unit
                        y in 710f..784f->when{
                            x<138->{spool=id;game.reel=1}
                            x<262->{spool=id;game.reel=-1}
                            else->if(multiplayer){if(game.cooldown<=0)cuts++}else game.pull()
                        }
                        !multiplayer&&game.duel&&e.pointerCount==2&&spool<0&&drag>=0->{
                            pinch=max(1f,hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0)))
                            pinchStart=zoom
                        }
                        y in 95f..684f->{drag=id;steer(e,i)}
                    }
                    else->if(x in 48f..352f)when(y){
                        in 383f..433f->if(mode==2)change(1)else if(multiplayer)room.open(agile,::disconnected)else start(game.duel)
                        in 450f..500f->{pan=0f;tilt=0f;zoom=1f;zoomTarget=1f;grip=0f;change(0)}
                    }
                }
                invalidate()
            }
        }
        return true
    }
}
