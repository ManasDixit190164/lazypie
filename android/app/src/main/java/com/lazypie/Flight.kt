package com.lazypie

import kotlin.math.*

// Coordinates in a 400 x 800 airspace. Advance in 1/120 s steps.
class Flight(val duel:Boolean, val agile:Boolean, val level:Int = 1, val human:Boolean = false) {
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
    val over get()=if(duel) points>=3 || rival>=3 else points>=8
    val won get()=points>rival
    val crossing get():Boolean {
        if(loose>0f)return false
        val dx=x-anchorX
        val dy=y-anchorY
        val ex=rx-(anchorX+100)
        val ey=ry-rivalAnchorY
        val det=dx*ey-dy*ex
        if(abs(det)<.001f)return false
        val a=(100f*ey-(rivalAnchorY-anchorY)*ex)/det
        val b=(100f*dy-(rivalAnchorY-anchorY)*dx)/det
        return a in 0f..1f && b in 0f..1f
    }
    private fun announce(text:String){message=text;flash=1.35f}
    fun pull(){
        if(over||cooldown>0f||loose>0f||!duel)return
        cooldown=.65f
        vy+=82f
        if(crossing){
            points++;contact=0f;loose=3.6f
            announce(if(points<3)"Cut!  Catch the coral kite" else "Clean cut")
        }else announce("Wait for the lines to cross")
    }
    private fun respawn(){
        rx=315f;ry=232f;loose=0f;contact=0f
    }
    fun tick(dt:Float){
        if(over)return
        time+=dt
        cooldown=max(0f,cooldown-dt);flash=max(0f,flash-dt)
        wind=sin(time*1.22f)*23f+sin(time*2.91f+1f)*11f+9f
        // The line shortens when hauling in. Letting it out allows the sail to recede.
        distance=(distance+dt*(-reel*110f+wind*.12f)).coerceIn(345f,620f)
        targetY=(targetY+reel*dt*183f).coerceIn(132f,556f)
        val response=if(agile) 30f else 19f
        vx+=((targetX-x)*response+wind*3f-vx*7.2f)*dt
        vy+=((targetY-y)*18f-abs(wind)*2f-vy*6.9f)*dt
        x=(x+vx*dt).coerceIn(28f,372f)
        y=(y+vy*dt).coerceIn(120f,566f)
        tension=(.18f+abs(wind)/120f+hypot(vx,vy)/630f+max(0,reel)*.2f).coerceAtMost(1f)
        if(human)return
        if(!duel){
            if(hypot(x-ringX,y-ringY)<27f){
                points++;announce("Gate $points / 8")
                ringX=if(ringX>200) 66f+points*9 else 340f-points*6
                ringY=166f+(points*151%330)
            }
        }else if(loose>0f){
            loose-=dt;ry+=82f*dt;rx=(rx+dt*(wind-21f)).coerceIn(30f,370f)
            if(hypot(x-rx,y-ry)<39f){
                caught++;announce("Caught!  +50");respawn()
            }else if(loose<=0f||ry>608f)respawn()
        }else{
            val pace=if(level==2)1.45f else 1f
            rx+=(218f+sin(time*pace+1f)*123f-rx)*dt*2.4f
            ry+=(309f+sin(time*1.49f)*132f-ry)*dt*2.2f
            contact=if(crossing) contact+dt else max(0f,contact-dt*2)
            if(contact>=(if(level==2).85f else 1.65f)){
                rival++;announce("Rival cut your line");respawn()
                x=92f;y=336f;targetX=x;targetY=y;vx=0f;vy=0f
            }
        }
    }
}
