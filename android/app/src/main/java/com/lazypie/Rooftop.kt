package com.lazypie

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

// Immutable snapshot. The GL thread never reads mutable simulation or View state.
internal data class Viewport(
    val w:Float=400f, val h:Float=800f, val pan:Float=0f, val tilt:Float=0f, val zoom:Float=1f
){
    fun x(u:Float)=200+(u-200-pan)*zoom
    fun y(v:Float)=400+(v-400-tilt)*zoom
    fun worldX(u:Float)=200+pan+(u-200)/zoom
    fun worldY(v:Float)=400+tilt+(v-400)/zoom
}

/** Floats per entry in [AirFrame.rivals]: x, y, depth, angle, design, tail and sail shape. */
internal const val RIVAL_STRIDE=7
internal val NO_RIVALS=FloatArray(0)

internal class AirFrame(
    val lens:Viewport=Viewport(), val time:Float=0f,
    val dart:Boolean=false, val x:Float=200f, val y:Float=235f, val bank:Float=-.25f,
    val range:Float=280f, val gate:Boolean=false, val gx:Float=0f, val gy:Float=0f,
    val skin:Int=0, val power:Float=.65f, val gust:Float=0f,
    val turbulence:Float=0f, val wind:Float=0f, val quality:Int=2,
    val place:Int=Places.JAIPUR, val daylight:Int=Daylight.DAY, val weather:Int=Weather.CLEAR,
    /** Lightning, 0..1. */
    val flash:Float=0f,
    val tail:Int=0, val player:Boolean=true,
    val rivals:FloatArray=NO_RIVALS,
    /** The player's sail shape, an index into [Kites.all]. */
    val form:Int=Kites.CLASSIC
)

