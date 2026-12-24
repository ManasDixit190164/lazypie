package com.lazypie

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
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

internal data class AirFrame(
    val lens:Viewport=Viewport(), val time:Float=0f, val dusk:Boolean=false,
    val dart:Boolean=false, val x:Float=200f, val y:Float=235f, val bank:Float=-.25f,
    val range:Float=280f, val duel:Boolean=false, val rx:Float=0f, val ry:Float=0f,
    val loose:Boolean=false, val gate:Boolean=false, val gx:Float=0f, val gy:Float=0f, val skin:Int=0
)

internal class Rooftop(private val context:Context):GLSurfaceView.Renderer {
    @Volatile var frame=AirFrame()
    private var ready=false
    private var city=0
    private var sail=0
    private var texture=0
    private val vertices=ByteBuffer.allocateDirect(4500*2*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var clothEnd=0
    private var ringEnd=0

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
        for(i in 0..31)cell(-1f,i/32f,1f,(i+1)/32f)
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
        city=program("""
            attribute vec2 a;
            varying mediump vec2 uv;
            uniform vec4 lens;
            uniform float zoom;
            void main(){
                vec2 p=a*vec2(1.,-1.)*lens.xy*.5/zoom+lens.zw;
                float span=max(985.,max(lens.x/.85+350.,lens.y/.85+145.));
                uv=vec2(.5+min(.115,(span-lens.x-210.)*.45/span),.54)+p/span;
                gl_Position=vec4(a,0.,1.);
            }
        ""","""
            precision mediump float;
            varying mediump vec2 uv;
            uniform sampler2D photo;
            uniform float dusk;
            void main(){
                vec3 rgb=texture2D(photo,uv).rgb;
                float sky=smoothstep(.0,.24,rgb.b-rgb.r);
                vec3 sunset=rgb*vec3(.98,.62,.62)+vec3(.11,.015,.055);
                sunset=mix(sunset,vec3(.19,.19,.44)+uv.y*vec3(.98,.4,.18),sky);
                gl_FragColor=vec4(mix(rgb,sunset,dusk),1.);
            }
        """)
        sail=program(VERTEX,FRAGMENT)
        val ids=IntArray(1)
        glGenTextures(1,ids,0)
        texture=ids[0]
        glBindTexture(GL_TEXTURE_2D,texture)
        for(axis in intArrayOf(GL_TEXTURE_WRAP_S,GL_TEXTURE_WRAP_T))
            glTexParameteri(GL_TEXTURE_2D,axis,GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR)
        val image=BitmapFactory.decodeResource(context.resources,R.drawable.old_delhi)
        GLUtils.texImage2D(GL_TEXTURE_2D,0,image,0)
        image.recycle()
        glEnableVertexAttribArray(0)
    }

    override fun onSurfaceChanged(gl:GL10?,w:Int,h:Int){glViewport(0,0,w,h)}

    override fun onDrawFrame(gl:GL10?){
        if(!ready)return
        val state=frame
        val l=state.lens
        glClear(GL_DEPTH_BUFFER_BIT)
        glVertexAttribPointer(0,2,GL_FLOAT,false,0,vertices)
        fun use(p:Int){
            glUseProgram(p)
            glUniform4f(glGetUniformLocation(p,"lens"),l.w,l.h,l.pan,l.tilt)
            glUniform1f(glGetUniformLocation(p,"zoom"),l.zoom)
        }
        glDisable(GL_DEPTH_TEST)
        use(city)
        glUniform1f(glGetUniformLocation(city,"dusk"),if(state.dusk)1f else 0f)
        glDrawArrays(GL_TRIANGLES,0,6)
        glEnable(GL_DEPTH_TEST)
        use(sail)
        val pose=glGetUniformLocation(sail,"pose")
        val kind=glGetUniformLocation(sail,"kind")
        glUniform1f(glGetUniformLocation(sail,"t"),state.time)
        fun fly(x:Float,y:Float,z:Float,angle:Float,design:Float){
            glUniform4f(pose,x-200,y-400,z,angle)
            glUniform2f(kind,design,0f)
            glDrawArrays(GL_TRIANGLES,6,clothEnd-6)
            glUniform2f(kind,design,2f)
            glDrawArrays(GL_TRIANGLES,ringEnd,vertices.limit()/2-ringEnd)
        }
        val t=state.time
        for(i in 0..4){
            val phase=t*.41f+i*3.7f
            fly(-65f+i*131+sin(phase)*52,228f+(i*97%154)+cos(phase*.73f)*44,
                1400f+i*198,sin(phase)*.55f,3f+i%3)
        }
        if(state.gate){
            glUniform4f(pose,state.gx-200,state.gy-400,520f,0f)
            glUniform2f(kind,0f,1f)
            glDrawArrays(GL_TRIANGLES,clothEnd,ringEnd-clothEnd)
        }
        if(state.duel)fly(state.rx,state.ry,635f+sin(t)*60,
            if(state.loose)t*3 else -.45f*cos(t),2f)
        glUniform1f(glGetUniformLocation(sail,"skin"),state.skin.toFloat())
        fly(state.x,state.y,state.range,state.bank,if(state.dart)1f else 0f)
    }

