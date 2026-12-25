package com.lazypie

import android.graphics.*
import java.util.IdentityHashMap
import kotlin.math.*

/** Vector drawing helpers for Windward's canvas screens, in the 400 x 800 design space. */
internal class Draw(private val paint:Paint){
    private val path=Path()
    private val rect=RectF()
    private val matrix=Matrix()
    private val gradients=IdentityHashMap<IntArray,LinearGradient>()
    val heavy:Typeface=Typeface.create("sans-serif-black",Typeface.NORMAL)
    val bold:Typeface=Typeface.create("sans-serif-medium",Typeface.BOLD)
    val medium:Typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    val regular:Typeface=Typeface.create("sans-serif",Typeface.NORMAL)

    private fun fill(color:Int){
        paint.shader=null;paint.style=Paint.Style.FILL;paint.color=color
    }
    private fun line(color:Int,width:Float){
        paint.shader=null;paint.style=Paint.Style.STROKE;paint.color=color
        paint.strokeWidth=width;paint.strokeCap=Paint.Cap.ROUND;paint.strokeJoin=Paint.Join.ROUND
    }
    private fun done(){
        paint.style=Paint.Style.FILL;paint.shader=null;paint.strokeCap=Paint.Cap.BUTT
        paint.strokeJoin=Paint.Join.MITER;paint.clearShadowLayer()
    }

