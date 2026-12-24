package com.lazypie

import android.app.Activity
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
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        sky=Sky(this)
        setContentView(sky)
        if(android.os.Build.VERSION.SDK_INT>=30){
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
    override fun onPause(){sky.pauseGame();super.onPause()}
    @Deprecated("Handle game navigation")
    override fun onBackPressed(){sky.back()}
}

private class Sky(val host:Activity):View(host){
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
    private val skyPaint=Paint()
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
    private val tails=Array(2){FloatArray(24)}
    private val dayBuildings=intArrayOf(0xff9bb4be.toInt(),0xff7697a9.toInt(),0xff435e7e.toInt())
    private val duskBuildings=intArrayOf(0xffac7180.toInt(),0xff765579.toInt(),0xff403856.toInt())
    private val labels=Array(1000){it.toString()}
    init { isFocusable=true;contentDescription="Windward kite flying. Drag to steer, pull or release to change height." }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        scale=min(w/400f,h/800f);top=(h/scale-800f)/2;leftPad=(w/scale-400f)/2
        gradient()
    }
    private fun gradient(){
        val colors=if(evening) intArrayOf(0xff484a92.toInt(),0xffe78892.toInt(),0xffffcd85.toInt()) else intArrayOf(0xff317bc0.toInt(),0xff8ed8ec.toInt(),0xffffe7b9.toInt())
        skyPaint.shader=LinearGradient(0f,0f,0f,690f,colors,null,Shader.TileMode.CLAMP)
    }
    fun back(){when(mode){0->host.finish();1->pauseGame();else->change(0)}}
    fun pauseGame(){if(mode==1)change(2)}
    private fun change(m:Int){mode=m;drag=-1;spool=-1;game.reel=0;last=0;invalidate()}
    private fun start(duel:Boolean){
        game=Flight(duel,agile,if(hard)2 else 1)
        best=prefs.getInt(if(duel)"duel" else "gates",0)
        tails.forEach{it.fill(0f)}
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
    private fun scene(c:Canvas){
        c.drawRect(-leftPad,-top,400+leftPad,805+top,skyPaint)
        paint.color=0x30fff4c4;c.drawCircle(302f,182f,64f,paint)
        paint.color=0xffffedb0.toInt();c.drawCircle(302f,182f,38f,paint)
        for(i in 0..7){
            val cx=((i*173+game.time*(4+i%3))%610)-110
            val cy=118f+(i*113%400)
            box(c,cx,cy,108f,8f,4f,0x44ffffff)
            box(c,cx+18,cy-9,49f,13f,7f,0x32ffffff)
        }
        for(layer in 0..2){
            val shade=if(evening) duskBuildings[layer] else dayBuildings[layer]
            for(i in (-leftPad/42).toInt()-2..(leftPad/42).toInt()+11){
                val x=i*42f+layer*11-(game.x-200)*.024f*(layer+1)
                val y=570f+layer*49+abs(i*97+layer*11)%70
                box(c,x,y,43f,260f+top,1f,shade)
                box(c,x-2,y,47f,4f,1f,0x33ffffff)
                if(i%3==0)box(c,x+8,y-12,15f,12f,3f,shade)
                if(layer>0)for(j in 0..2)box(c,x+6+j*11,y+13,6f,10f,1f,if(evening)0x88ffe699.toInt() else 0x44506488)
            }
        }
        box(c,-leftPad,686f,400+2*leftPad,120+top,0f,ink)
    }
    private fun kite(c:Canvas,x:Float,y:Float,rot:Float,player:Boolean,size:Float){
        val color=if(player)if(agile)0xff683cab.toInt() else teal else coral
        val tail=tails[if(player)0 else 1]
        val angle=rot*PI.toFloat()/180f
        var px=x-sin(angle)*27*size;var py=y+cos(angle)*27*size
        paint.strokeCap=Paint.Cap.ROUND
        for(i in 0..11){
            val j=i*2
            val tx=px+sin(game.time*4-i*.55f)*2.1f+game.wind*.055f
            val ty=py+5*size
            if(tail[j+1]==0f){tail[j]=tx;tail[j+1]=ty}
            if(mode==1){
                tail[j]+=(tx-tail[j])*.54f;tail[j+1]+=(ty-tail[j+1])*.54f
            }
            paint.color=if(i%4==0)sun else color;paint.strokeWidth=if(i%4==0)5f else 2.4f
            c.drawLine(px,py,tail[j],tail[j+1],paint)
            px=tail[j];py=tail[j+1]
        }
        c.save();c.translate(x,y);c.rotate(rot);c.scale(size,size)
        val w=if(player&&agile)18f else 24f
        path.reset();path.moveTo(0f,-25f);path.lineTo(w,-3f);path.lineTo(0f,29f);path.lineTo(-w,-3f);path.close()
        paint.style=Paint.Style.FILL;paint.color=color;c.drawPath(path,paint)
        paint.style=Paint.Style.STROKE;paint.strokeWidth=1.6f;paint.color=white;c.drawPath(path,paint)
        paint.style=Paint.Style.FILL
        path.reset();path.moveTo(-w,-3f);path.lineTo(0f,-25f);path.lineTo(0f,-3f);path.close()
        path.moveTo(0f,-3f);path.lineTo(w,-3f);path.lineTo(0f,29f);path.close()
        paint.color=if(player)sun else white;c.drawPath(path,paint)
        paint.color=ink;paint.strokeWidth=1f;c.drawLine(0f,-25f,0f,29f,paint)
        path.reset();path.moveTo(-w,-3f);path.quadTo(0f,-15f,w,-3f);paint.style=Paint.Style.STROKE;c.drawPath(path,paint)
        paint.style=Paint.Style.FILL;c.restore()
    }
    private fun string(c:Canvas,ax:Float,x:Float,y:Float,color:Int){
        path.reset();path.moveTo(ax,686f);path.quadTo((ax+x)*.5f+game.wind*.12f,(686+y)*.5f+10f,x,y)
        paint.style=Paint.Style.STROKE;paint.color=color;paint.strokeWidth=1.6f;c.drawPath(path,paint);paint.style=Paint.Style.FILL
    }
    override fun onDraw(c:Canvas){
        val g=game
        if(mode==1){
            val now=System.nanoTime()
            if(last!=0L)accumulator+=min(.05f,(now-last)*1e-9f)
            last=now
            while(accumulator>=1f/120){g.tick(1f/120);accumulator-=1f/120}
            if(g.over){
                val score=if(g.duel) g.points*100+g.caught*50 else ceil(g.time).toInt()
                if(best==0||if(g.duel)score>best else score<best){
                    best=score;prefs.edit().putInt(if(g.duel)"duel" else "gates",score).apply()
                }
                change(3)
            }
        }
        c.scale(scale,scale);c.translate(leftPad,top)
        scene(c)
        if(mode==0){
            tails[0].fill(0f)
            text(c,"L A Z Y P I E    /    F L I G H T",200f,60f,12f)
            text(c,"Windward",200f,125f,49f,white,true)
            string(c,160f,148f,236f,ink);kite(c,148f,236f,-16f,true,2.45f)
            box(c,16f,342f,368f,416f,29f,ink)
            text(c,"Choose your kite",200f,382f,21f,white,true)
            button(c,34f,401f,160f,"Delta · steady",if(!agile)mint else white)
            button(c,206f,401f,160f,"Dart · agile",if(agile)mint else white)
            button(c,34f,462f,160f,if(evening)"Dusk" else "Daylight",sun)
            button(c,206f,462f,160f,if(hard)"Rival · expert" else "Rival · easy",sun)
            text(c,"Drag to steer. Pull lowers, release climbs.",200f,548f,15f)
            text(c,"In a duel, tap Cut when the lines cross.",200f,571f,15f)
            button(c,34f,595f,332f,"Gate run   /   Fly through 8 rings",white)
            button(c,34f,657f,332f,"Sky duel   /   First to 3 cuts",mint)
            text(c,"‹   Back to games",200f,737f,15f)
            return
        }
        if(g.duel){
            if(g.loose<=0)string(c,252f,g.rx,g.ry,ink)
            kite(c,g.rx,g.ry,if(g.loose>0)g.time*115 else -12f*cos(g.time),false,1f)
        }else{
            paint.color=white;paint.style=Paint.Style.STROKE;paint.strokeWidth=5f;c.drawCircle(g.ringX,g.ringY,30f,paint)
            paint.style=Paint.Style.FILL;text(c,labels[min(8,g.points+1)],g.ringX,g.ringY+6,18f,ink,true)
        }
        string(c,152f,g.x,g.y,if(g.crossing&&g.duel)sun else ink)
        kite(c,g.x,g.y,(g.vx*.09f+g.wind*.21f).coerceIn(-38f,38f),true,1.2f)
        box(c,14f,29f,302f,53f,18f,ink)
        text(c,if(g.duel)"YOU  "+labels[g.points]+"   /   "+labels[g.rival]+"  RIVAL" else "GATES  "+labels[g.points]+" / 8",95f,61f,15f,white,true)
        text(c,if(g.wind<0)"← "+labels[abs(g.wind).toInt()]+" wind" else "wind "+labels[g.wind.toInt()]+" →",249f,61f,14f,mint)
        button(c,327f,30f,58f,"II")
        box(c,29f,700f,342f,5f,2f,0x44ffffff)
        box(c,29f,700f,342*g.tension,5f,2f,if(g.tension>.83f)coral else mint)
        val ready=g.duel&&g.crossing&&g.cooldown<=0
        if(g.flash>0||ready||g.time<4){
            box(c,42f,621f,316f,41f,18f,ink)
            text(c,if(ready)"Lines crossed   ·   Cut now!" else if(g.flash>0)g.message else if(g.duel)"Move right to cross the rival line" else "Drag toward the white ring",200f,648f,16f,white,true)
        }
        if(g.duel&&g.crossing&&g.loose<=0){
            val fraction=(g.contact/(if(hard).85f else 1.65f)).coerceIn(0f,1f)
            box(c,56f,657f,288f*fraction,5f,2f,coral)
        }
        button(c,18f,721f,114f,"Pull",if(g.reel==1)mint else white)
        button(c,143f,721f,114f,"Release",if(g.reel== -1)mint else white)
        button(c,268f,721f,114f,if(g.duel)"Cut" else labels[g.time.toInt()%1000]+" s",if(ready)sun else if(g.duel)coral else mint)
        if(mode>1){
            box(c,-leftPad,-top,width/scale,height/scale,0f,0x990d1733.toInt())
            box(c,27f,248f,346f,296f,25f,ink)
            text(c,if(mode==2)"Paused" else if(!g.duel)"Course complete" else if(g.won)"Duel won" else "Rival wins",200f,308f,29f,white,true)
            text(c,if(mode==2)"Your flight is on hold" else if(g.duel)"Score "+(g.points*100+g.caught*50)+"   ·   Best "+best else "Time "+ceil(g.time).toInt()+" s   ·   Best "+best+" s",200f,350f,17f,mint)
            button(c,48f,383f,304f,if(mode==2)"Resume" else "Fly again",mint)
            button(c,48f,450f,304f,"Hangar")
        }
        if(mode==1)postInvalidateOnAnimation()
    }
    private val mint=0xff9aebd6.toInt()
    private fun steer(e:MotionEvent,i:Int){
        game.targetX=(e.getX(i)/scale-leftPad).coerceIn(30f,370f)
        game.targetY=(e.getY(i)/scale-top-44f).coerceIn(127f,548f)
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        val i=e.actionIndex;val id=e.getPointerId(i)
        val x=e.getX(i)/scale-leftPad;val y=e.getY(i)/scale-top
        when(e.actionMasked){
            MotionEvent.ACTION_CANCEL->{drag=-1;spool=-1;game.reel=0}
            MotionEvent.ACTION_MOVE->{val j=if(drag>=0)e.findPointerIndex(drag) else -1;if(j>=0&&mode==1)steer(e,j)}
            MotionEvent.ACTION_UP,MotionEvent.ACTION_POINTER_UP->{
                if(id==drag)drag=-1
                if(id==spool){spool=-1;game.reel=0}
            }
            MotionEvent.ACTION_DOWN,MotionEvent.ACTION_POINTER_DOWN->{
                when(mode){
                    0->if(x in 34f..366f)when{
                        y in 401f..451f->agile=x>200
                        y in 462f..512f->if(x<200){evening=!evening;gradient()}else hard=!hard
                        y in 595f..645f->start(false)
                        y in 657f..707f->start(true)
                        y in 710f..760f->host.finish()
                    }
                    1->when{
                        y<94&&x>315->pauseGame()
                        y in 710f..784f->when{
                            x<138->{spool=id;game.reel=1}
                            x<262->{spool=id;game.reel=-1}
                            else->game.pull()
                        }
                        y in 95f..684f->{drag=id;steer(e,i)}
                    }
                    else->if(x in 48f..352f)when(y){
                        in 383f..433f->if(mode==2)change(1)else start(game.duel)
                        in 450f..500f->{tails.forEach{it.fill(0f)};change(0)}
                    }
                }
                invalidate()
            }
        }
        return true
    }
}