    companion object {
        // Perspective in a positive-Z camera space. The flight bearings are independent
        // of the reel distance, so the projected tether and steering agree at any zoom.
        const val VERTEX="""
            attribute vec2 a;
            uniform vec4 pose,lens;
            uniform mediump float t; uniform float zoom;
            uniform mediump vec2 kind;
            varying mediump vec2 uv;
            varying mediump float light;
            mat2 rot(float b){return mat2(cos(b),sin(b),-sin(b),cos(b));}
            void main(){
                float phase=t*3.4+kind.x*2.;
                vec3 p;
                light=1.;
                if(kind.y==1.){
                    float b=a.x*6.283185;
                    p=vec3(cos(b),sin(b),0.)*(28.+a.y*5.);
                    p.xz=rot(.22*sin(t))*p.xz;
                    uv=a;
                }else{
                    float width=kind.x==1.?29.:39.;
                    float side=1.-abs(a.y);
                    float bow=side*(1.-a.x*a.x);
                    p=vec3(width*a.x*side,a.y*44.+4.*abs(a.x)*side,
                        -10.*bow+sin(phase+5.*a.y)*abs(a.x)*2.);
                    uv=p.xy/vec2(width,44.);
                    light=.89+.11*bow+.1*a.x+.055*sin(phase+a.y*5.);
                    if(kind.y==2.){
                        p=vec3(a.x*(1.5+1.4*a.y)+a.y*11.*sin(phase-8.*a.y),
                            44.+a.y*49.,a.y*9.);
                        uv=a;
                    }
                    p.yz=rot(.28+.17*sin(phase*.57))*p.yz;
                    p.xz=rot(.31*sin(phase*.75)-.37*pose.w)*p.xz;
                    p.xy=rot(pose.w)*p.xy;
                }
                p+=vec3(pose.xy*pose.z/520.,pose.z);
                vec2 xy=(p.xy*520.-lens.zw*p.z)*zoom;
                gl_Position=vec4(xy*vec2(2.,-2.)/lens.xy,1.02*p.z-60.,p.z);
            }
        """
        const val FRAGMENT="""
            uniform mediump float skin;
            precision mediump float;
            varying mediump vec2 uv;
            varying mediump float light;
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
                if(kind.x<1.5){
                    if(skin==1.)base=vec3(.0,.45,.43);
                    if(skin==2.)base=vec3(.82,.05,.33);
                    if(skin==3.)base=vec3(.09,.25,.88);
                }
                vec3 c=base;
                if(kind.y==1.){
                    c=uv.y<.2?ink:(fract(uv.x*8.-t*.5)<.27?gold:ivory);
                }else if(kind.y==2.){
                    c=fract(y*5.)<.23?gold:base;
                }else{
                    float stripe=y-.82*x;
                    if((stripe>-.65&&stripe<-.35)||stripe>.16)c=ivory;
                    if(stripe>.34)c=base;
                    if(x+abs(y)<.29)c=kind.x==2.?ink:gold;
                    if(abs(stripe+.7)<.028)c=gold;
                    if(x<.012||abs(y+.2-.3*x*x)<.014)c=vec3(.31,.16,.08);
                    c*=.986+.014*cos(uv.x*112.+y*29.);
                }
                gl_FragColor=vec4(c*light,1.);
            }
        """
    }
}