internal class Rooftop(private val context:Context):GLSurfaceView.Renderer {
    @Volatile var frame=AirFrame()
    private var ready=false
    private var city=0
    private var photo=0
    private var rain=0
    private var sail=0
    private var environment=IntArray(3)
    private var noise=0
    private var photoTexture=0
    private var maskTexture=0
    /** Photo place now in the textures, or -1. */
    private var shown=-1
    /** Photo place being decoded or shown, or -1. */
    private var requested=-1
    private val pending=AtomicReference<Decoded?>(null)
    private val look=Look()
    private val crowd=FloatArray(Crowd.STRIDE)
    private val vertices=ByteBuffer.allocateDirect(4500*2*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var clothEnd=0
    private var ringEnd=0

    private class Decoded(val place:Int,val photo:Bitmap,val mask:Bitmap)

    // Uniform locations are resolved once when a program is linked.
    private var cityLens=-1; private var cityZoom=-1; private var cityEnvironment=-1
    private var cityTint=-1; private var cityLift=-1; private var citySaturation=-1; private var cityFlash=-1
    private var photoLens=-1; private var photoZoom=-1; private var photoRect=-1
    private var photoTint=-1; private var photoLift=-1; private var photoSaturation=-1
    private var photoZenith=-1; private var photoHorizon=-1; private var photoSun=-1
    private var photoSunColor=-1; private var photoGlow=-1; private var photoClouds=-1
    private var photoCloudLit=-1; private var photoCloudShade=-1; private var photoMisc=-1
    private var photoWall=-1; private var photoFlash=-1
    private var rainLens=-1; private var rainAmount=-1; private var rainFlash=-1
    private var sailLens=-1; private var sailZoom=-1; private var sailPose=-1
    private var sailKind=-1; private var sailTime=-1; private var sailSkin=-1
    private var sailPower=-1; private var sailGust=-1; private var sailTurbulence=-1
    private var sailQuality=-1; private var sailTail=-1; private var sailForm=-1
    private var sailSunDir=-1; private var sailSunlight=-1; private var sailHaze=-1

    init {
        fun point(x:Float,y:Float){vertices.put(x).put(y)}
        fun cell(x:Float,y:Float,u:Float,v:Float){
            point(x,y);point(x,v);point(u,y)
            point(u,y);point(x,v);point(u,v)
        }
        cell(-1f,-1f,1f,1f)
        for(i in -10 until 10) for(j in -12 until 12)
            cell(i/10f,j/12f,(i+1)/10f,(j+1)/12f)
        clothEnd=vertices.position()/2
        for(i in 0..95)cell(i/96f,0f,(i+1)/96f,1f)
        ringEnd=vertices.position()/2
        for(i in 0..63)cell(-1f,i/64f,1f,(i+1)/64f)
        vertices.flip()
    }

    private fun program(v:String,f:String):Int{
        val p=glCreateProgram()
        val status=IntArray(1)
        fun attach(kind:Int,source:String){
            val s=glCreateShader(kind)
            glShaderSource(s,source)
            glCompileShader(s)
            glGetShaderiv(s,GL_COMPILE_STATUS,status,0)
            check(status[0]!=0){glGetShaderInfoLog(s)}
            glAttachShader(p,s)
            glDeleteShader(s)
        }
        attach(GL_VERTEX_SHADER,v)
        attach(GL_FRAGMENT_SHADER,f)
        glBindAttribLocation(p,0,"a")
        glLinkProgram(p)
        glGetProgramiv(p,GL_LINK_STATUS,status,0)
        check(status[0]!=0){glGetProgramInfoLog(p)}
        return p
    }

    override fun onSurfaceCreated(gl:GL10?,config:EGLConfig?){
        ready=false
        try {
            loadScene()
            ready=true
        } catch (failure:IllegalStateException) {
            android.util.Log.e("Windward","Unable to initialize the flight shaders",failure)
            val activity=context as android.app.Activity
            activity.runOnUiThread {
                android.widget.Toast.makeText(context,"This device could not load the 3D scene.",android.widget.Toast.LENGTH_LONG).show()
                activity.finish()
            }
        }
    }

    private fun loadScene(){
        // A new EGL context starts without any of the old programs or textures.
        city=program(CITY_VERTEX,CITY_FRAGMENT)
        photo=program(PHOTO_VERTEX,PHOTO_FRAGMENT)
        rain=program(CITY_VERTEX,RAIN_FRAGMENT)
        sail=program(VERTEX,FRAGMENT)
        photoTexture=0;maskTexture=0;shown=-1;requested=-1
        pending.getAndSet(null)?.let{it.photo.recycle();it.mask.recycle()}
        look.place=-1

        cityLens=glGetUniformLocation(city,"lens")
        cityZoom=glGetUniformLocation(city,"zoom")
        cityEnvironment=glGetUniformLocation(city,"environment")
        cityTint=glGetUniformLocation(city,"tint")
        cityLift=glGetUniformLocation(city,"lift")
        citySaturation=glGetUniformLocation(city,"saturation")
        cityFlash=glGetUniformLocation(city,"flash")
        photoLens=glGetUniformLocation(photo,"lens")
        photoZoom=glGetUniformLocation(photo,"zoom")
        photoRect=glGetUniformLocation(photo,"rect")
        photoTint=glGetUniformLocation(photo,"tint")
        photoLift=glGetUniformLocation(photo,"lift")
        photoSaturation=glGetUniformLocation(photo,"saturation")
        photoZenith=glGetUniformLocation(photo,"zenith")
        photoHorizon=glGetUniformLocation(photo,"horizon")
        photoSun=glGetUniformLocation(photo,"sun")
        photoSunColor=glGetUniformLocation(photo,"sunColor")
        photoGlow=glGetUniformLocation(photo,"glow")
        photoClouds=glGetUniformLocation(photo,"clouds")
        photoCloudLit=glGetUniformLocation(photo,"cloudLit")
        photoCloudShade=glGetUniformLocation(photo,"cloudShade")
        photoMisc=glGetUniformLocation(photo,"misc")
        photoWall=glGetUniformLocation(photo,"wallColor")
        photoFlash=glGetUniformLocation(photo,"flash")
        rainLens=glGetUniformLocation(rain,"lens")
        rainAmount=glGetUniformLocation(rain,"rain")
        rainFlash=glGetUniformLocation(rain,"flash")
        sailLens=glGetUniformLocation(sail,"lens")
        sailZoom=glGetUniformLocation(sail,"zoom")
        sailPose=glGetUniformLocation(sail,"pose")
        sailKind=glGetUniformLocation(sail,"kind")
        sailTime=glGetUniformLocation(sail,"t")
        sailSkin=glGetUniformLocation(sail,"skin")
        sailPower=glGetUniformLocation(sail,"power")
        sailGust=glGetUniformLocation(sail,"gust")
        sailTurbulence=glGetUniformLocation(sail,"turbulence")
        sailQuality=glGetUniformLocation(sail,"quality")
        sailTail=glGetUniformLocation(sail,"tail")
        sailForm=glGetUniformLocation(sail,"form")
        sailSunDir=glGetUniformLocation(sail,"sunDir")
        sailSunlight=glGetUniformLocation(sail,"sunlight")
        sailHaze=glGetUniformLocation(sail,"hazeColor")

        val ids=IntArray(4)
        glGenTextures(4,ids,0)
        environment=intArrayOf(ids[0],ids[1],ids[2])
        noise=ids[3]
        val locations=intArrayOf(R.drawable.env_rooftop,R.drawable.env_coast,R.drawable.env_dusk)
        for(i in 0..2){
            glBindTexture(GL_TEXTURE_2D,environment[i])
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_REPEAT)
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR)
            val image=BitmapFactory.decodeResource(context.resources,locations[i])
            GLUtils.texImage2D(GL_TEXTURE_2D,0,image,0)
            image.recycle()
        }
        glBindTexture(GL_TEXTURE_2D,noise)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_REPEAT)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_REPEAT)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR)
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,NOISE_SIZE,NOISE_SIZE,0,GL_RGBA,GL_UNSIGNED_BYTE,noisePixels)

        glUseProgram(city)
        glUniform1i(cityEnvironment,0)
        glUseProgram(photo)
        glUniform1i(glGetUniformLocation(photo,"photo"),0)
        glUniform1i(glGetUniformLocation(photo,"mask"),1)
        glUniform1i(glGetUniformLocation(photo,"noise"),2)
        glUseProgram(rain)
        glUniform1i(glGetUniformLocation(rain,"noise"),2)
        glEnableVertexAttribArray(0)
        glEnable(GL_DITHER)
        glClearColor(.04f,.10f,.18f,1f)
    }

    /** Decodes a city photo and its sky mask off the GL thread. Stale results are dropped on arrival. */
    private fun request(place:Int){
        if(place==requested)return
        requested=place
        val res=context.resources
        kotlin.concurrent.thread(isDaemon=true,name="Windward-photo"){
            try{
                val options=BitmapFactory.Options().apply{inScaled=false}
                val image=BitmapFactory.decodeResource(res,PHOTOS[place],options)
                val mask=BitmapFactory.decodeResource(res,MASKS[place],options)
                if(image!=null&&mask!=null)pending.getAndSet(Decoded(place,image,mask))?.let{it.photo.recycle();it.mask.recycle()}
            }catch(failure:Throwable){
                android.util.Log.e("Windward","Unable to load the rooftop photo",failure)
            }
        }
    }

    private fun upload(d:Decoded){
        if(photoTexture==0){
            val ids=IntArray(2)
            glGenTextures(2,ids,0)
            photoTexture=ids[0];maskTexture=ids[1]
        }
        for((texture,image) in arrayOf(photoTexture to d.photo,maskTexture to d.mask)){
            glBindTexture(GL_TEXTURE_2D,texture)
            // Photos are not powers of two, so OpenGL ES 2.0 needs clamped edges.
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE)
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR)
            GLUtils.texImage2D(GL_TEXTURE_2D,0,image,0)
        }
        shown=d.place
    }

    override fun onSurfaceChanged(gl:GL10?,w:Int,h:Int){glViewport(0,0,w,h)}

    private fun fract(v:Float)=v-floor(v)

    private fun drawPhoto(state:AirFrame){
        request(state.place)
        pending.getAndSet(null)?.let{d->
            if(d.place==requested)upload(d)
            d.photo.recycle();d.mask.recycle()
        }
        val l=state.lens
        glUseProgram(photo)
        glUniform4f(photoLens,l.w,l.h,l.pan,l.tilt)
        glUniform1f(photoZoom,l.zoom)
        val place=if(shown>=0)shown else state.place
        val f=Places.frames[place]
        // Until the first photo arrives, everything above the parapet is sky.
        if(shown>=0)glUniform4f(photoRect,f[0],f[1],f[2],f[3]) else glUniform4f(photoRect,0f,1e5f,1f,1f)
        val k=look
        glUniform3f(photoTint,k.tint[0],k.tint[1],k.tint[2])
        glUniform3f(photoLift,k.lift[0],k.lift[1],k.lift[2])
        glUniform1f(photoSaturation,k.saturation)
        glUniform3f(photoZenith,k.zenith[0],k.zenith[1],k.zenith[2])
        glUniform3f(photoHorizon,k.horizon[0],k.horizon[1],k.horizon[2])
        glUniform4f(photoSun,k.sun[0],k.sun[1],k.sun[2],k.sun[3])
        glUniform3f(photoSunColor,k.sunColor[0],k.sunColor[1],k.sunColor[2])
        glUniform1f(photoGlow,k.glow)
        val drift=state.time*k.cloudSpeed
        glUniform4f(photoClouds,k.cover,k.density,fract(drift),fract(drift*.12f))
        glUniform3f(photoCloudLit,k.cloudLit[0],k.cloudLit[1],k.cloudLit[2])
        glUniform3f(photoCloudShade,k.cloudShade[0],k.cloudShade[1],k.cloudShade[2])
        glUniform4f(photoMisc,f[4],k.haze,k.stars,Places.WALL_TOP)
        val w=Places.walls[place]
        glUniform3f(photoWall,w[0],w[1],w[2])
        glUniform1f(photoFlash,state.flash)
        glActiveTexture(GL_TEXTURE2)
        glBindTexture(GL_TEXTURE_2D,noise)
        glActiveTexture(GL_TEXTURE1)
        glBindTexture(GL_TEXTURE_2D,if(shown>=0)maskTexture else noise)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D,if(shown>=0)photoTexture else noise)
        glDrawArrays(GL_TRIANGLES,0,6)
    }

    private fun drawPanorama(state:AirFrame){
        val l=state.lens
        glUseProgram(city)
        glUniform4f(cityLens,l.w,l.h,l.pan,l.tilt)
        glUniform1f(cityZoom,l.zoom)
        glUniform3f(cityTint,look.tint[0],look.tint[1],look.tint[2])
        glUniform3f(cityLift,look.lift[0],look.lift[1],look.lift[2])
        glUniform1f(citySaturation,look.saturation)
        glUniform1f(cityFlash,state.flash)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D,environment[(state.place-Places.CITY).coerceIn(0,2)])
        glDrawArrays(GL_TRIANGLES,0,6)
    }

    override fun onDrawFrame(gl:GL10?){
        if(!ready)return
        val state=frame
        val l=state.lens
        if(look.place!=state.place||look.time!=state.daylight||look.weather!=state.weather)
            look.set(state.place,state.daylight,state.weather)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glVertexAttribPointer(0,2,GL_FLOAT,false,0,vertices)
        glDisable(GL_DEPTH_TEST)
        if(Places.photo(state.place))drawPhoto(state) else drawPanorama(state)
        glActiveTexture(GL_TEXTURE0)

        glEnable(GL_DEPTH_TEST)
        glUseProgram(sail)
        glUniform4f(sailLens,l.w,l.h,l.pan,l.tilt)
        glUniform1f(sailZoom,l.zoom)
        glUniform1f(sailTime,state.time)
        glUniform1f(sailSkin,state.skin.toFloat())
        glUniform1f(sailPower,state.power)
        glUniform1f(sailGust,state.gust)
        glUniform1f(sailTurbulence,state.turbulence)
        glUniform1f(sailQuality,state.quality.toFloat())
        glUniform3f(sailSunDir,look.sunDir[0],look.sunDir[1],look.sunDir[2])
        glUniform3f(sailSunlight,look.light[0],look.light[1],look.light[2])
        glUniform3f(sailHaze,look.hazeColor[0],look.hazeColor[1],look.hazeColor[2])
        fun fly(x:Float,y:Float,z:Float,angle:Float,design:Float,tail:Float,form:Int){
            val f=Kites.get(form).form
            glUniform4f(sailForm,f[0],f[1],f[2],f[3])
            glUniform4f(sailPose,x-200,y-400,z,angle)
            glUniform1f(sailTail,tail)
            glUniform2f(sailKind,design,0f)
            glDrawArrays(GL_TRIANGLES,6,clothEnd-6)
            if(tail>.5f){
                // Ribbon tails use their own pattern and outline.
                glUniform2f(sailKind,design,if(tail>2.5f)3f else 2f)
                glDrawArrays(GL_TRIANGLES,ringEnd,vertices.limit()/2-ringEnd)
            }
        }
        val t=state.time
        for(i in 0 until Crowd.count(state.quality)){
            Crowd.kite(i,t,crowd)
            fly(crowd[0],crowd[1],crowd[2],crowd[3],crowd[4],1f,Kites.CLASSIC)
        }
        if(state.gate){
            glUniform4f(sailPose,state.gx-200,state.gy-400,520f,0f)
            glUniform2f(sailKind,0f,1f)
            glDrawArrays(GL_TRIANGLES,clothEnd,ringEnd-clothEnd)
        }
        val rivals=state.rivals
        var o=0
        while(o+RIVAL_STRIDE<=rivals.size){
            fly(rivals[o],rivals[o+1],rivals[o+2],rivals[o+3],rivals[o+4],rivals[o+5],rivals[o+6].toInt())
            o+=RIVAL_STRIDE
        }
        if(state.player)fly(state.x,state.y,state.range,state.bank,if(state.dart)1f else 0f,state.tail.toFloat(),state.form)

        if(look.rain>0f||state.flash>0f){
            // Rain streaks lean with the wind and fall in front of everything.
            glDisable(GL_DEPTH_TEST)
            glEnable(GL_BLEND)
            glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA)
            glUseProgram(rain)
            glUniform4f(rainLens,l.w,l.h,l.pan,l.tilt)
            glUniform4f(rainAmount,look.rain,(state.wind/46f).coerceIn(-1f,1f)*.22f,fract(t*.09f),fract(t*.2f))
            glUniform1f(rainFlash,state.flash)
            glActiveTexture(GL_TEXTURE2)
            glBindTexture(GL_TEXTURE_2D,noise)
            glActiveTexture(GL_TEXTURE0)
            glDrawArrays(GL_TRIANGLES,0,6)
            glDisable(GL_BLEND)
        }
    }

    companion object {
        private val PHOTOS=intArrayOf(R.drawable.old_delhi,R.drawable.loc_jaipur,R.drawable.loc_jodhpur,R.drawable.loc_varanasi)
        private val MASKS=intArrayOf(R.drawable.loc_delhi_sky,R.drawable.loc_jaipur_sky,R.drawable.loc_jodhpur_sky,R.drawable.loc_varanasi_sky)
        private const val NOISE_SIZE=256

        /**
         * Tileable noise: red and green are cloud shapes at two scales, blue is white noise for
         * stars, rain and grain, and alpha is broad plaster stains.
         */
        private val noisePixels:ByteBuffer by lazy {
            val n=NOISE_SIZE
            val out=ByteBuffer.allocateDirect(n*n*4).order(ByteOrder.nativeOrder())
            fun lattice(ix:Int,iy:Int,period:Int,seed:Int):Float{
                var h=Math.floorMod(ix,period)*374761393+Math.floorMod(iy,period)*668265263+seed*1442695041
                h=(h xor (h ushr 13))*1274126177
                h=h xor (h ushr 16)
                return (h and 0xffff)/65535f
            }
            fun value(x:Float,y:Float,period:Int,seed:Int):Float{
                val ix=floor(x).toInt();val iy=floor(y).toInt()
                val fx=x-ix;val fy=y-iy
                val sx=fx*fx*(3-2*fx);val sy=fy*fy*(3-2*fy)
                val a=lattice(ix,iy,period,seed);val b=lattice(ix+1,iy,period,seed)
                val c=lattice(ix,iy+1,period,seed);val d=lattice(ix+1,iy+1,period,seed)
                return a+(b-a)*sx+(c-a)*sy+(a-b-c+d)*sx*sy
            }
            fun fbm(u:Float,v:Float,period:Int,octaves:Int,seed:Int):Float{
                var sum=0f;var amp=.5f;var p=period;var norm=0f
                for(o in 0 until octaves){
                    sum+=amp*value(u*p,v*p,p,seed+o*31);norm+=amp
                    amp*=.5f;p*=2
                }
                return ((sum/norm-.5f)*1.7f+.5f).coerceIn(0f,1f)
            }
            fun byte(v:Float)=(v.coerceIn(0f,1f)*255f+.5f).toInt().toByte()
            for(y in 0 until n)for(x in 0 until n){
                val u=x/n.toFloat();val v=y/n.toFloat()
                out.put(byte(fbm(u,v,6,5,1)))
                out.put(byte(fbm(u,v,24,3,7)))
                out.put(byte(lattice(x,y,n,99)))
                out.put(byte(fbm(u,v,3,4,13)))
            }
            out.flip()
            out
        }

        // Perspective in a positive-Z camera space. The flight bearings are independent
        // of the reel distance, so the projected tether and steering agree at any zoom.
        const val CITY_VERTEX="""
            attribute vec2 a;
            varying mediump vec2 screen;
            void main(){
                screen=a;
                gl_Position=vec4(a,0.,1.);
            }
        """
        const val CITY_FRAGMENT="""
            precision mediump float;
            varying mediump vec2 screen;
            uniform sampler2D environment;
            uniform vec4 lens;
            uniform float zoom;
            uniform vec3 tint;
            uniform vec3 lift;
            uniform float saturation;
            uniform float flash;
            void main(){
                float aspect=lens.x/lens.y;
                vec3 d=normalize(vec3(screen.x*aspect,screen.y,1.18*zoom));
                // Rotate exactly as far as world-space kites and rooftop anchors move.
                float span=.59*lens.y;
                float yaw=lens.z/span;
                float cy=cos(yaw),sy=sin(yaw);
                d.xz=mat2(cy,-sy,sy,cy)*d.xz;
                float pitch=lens.w/span;
                float cp=cos(pitch),sp=sin(pitch);
                d.yz=mat2(cp,sp,-sp,cp)*d.yz;
                d=normalize(d);
                vec2 uv=vec2(atan(d.x,d.z)/6.2831853+.5,
                    .5-asin(clamp(d.y,-1.,1.))/3.1415926);
                vec3 color=texture2D(environment,uv).rgb;
                color=pow(max(color,0.),vec3(.96));
                float luma=dot(color,vec3(.2126,.7152,.0722));
                color=mix(vec3(luma),color,1.07);
                color=mix(color,color*color*(3.-2.*color),.10);
                luma=dot(color,vec3(.2126,.7152,.0722));
                color=max(mix(vec3(luma),color,saturation)*tint+lift,0.);
                float vignette=1.-smoothstep(.45,1.25,length(screen*vec2(.8,1.)));
                color*=.92+.08*vignette;
                color+=flash*vec3(.55,.6,.75);
                gl_FragColor=vec4(max(color,0.),1.);
            }
        """
        // A flat city photo placed in world space. Its sky is masked out and replaced with a
        // sky for the time of day and weather. The player's own parapet runs along the bottom.
        const val PHOTO_VERTEX="""
            attribute vec2 a;
            uniform vec4 lens;
            uniform float zoom;
            uniform vec4 rect;
            varying vec2 world;
            varying vec2 uv;
            void main(){
                world=vec2(200.+lens.z,400.+lens.w)+a*vec2(1.,-1.)*lens.xy*(.5/zoom);
                uv=(world-rect.xy)/rect.zw;
                gl_Position=vec4(a,0.,1.);
            }
        """
        const val PHOTO_FRAGMENT="""
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            varying vec2 world;
            varying vec2 uv;
            uniform sampler2D photo;
            uniform sampler2D mask;
            uniform sampler2D noise;
            uniform vec3 tint;
            uniform vec3 lift;
            uniform float saturation;
            uniform vec3 zenith;
            uniform vec3 horizon;
            uniform vec4 sun;
            uniform vec3 sunColor;
            uniform float glow;
            uniform vec4 clouds;
            uniform vec3 cloudLit;
            uniform vec3 cloudShade;
            uniform vec4 misc;
            uniform vec3 wallColor;
            uniform float flash;
            vec3 grade(vec3 c){
                float l=dot(c,vec3(.2126,.7152,.0722));
                return max(mix(vec3(l),c,saturation)*tint+lift,0.);
            }
            void main(){
                float skyline=misc.x;
                float e=(skyline-world.y)/620.;
                float h=clamp(e,0.,1.);
                vec3 sky=mix(horizon,zenith,sqrt(h));
                float d=length(world-sun.xy);
                vec3 halo=sunColor*glow*(.55*exp(-d*.0045)+.45*exp(-d*.018));
                if(misc.z>0.){
                    float s=texture2D(noise,world*.0041+vec2(.31,.73)).b;
                    sky+=vec3(smoothstep(.996,.9995,s)*misc.z*smoothstep(.05,.35,e));
                }
                // A flat cloud deck in perspective, with the same 520-unit focal length as the
                // kites: small and packed near the horizon, wide overhead.
                float depth=1./(max(e,0.)*1.19+.06);
                vec2 cu=vec2((world.x-200.)*.00067*depth+clouds.z,depth*.35+clouds.w);
                float n=texture2D(noise,cu).r*.64+texture2D(noise,cu*2.6+vec2(.41,.17)).g*.36;
                float cover=smoothstep(clouds.x,clouds.x+.2,n)*clouds.y*smoothstep(-.02,.14,e);
                vec3 cloud=mix(cloudLit,cloudShade,smoothstep(clouds.x+.05,clouds.x+.42,n));
                float disc=(1.-smoothstep(sun.z*.8,sun.z,d))*sun.w*(1.-cover*.9);
                sky=mix(sky+halo,cloud+halo*.45,cover);
                sky=mix(sky,sunColor*1.12+vec3(.1),disc);
                sky=mix(sky,horizon,(1.-smoothstep(0.,.16,e))*.55);

                vec2 pu=clamp(vec2(1.-abs(1.-abs(uv.x)),uv.y),0.,1.);
                float m=uv.y<0.?1.:texture2D(mask,pu).r;
                vec3 city=grade(texture2D(photo,pu).rgb);
                city=mix(city,horizon,(1.-smoothstep(0.,230.,world.y-skyline))*misc.y);
                vec3 color=mix(city,sky,m);

                float y=world.y-misc.w;
                if(y>-1.){
                    float stain=texture2D(noise,world*vec2(.0021,.0034)).a;
                    float grain=texture2D(noise,world*.006).b;
                    vec3 face=wallColor*(.58+.3*stain+.05*grain)*(1.-.3*smoothstep(10.,170.,y));
                    vec3 cap=wallColor*(1.02+.06*grain);
                    vec3 wall=mix(cap,face,smoothstep(8.,9.5,y));
                    wall*=1.-.4*smoothstep(9.,10.5,y)*(1.-smoothstep(10.5,24.,y));
                    color=mix(color,grade(wall),smoothstep(-1.,.5,y));
                }
                color+=flash*vec3(.55,.6,.75)*(.35+.65*m);
                gl_FragColor=vec4(color,1.);
            }
        """
        const val RAIN_FRAGMENT="""
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            varying mediump vec2 screen;
            uniform sampler2D noise;
            uniform vec4 lens;
            uniform vec4 rain;
            uniform float flash;
            void main(){
                vec2 p=screen*lens.xy*.5;
                p.x+=p.y*rain.y;
                float a=texture2D(noise,vec2(p.x*.0019,p.y*.00009+rain.z)).b;
                float b=texture2D(noise,vec2(p.x*.0031+.5,p.y*.00016+rain.w)).b;
                float streak=smoothstep(.95,.995,a)*.65+smoothstep(.96,.995,b)*.45;
                gl_FragColor=vec4(vec3(.80,.85,.92),min(1.,streak*rain.x*.38+flash*.18));
            }
        """
        const val VERTEX="""
            attribute vec2 a;
            uniform vec4 pose,lens;
            uniform mediump float t;
            uniform float zoom;
            uniform mediump vec2 kind;
            uniform float power,gust,turbulence,tail;
            uniform vec4 form;
            varying mediump vec2 uv;
            varying mediump vec3 vNormal;
            varying mediump float vDepth;
            mat2 rot(float b){return mat2(cos(b),sin(b),-sin(b),cos(b));}
            void main(){
                float phase=t*3.4+kind.x*2.;
                float luff=1.-power;
                vec3 p;
                vec3 n=vec3(0.,0.,1.);
                if(kind.y==1.){
                    float b=a.x*6.283185;
                    p=vec3(cos(b),sin(b),0.)*(28.+a.y*5.);
                    p.xz=rot(.22*sin(t))*p.xz;
                    n.xz=rot(.22*sin(t))*n.xz;
                    uv=a;
                }else{
                    // form: sail half width, nose length, tail-end length and scale.
                    float width=form.x;
                    float reach=a.y<0.?form.y:form.z;
                    float side=1.-abs(a.y);
                    float bow=side*(1.-a.x*a.x);
                    float flutter=sin(phase+5.*a.y)*abs(a.x)*(.65+luff*2.1+gust*2.7+turbulence*1.2);
                    p=vec3(width*a.x*side,a.y*reach+4.*abs(a.x)*side,
                        -(8.5+4.5*power)*bow+flutter);
                    uv=vec2(p.x/width,p.y/reach);
                    n=normalize(vec3(-.55*a.x*side,-.35*(1.-a.x*a.x)*(a.y<0.?-1.:1.),1.));
                    if(kind.y>1.5){
                        if(tail<.5){
                            p=vec3(0.,0.,-10000.);
                        }else{
                            float ribbons=tail>2.5?1.:0.;
                            float length=tail==1.?1.:mix(1.35,1.5,ribbons);
                            float width=tail==1.?1.:1.25;
                            float tailWave=sin(phase-8.*a.y)*(4.5+gust*5.5+turbulence*2.);
                            float body=a.x*(1.5+1.4*a.y);
                            if(ribbons>.5){
                                // Paper ribbons tied along a thin string.
                                float knot=fract(a.y*9.);
                                body=a.x*(.5+5.5*smoothstep(.1,.3,knot)*(1.-smoothstep(.55,.75,knot)))*(1.-.35*a.y);
                            }
                            p=vec3((body+a.y*11.*sin(phase-8.*a.y))*width+tailWave*.18,
                                form.z+a.y*49.*length,a.y*9.+tailWave*.22);
                        }
                        n=vec3(0.,0.,1.);
                        uv=a;
                    }
                    // The yaw that follows the bank is bounded, so a kite turned past
                    // the side or upside down still faces the camera.
                    float yaw=.31*sin(phase*.75)-.37*sin(pose.w);
                    p.yz=rot(.28+.17*sin(phase*.57))*p.yz;
                    p.xz=rot(yaw)*p.xz;
                    p.xy=rot(pose.w)*p.xy;
                    n.yz=rot(.28+.17*sin(phase*.57))*n.yz;
                    n.xz=rot(yaw)*n.xz;
                    n.xy=rot(pose.w)*n.xy;
                    p*=form.w;
                }
                p+=vec3(pose.xy*pose.z/520.,pose.z);
                vec2 xy=(p.xy*520.-lens.zw*p.z)*zoom;
                vNormal=n;
                vDepth=pose.z;
                gl_Position=vec4(xy*vec2(2.,-2.)/lens.xy,1.02*p.z-60.,p.z);
            }
        """
        const val FRAGMENT="""
            precision mediump float;
            uniform mediump float skin;
            uniform float quality;
            uniform vec3 sunDir;
            uniform vec3 sunlight;
            uniform vec3 hazeColor;
            varying mediump vec2 uv;
            varying mediump vec3 vNormal;
            varying mediump float vDepth;
            uniform mediump vec2 kind;
            uniform mediump float t;
            void main(){
                float x=abs(uv.x),y=uv.y;
                vec3 ink=vec3(.03,.105,.21),ivory=vec3(1.,.97,.86),gold=vec3(1.,.68,.08);
                vec3 base=ink;
                if(kind.x==1.)base=vec3(.36,.08,.66);
                if(kind.x==2.)base=vec3(1.,.21,.08);
                if(kind.x==3.)base=vec3(.015,.55,.41);
                if(kind.x==4.)base=vec3(.96,.1,.38);
                if(kind.x==5.)base=gold;
                if(kind.x==6.)base=vec3(.10,.52,.95);
                if(kind.x==7.)base=vec3(1.,.47,.08);
                if(kind.x<1.5){
                    if(skin==1.)base=vec3(.0,.45,.43);
                    if(skin==2.)base=vec3(.82,.05,.33);
                    if(skin==3.)base=vec3(.09,.25,.88);
                    if(skin==4.)base=vec3(1.,.68,.08);
                    if(skin==5.)base=vec3(1.,.47,.06);
                    if(skin==6.)base=vec3(.015,.55,.41);
                    if(skin==7.)base=vec3(.36,.08,.66);
                }
                vec3 c=base;
                vec3 n=normalize(vNormal);
                float diffuse=.60+.40*abs(dot(n,sunDir));
                float rim=pow(1.-min(abs(n.z),1.),2.);
                if(kind.y==1.){
                    c=uv.y<.2?ink:(fract(uv.x*8.-t*.5)<.27?gold:ivory);
                    c*=(.84+.16*abs(n.z))*(.25+.75*sunlight);
                }else if(kind.y>2.5){
                    float k=floor(y*9.);
                    c=mod(k,2.)<1.?gold:ivory;
                    if(mod(k,3.)<1.)c=base;
                    c*=(.78+.22*abs(dot(n,sunDir)))*sunlight;
                }else if(kind.y==2.){
                    c=fract(y*5.-t*.35)<.23?gold:base;
                    c*=(.78+.22*abs(dot(n,sunDir)))*sunlight;
                }else if(kind.x>2.5&&mod(kind.x,2.)>.5){
                    // Two-tone rival sails with a contrasting eye.
                    float split=smoothstep(-.02,.02,uv.x+uv.y*.15);
                    c=mix(base,ivory,split*.88);
                    float eye=1.-smoothstep(.15,.19,length(vec2(uv.x,uv.y+.06)));
                    c=mix(c,kind.x==5.?ink:gold,eye);
                    float edge=1.-smoothstep(.008,.020,x);
                    float cross=1.-smoothstep(.008,.020,abs(y+.2-.3*x*x));
                    c=mix(c,vec3(.31,.16,.08),max(edge,cross)*.78);
                    c*=diffuse*sunlight;
                }else{
                    float stripe=y-.82*x;
                    float bandA=smoothstep(-.66,-.63,stripe)*(1.-smoothstep(-.36,-.33,stripe));
                    float bandB=smoothstep(.15,.18,stripe);
                    float ivoryMask=max(bandA,bandB);
                    c=mix(c,ivory,ivoryMask);
                    c=mix(c,base,smoothstep(.33,.36,stripe));
                    float center=1.-smoothstep(.27,.31,x+abs(y));
                    c=mix(c,kind.x==2.?ink:gold,center);
                    float trim=1.-smoothstep(.018,.038,abs(stripe+.7));
                    c=mix(c,gold,trim);
                    float edge=1.-smoothstep(.008,.020,x);
                    float cross=1.-smoothstep(.008,.020,abs(y+.2-.3*x*x));
                    c=mix(c,vec3(.31,.16,.08),max(edge,cross)*.78);
                    float detail=0.;
                    if(quality>.5){
                        float weave=sin(uv.x*390.)*sin(uv.y*390.);
                        detail=.012*weave;
                        c+=base*(rim*.055+pow(max(0.,-dot(n,sunDir)),2.)*.10);
                    }
                    c*=diffuse*sunlight*(.988+detail);
                }
                float haze=smoothstep(760.,1900.,vDepth)*.38;
                c=mix(c,hazeColor,haze);
                gl_FragColor=vec4(max(c,0.),1.);
            }
        """
    }
}