    fun round(c:Canvas,x:Float,y:Float,w:Float,h:Float,r:Float,color:Int){
        fill(color);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,r,r,paint)
    }
    fun outline(c:Canvas,x:Float,y:Float,w:Float,h:Float,r:Float,color:Int,width:Float=1f){
        line(color,width);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,r,r,paint);done()
    }
    /** Rounded rectangle filled with a diagonal gradient. [colors] must be a stable constant. */
    fun gradient(c:Canvas,x:Float,y:Float,w:Float,h:Float,r:Float,colors:IntArray){
        val shader=gradients.getOrPut(colors){
            LinearGradient(0f,0f,1f,.45f,colors,null,Shader.TileMode.CLAMP)
        }
        matrix.reset();matrix.setScale(w,h);matrix.postTranslate(x,y)
        shader.setLocalMatrix(matrix)
        paint.style=Paint.Style.FILL;paint.shader=shader;paint.color=Color.WHITE
        rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,r,r,paint)
        paint.shader=null
    }
    /** Panel with rounded top corners only, as used by bottom sheets. */
    fun sheet(c:Canvas,x:Float,y:Float,w:Float,h:Float,r:Float,color:Int){
        fill(color)
        path.reset();rect.set(x,y,x+w,y+h)
        path.addRoundRect(rect,floatArrayOf(r,r,r,r,0f,0f,0f,0f),Path.Direction.CW)
        c.drawPath(path,paint)
    }
    fun vertical(c:Canvas,x:Float,y:Float,w:Float,h:Float,top:Int,bottom:Int){
        paint.shader=LinearGradient(0f,y,0f,y+h,top,bottom,Shader.TileMode.CLAMP)
        paint.style=Paint.Style.FILL
        c.drawRect(x,y,x+w,y+h,paint)
        paint.shader=null
    }
    fun circle(c:Canvas,cx:Float,cy:Float,r:Float,color:Int){fill(color);c.drawCircle(cx,cy,r,paint)}
    fun ring(c:Canvas,cx:Float,cy:Float,r:Float,width:Float,color:Int){
        line(color,width);c.drawCircle(cx,cy,r,paint);done()
    }
    fun arc(c:Canvas,cx:Float,cy:Float,r:Float,width:Float,color:Int,fraction:Float){
        line(color,width);rect.set(cx-r,cy-r,cx+r,cy+r)
        c.drawArc(rect,-90f,360f*fraction.coerceIn(0f,1f),false,paint);done()
    }
    fun shadow(blur:Float,dy:Float,color:Int){paint.setShadowLayer(blur,0f,dy,color)}
    fun noShadow(){paint.clearShadowLayer()}

    fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int,face:Typeface=medium,
             align:Paint.Align=Paint.Align.LEFT,spacing:Float=0f){
        paint.shader=null;paint.style=Paint.Style.FILL;paint.color=color
        paint.textSize=size;paint.typeface=face;paint.textAlign=align;paint.letterSpacing=spacing
        c.drawText(s,x,y,paint)
        paint.letterSpacing=0f
    }
    fun measure(s:String,size:Float,face:Typeface=medium,spacing:Float=0f):Float{
        paint.textSize=size;paint.typeface=face;paint.letterSpacing=spacing
        val w=paint.measureText(s);paint.letterSpacing=0f
        return w
    }
    /** Draws word-wrapped text. Returns the baseline of the last line. */
    fun wrap(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int,maxWidth:Float,
             lineHeight:Float=size*1.38f,face:Typeface=regular,align:Paint.Align=Paint.Align.LEFT):Float{
        var lineStart=0;var baseline=y;var lastBreak=-1;var i=0
        paint.textSize=size;paint.typeface=face
        while(i<=s.length){
            if(i==s.length||s[i]==' '){
                if(paint.measureText(s,lineStart,i)>maxWidth&&lastBreak>lineStart){
                    text(c,s.substring(lineStart,lastBreak),x,baseline,size,color,face,align)
                    baseline+=lineHeight;lineStart=lastBreak+1
                    paint.textSize=size;paint.typeface=face
                }
                lastBreak=i
            }
            i++
        }
        if(lineStart<s.length)text(c,s.substring(lineStart),x,baseline,size,color,face,align)
        return baseline
    }

    // Icons. Each is centered on (cx, cy) and roughly [size] wide.
    fun chevron(c:Canvas,cx:Float,cy:Float,size:Float,color:Int,left:Boolean){
        val d=size*.5f;val s=if(left)1f else -1f
        line(color,size*.17f)
        path.reset();path.moveTo(cx+d*.45f*s,cy-d);path.lineTo(cx-d*.45f*s,cy);path.lineTo(cx+d*.45f*s,cy+d)
        c.drawPath(path,paint);done()
    }
    fun sliders(c:Canvas,cx:Float,cy:Float,color:Int,background:Int){
        line(color,2.2f)
        c.drawLine(cx-10f,cy-4.5f,cx+10f,cy-4.5f,paint);c.drawLine(cx-10f,cy+4.5f,cx+10f,cy+4.5f,paint)
        done()
        circle(c,cx-3.5f,cy-4.5f,3.6f,background);ring(c,cx-3.5f,cy-4.5f,3.6f,2f,color)
        circle(c,cx+4.5f,cy+4.5f,3.6f,background);ring(c,cx+4.5f,cy+4.5f,3.6f,2f,color)
    }
    fun play(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        fill(color);val h=size*.5f
        path.reset();path.moveTo(cx-h*.62f,cy-h*.78f);path.lineTo(cx+h*.85f,cy);path.lineTo(cx-h*.62f,cy+h*.78f);path.close()
        paint.strokeJoin=Paint.Join.ROUND;c.drawPath(path,paint);done()
    }
    fun pause(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val w=size*.2f;val h=size*.62f
        round(c,cx-w*1.5f,cy-h/2,w,h,w*.4f,color);round(c,cx+w*.5f,cy-h/2,w,h,w*.4f,color)
    }
    fun wifi(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        line(color,size*.11f)
        for(i in 1..3){
            val r=size*.17f*i
            rect.set(cx-r,cy+size*.28f-r,cx+r,cy+size*.28f+r)
            c.drawArc(rect,225f,90f,false,paint)
        }
        done();circle(c,cx,cy+size*.28f,size*.07f,color)
    }
    fun target(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        ring(c,cx,cy,size*.42f,size*.1f,color);ring(c,cx,cy,size*.2f,size*.1f,color)
    }
    fun kite(c:Canvas,cx:Float,cy:Float,w:Float,h:Float,fill:Int,trim:Int){
        path.reset();path.moveTo(cx,cy-h/2);path.lineTo(cx+w/2,cy-h*.08f);path.lineTo(cx,cy+h/2);path.lineTo(cx-w/2,cy-h*.08f);path.close()
        fill(fill);c.drawPath(path,paint)
        line(trim,max(1f,w*.06f))
        c.drawLine(cx,cy-h/2,cx,cy+h/2,paint);c.drawLine(cx-w/2,cy-h*.08f,cx+w/2,cy-h*.08f,paint)
        path.reset();path.moveTo(cx,cy+h/2);path.quadTo(cx-w*.18f,cy+h*.66f,cx+w*.06f,cy+h*.86f)
        c.drawPath(path,paint);done()
    }
    fun person(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        circle(c,cx,cy-size*.2f,size*.19f,color)
        fill(color);rect.set(cx-size*.34f,cy+size*.06f,cx+size*.34f,cy+size*.66f)
        c.drawArc(rect,180f,180f,true,paint)
    }
    fun scissors(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val s=size*.5f
        line(color,size*.1f)
        c.drawLine(cx-s*.55f,cy+s*.35f,cx+s*.6f,cy-s*.75f,paint)
        c.drawLine(cx+s*.55f,cy+s*.35f,cx-s*.6f,cy-s*.75f,paint)
        c.drawCircle(cx-s*.62f,cy+s*.58f,s*.28f,paint);c.drawCircle(cx+s*.62f,cy+s*.58f,s*.28f,paint)
        done()
    }
    fun arrow(c:Canvas,cx:Float,cy:Float,size:Float,color:Int,up:Boolean){
        val s=if(up)-1f else 1f;val h=size*.5f
        line(color,size*.13f)
        c.drawLine(cx,cy-h*s,cx,cy+h*.8f*s,paint)
        path.reset();path.moveTo(cx-h*.6f,cy+h*.2f*s);path.lineTo(cx,cy+h*.8f*s);path.lineTo(cx+h*.6f,cy+h*.2f*s)
        c.drawPath(path,paint);done()
    }
    fun home(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val s=size*.5f
        line(color,size*.11f)
        path.reset();path.moveTo(cx-s*.75f,cy-s*.05f);path.lineTo(cx,cy-s*.75f);path.lineTo(cx+s*.75f,cy-s*.05f)
        path.moveTo(cx-s*.5f,cy-s*.25f);path.lineTo(cx-s*.5f,cy+s*.7f);path.lineTo(cx+s*.5f,cy+s*.7f);path.lineTo(cx+s*.5f,cy-s*.25f)
        c.drawPath(path,paint);done()
    }
    fun restart(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val r=size*.36f
        line(color,size*.11f);rect.set(cx-r,cy-r,cx+r,cy+r)
        c.drawArc(rect,-60f,290f,false,paint)
        val ax=cx+r*cos(Math.toRadians(-60.0)).toFloat();val ay=cy+r*sin(Math.toRadians(-60.0)).toFloat()
        path.reset();path.moveTo(ax-size*.2f,ay-size*.06f);path.lineTo(ax,ay);path.lineTo(ax+size*.02f,ay-size*.22f)
        c.drawPath(path,paint);done()
    }
    fun star(c:Canvas,cx:Float,cy:Float,r:Float,color:Int,filled:Boolean){
        path.reset()
        for(i in 0 until 10){
            val a=-PI/2+i*PI/5;val rr=if(i%2==0)r else r*.45f
            val x=cx+(rr*cos(a)).toFloat();val y=cy+(rr*sin(a)).toFloat()
            if(i==0)path.moveTo(x,y) else path.lineTo(x,y)
        }
        path.close()
        if(filled){fill(color);c.drawPath(path,paint)} else {line(color,r*.14f);c.drawPath(path,paint);done()}
    }
    fun finger(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        ring(c,cx,cy+size*.1f,size*.16f,size*.09f,color)
        line(color,size*.09f)
        for(a in arrayOf(-PI/2,PI,0.0)){
            val ex=cx+(size*.44f*cos(a)).toFloat();val ey=cy+size*.1f+(size*.44f*sin(a)).toFloat()
            val bx=cx+(size*.28f*cos(a)).toFloat();val by=cy+size*.1f+(size*.28f*sin(a)).toFloat()
            c.drawLine(bx,by,ex,ey,paint)
        }
        done()
    }
    fun check(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        line(color,size*.16f)
        path.reset();path.moveTo(cx-size*.32f,cy);path.lineTo(cx-size*.08f,cy+size*.24f);path.lineTo(cx+size*.34f,cy-size*.22f)
        c.drawPath(path,paint);done()
    }
    fun speaker(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        fill(color);val s=size*.5f
        path.reset();path.moveTo(cx-s*.8f,cy-s*.3f);path.lineTo(cx-s*.35f,cy-s*.3f);path.lineTo(cx+s*.15f,cy-s*.75f)
        path.lineTo(cx+s*.15f,cy+s*.75f);path.lineTo(cx-s*.35f,cy+s*.3f);path.lineTo(cx-s*.8f,cy+s*.3f);path.close()
        c.drawPath(path,paint)
        line(color,size*.09f);rect.set(cx-s*.25f,cy-s*.6f,cx+s*.85f,cy+s*.6f);c.drawArc(rect,-45f,90f,false,paint);done()
    }
    fun note(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val s=size*.5f
        circle(c,cx-s*.35f,cy+s*.5f,s*.3f,color)
        line(color,size*.1f);c.drawLine(cx-s*.08f,cy+s*.5f,cx-s*.08f,cy-s*.7f,paint)
        c.drawLine(cx-s*.08f,cy-s*.7f,cx+s*.55f,cy-s*.45f,paint);done()
    }
    fun warning(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val s=size*.5f
        line(color,size*.09f)
        path.reset();path.moveTo(cx,cy-s*.8f);path.lineTo(cx+s*.85f,cy+s*.7f);path.lineTo(cx-s*.85f,cy+s*.7f);path.close()
        c.drawPath(path,paint);c.drawLine(cx,cy-s*.25f,cx,cy+s*.2f,paint);done()
        circle(c,cx,cy+s*.45f,size*.05f,color)
    }
    fun flag(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val s=size*.5f
        line(color,size*.1f);c.drawLine(cx-s*.55f,cy-s*.8f,cx-s*.55f,cy+s*.8f,paint);done()
        fill(color);path.reset();path.moveTo(cx-s*.5f,cy-s*.75f);path.lineTo(cx+s*.7f,cy-s*.45f);path.lineTo(cx-s*.5f,cy-s*.1f);path.close()
        c.drawPath(path,paint)
    }

    fun trophy(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val s=size*.5f
        fill(color)
        path.reset()
        path.moveTo(cx-s*.6f,cy-s*.8f);path.lineTo(cx+s*.6f,cy-s*.8f);path.lineTo(cx+s*.55f,cy-s*.22f)
        path.quadTo(cx+s*.46f,cy+s*.2f,cx,cy+s*.26f);path.quadTo(cx-s*.46f,cy+s*.2f,cx-s*.55f,cy-s*.22f);path.close()
        c.drawPath(path,paint)
        rect.set(cx-s*.11f,cy+s*.18f,cx+s*.11f,cy+s*.6f);c.drawRect(rect,paint)
        rect.set(cx-s*.44f,cy+s*.56f,cx+s*.44f,cy+s*.82f);c.drawRoundRect(rect,s*.1f,s*.1f,paint)
        line(color,size*.085f)
        rect.set(cx-s*.92f,cy-s*.7f,cx-s*.36f,cy-s*.1f);c.drawArc(rect,90f,180f,false,paint)
        rect.set(cx+s*.36f,cy-s*.7f,cx+s*.92f,cy-s*.1f);c.drawArc(rect,270f,180f,false,paint)
        done()
    }
    fun lock(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val s=size*.5f
        line(color,size*.12f)
        rect.set(cx-s*.42f,cy-s*.85f,cx+s*.42f,cy+s*.05f)
        c.drawArc(rect,180f,180f,false,paint)
        c.drawLine(cx-s*.42f,cy-s*.4f,cx-s*.42f,cy-s*.05f,paint)
        c.drawLine(cx+s*.42f,cy-s*.4f,cx+s*.42f,cy-s*.05f,paint)
        done()
        round(c,cx-s*.68f,cy-s*.12f,s*1.36f,s*1.02f,s*.22f,color)
    }
    fun calendar(c:Canvas,cx:Float,cy:Float,size:Float,color:Int){
        val s=size*.5f
        line(color,size*.1f)
        rect.set(cx-s*.8f,cy-s*.6f,cx+s*.8f,cy+s*.8f);c.drawRoundRect(rect,s*.2f,s*.2f,paint)
        c.drawLine(cx-s*.8f,cy-s*.15f,cx+s*.8f,cy-s*.15f,paint)
        c.drawLine(cx-s*.4f,cy-s*.85f,cx-s*.4f,cy-s*.45f,paint)
        c.drawLine(cx+s*.4f,cy-s*.85f,cx+s*.4f,cy-s*.45f,paint)
        done()
        circle(c,cx-s*.35f,cy+s*.3f,size*.06f,color);circle(c,cx+s*.05f,cy+s*.3f,size*.06f,color)
    }

    fun toggle(c:Canvas,x:Float,y:Float,on:Boolean,enabled:Boolean,onColor:Int,ink:Int){
        val alpha=if(enabled)0xff else 0x66
        round(c,x,y,46f,28f,14f,if(on)(onColor and 0xffffff) or (alpha shl 24) else 0x33ffffff)
        circle(c,if(on)x+32f else x+14f,y+14f,10.5f,if(on)ink else (0xfffffaf0.toInt() and 0xffffff) or (alpha shl 24))
    }
    /** Draws a segmented control and returns nothing; segments are [w]/count wide. */
    fun segmented(c:Canvas,x:Float,y:Float,w:Float,h:Float,labels:Array<String>,selected:Int,accent:Int,ink:Int,text:Int,
                  locked:BooleanArray?=null){
        round(c,x,y,w,h,h/2,0x24ffffff)
        val seg=w/labels.size
        for(i in labels.indices){
            val sx=x+i*seg
            if(i==selected)round(c,sx+3f,y+3f,seg-6f,h-6f,(h-6f)/2,accent)
            if(locked!=null&&locked[i]){
                val dim=(text and 0xffffff) or 0x73000000
                val width=measure(labels[i],12.5f,bold)
                lock(c,sx+seg/2-width/2-8f,y+h/2,11f,dim)
                text(c,labels[i],sx+seg/2+7f,y+h/2+4.6f,12.5f,dim,bold,Paint.Align.CENTER)
            }else text(c,labels[i],sx+seg/2,y+h/2+4.6f,12.5f,if(i==selected)ink else text,bold,Paint.Align.CENTER)
        }
    }
}
