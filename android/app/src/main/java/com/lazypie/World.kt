package com.lazypie

import kotlin.math.*

/** Times of day for a flight. */
object Daylight {
    const val MORNING=0
    const val DAY=1
    const val EVENING=2
    const val NIGHT=3
    @JvmField val names=arrayOf("Morning","Day","Evening","Night")
}

/** Weather for a flight. Wind and gusts change how the kite flies; rain also brings lightning. */
object Weather {
    const val CLEAR=0
    const val CLOUDY=1
    const val WINDY=2
    const val RAIN=3
    @JvmField val names=arrayOf("Clear","Cloudy","Windy","Rain")
    /** Scale on the swings of the breeze. */
    @JvmStatic fun wind(weather:Int)=when(weather){CLOUDY->.9f;WINDY->1.3f;RAIN->1.15f;else->1f}
    /** Scale on gust strength and turbulence. */
    @JvmStatic fun gusts(weather:Int)=when(weather){CLOUDY->.85f;WINDY->1.5f;RAIN->1.3f;else->1f}
}

/**
 * Rooftops to fly from. The first four are photos of Indian cities with a live sky, so time
 * of day and weather change them. The 360° places keep the light they were photographed in.
 */
object Places {
    const val DELHI=0
    const val JAIPUR=1
    const val JODHPUR=2
    const val VARANASI=3
    const val CITY=4
    const val COAST=5
    const val SUNSET=6
    const val COUNT=7
    @JvmField val names=arrayOf("Old Delhi","Jaipur","Jodhpur","Varanasi","City roof","Coast","Sunset")
    @JvmStatic fun photo(place:Int)=place in DELHI..VARANASI
    @JvmStatic fun nativeTime(place:Int)=if(place==SUNSET)Daylight.EVENING else Daylight.DAY

    /** Photo placement in world units: left, top, width, height and the median skyline. */
    @JvmField val frames=arrayOf(
        floatArrayOf(-430f,-45f,940f,940f,454f),
        floatArrayOf(-160f,-12f,720f,846.5f,398f),
        floatArrayOf(-160f,-20f,720f,920f,395f),
        floatArrayOf(-160f,260f,720f,777.7f,340f))
    /** Distant haze in each photo. The sky meets the skyline in this color. */
    @JvmField val haze=arrayOf(
        floatArrayOf(.86f,.79f,.77f),
        floatArrayOf(.67f,.76f,.89f),
        floatArrayOf(.72f,.72f,.72f),
        floatArrayOf(.81f,.81f,.83f))
    /** Plaster of the player's own parapet: cream, pink, Jodhpur blue and whitewash. */
    @JvmField val walls=arrayOf(
        floatArrayOf(.80f,.70f,.56f),
        floatArrayOf(.80f,.52f,.44f),
        floatArrayOf(.36f,.50f,.76f),
        floatArrayOf(.83f,.78f,.66f))
    /** World y of the top of the player's parapet. Always above the bottom of every photo. */
    const val WALL_TOP=792f
}

class Scene(@JvmField val place:Int,@JvmField val time:Int,@JvmField val weather:Int){
    override fun equals(other:Any?)=other is Scene&&other.place==place&&other.time==time&&other.weather==weather
    override fun hashCode()=(place*7+time)*7+weather
}

object Scenes {
    private val early=arrayOf(
        Scene(Places.JAIPUR,Daylight.DAY,Weather.CLEAR),
        Scene(Places.DELHI,Daylight.MORNING,Weather.CLEAR),
        Scene(Places.VARANASI,Daylight.DAY,Weather.CLOUDY),
        Scene(Places.JODHPUR,Daylight.EVENING,Weather.CLEAR),
        Scene(Places.DELHI,Daylight.DAY,Weather.WINDY),
        Scene(Places.JAIPUR,Daylight.EVENING,Weather.CLOUDY),
        Scene(Places.VARANASI,Daylight.NIGHT,Weather.CLEAR),
        Scene(Places.JODHPUR,Daylight.DAY,Weather.RAIN))

    /** Each Kite Battle level has its own Indian rooftop, time of day and weather. */
    @JvmStatic fun forLevel(level:Int):Scene{
        if(level in 1..early.size)return early[level-1]
        val r=java.util.Random(level*40503L+11L)
        val place=r.nextInt(4)
        val t=r.nextInt(100)
        val time=when{t<20->Daylight.MORNING;t<55->Daylight.DAY;t<80->Daylight.EVENING;else->Daylight.NIGHT}
        val w=r.nextInt(100)
        val weather=when{w<45->Weather.CLEAR;w<68->Weather.CLOUDY;w<88->Weather.WINDY;else->Weather.RAIN}
        return Scene(place,time,weather)
    }

    /** Applies the player's choices; -1 keeps the automatic choice. 360° places keep their own light. */
    @JvmStatic fun pick(place:Int,time:Int,weather:Int,auto:Scene):Scene{
        val p=if(place in 0 until Places.COUNT)place else auto.place
        val t=if(!Places.photo(p))Places.nativeTime(p) else if(time in 0..3)time else auto.time
        val w=if(weather in 0..3)weather else auto.weather
        return Scene(p,t,w)
    }

    /** "Jaipur · Evening · Windy". */
    @JvmStatic fun describe(s:Scene):String{
        val parts=ArrayList<String>(3)
        parts.add(Places.names[s.place])
        if(Places.photo(s.place))parts.add(Daylight.names[s.time])
        parts.add(Weather.names[s.weather])
        return parts.joinToString("  ·  ")
    }
}

/** Kites flown from far rooftops behind the action. Shared by the renderer and the canvas. */
object Crowd {
    const val STRIDE=7
    @JvmStatic fun count(quality:Int)=when(quality){0->3;1->4;else->5}
    /** Writes x, y, depth, angle, design, anchor x and anchor y of background kite [i]. */
    @JvmStatic fun kite(i:Int,t:Float,out:FloatArray,o:Int=0){
        val phase=t*.41f+i*3.7f
        out[o]=-65f+i*131+sin(phase)*52
        out[o+1]=228f+(i*97%154)+cos(phase*.73f)*44
        out[o+2]=1400f+i*198
        out[o+3]=sin(phase)*.55f
        out[o+4]=3f+i%5
        out[o+5]=-48f+i*131+(i*29%40)
        out[o+6]=486f+(i*17%26)
    }
}

/**
 * Sky, light and grading for one scene. The renderer fills one of these when the scene changes
 * and the canvas reads [people] and [lanterns]. Colors are linear 0..1 RGB.
 */
class Look {
    // Photo grade: mix(gray, rgb, saturation) * tint + lift.
    @JvmField val tint=FloatArray(3)
    @JvmField val lift=FloatArray(3)
    @JvmField var saturation=1f
    @JvmField val zenith=FloatArray(3)
    @JvmField val horizon=FloatArray(3)
    /** Sun or moon: world x, world y, disc radius and disc strength. */
    @JvmField val sun=FloatArray(4)
    @JvmField val sunColor=FloatArray(3)
    @JvmField var glow=0f
    @JvmField var cover=.6f
    @JvmField var density=.6f
    /** Cloud drift in texture widths per second. */
    @JvmField var cloudSpeed=.004f
    @JvmField val cloudLit=FloatArray(3)
    @JvmField val cloudShade=FloatArray(3)
    @JvmField var stars=0f
    /** How much distant rooftops fade into the horizon color. */
    @JvmField var haze=.42f
    @JvmField var rain=0f
    // Kite lighting.
    @JvmField val sunDir=FloatArray(3)
    @JvmField val light=FloatArray(3)
    @JvmField val hazeColor=FloatArray(3)
    /** Brightness for people and props drawn over the scene. */
    @JvmField var people=1f
    /** Night flights hang small lanterns under the kites. */
    @JvmField var lanterns=false
    @JvmField var place=-1
    @JvmField var time=-1
    @JvmField var weather=-1

    private fun v(a:FloatArray,r:Float,g:Float,b:Float){a[0]=r;a[1]=g;a[2]=b}
    private fun mul(a:FloatArray,r:Float,g:Float,b:Float){a[0]*=r;a[1]*=g;a[2]*=b}
    private fun toward(a:FloatArray,r:Float,g:Float,b:Float,k:Float){
        a[0]+=(r-a[0])*k;a[1]+=(g-a[1])*k;a[2]+=(b-a[2])*k
    }

    fun set(place:Int,time:Int,weather:Int){
        this.place=place;this.time=time;this.weather=weather
        val photo=Places.photo(place)
        val t=if(photo)time.coerceIn(0,3) else Places.nativeTime(place)
        val skyline=if(photo)Places.frames[place][4] else 450f
        lanterns=false;stars=0f
        when(t){
            Daylight.MORNING->{
                v(tint,1f,.93f,.84f);v(lift,.012f,.018f,.034f);saturation=.92f
                v(zenith,.30f,.50f,.80f);v(sunColor,1f,.80f,.52f);glow=.55f
                sun[0]=-70f;sun[1]=skyline-150f;sun[2]=24f;sun[3]=1f
                v(cloudLit,1f,.90f,.80f);v(cloudShade,.56f,.58f,.68f)
                v(sunDir,-.75f,.35f,.56f);v(light,1.04f,.92f,.80f);people=.92f
            }
            Daylight.EVENING->{
                v(tint,1.07f,.80f,.62f);v(lift,.02f,.006f,.03f);saturation=1.06f
                v(zenith,.16f,.18f,.40f);v(sunColor,1f,.52f,.22f);glow=.9f
                sun[0]=440f;sun[1]=skyline-60f;sun[2]=34f;sun[3]=1f
                v(cloudLit,1f,.62f,.42f);v(cloudShade,.36f,.26f,.36f)
                v(sunDir,.72f,.22f,.62f);v(light,1.12f,.76f,.54f);people=.78f
            }
            Daylight.NIGHT->{
                v(tint,.16f,.20f,.32f);v(lift,.004f,.006f,.016f);saturation=.5f
                v(zenith,.012f,.026f,.07f);v(sunColor,.75f,.82f,1f);glow=.18f
                sun[0]=290f;sun[1]=skyline-440f;sun[2]=13f;sun[3]=.95f
                v(cloudLit,.16f,.18f,.26f);v(cloudShade,.05f,.06f,.10f)
                // Moonlight and the glow of the city keep the kites readable.
                stars=1f;v(sunDir,.3f,.65f,.7f);v(light,.56f,.62f,.82f)
                people=.45f;lanterns=true
            }
            else->{
                v(tint,1f,1f,1f);v(lift,0f,0f,0f);saturation=1f
                v(zenith,.19f,.42f,.80f);v(sunColor,1f,.96f,.86f);glow=.3f
                sun[0]=90f;sun[1]=skyline-700f;sun[2]=22f;sun[3]=1f
                v(cloudLit,.98f,.98f,.98f);v(cloudShade,.62f,.66f,.74f)
                v(sunDir,-.42f,.62f,.78f);v(light,1f,1f,1f);people=1f
            }
        }
        if(!photo){
            // 360° places: the panorama has its own sky, so only the kite light follows the place.
            when(place){
                Places.COAST->{v(sunDir,.45f,.55f,.75f);v(light,.95f,1f,1.05f)}
                Places.SUNSET->{v(sunDir,-.65f,.22f,.62f);v(light,1.12f,.78f,.55f)}
                else->{v(sunDir,-.42f,.62f,.78f);v(light,1f,1f,1f)}
            }
            v(tint,1f,1f,1f);v(lift,0f,0f,0f);saturation=1f
            if(place==Places.SUNSET)v(tint,1.03f,.93f,.88f)
            people=if(place==Places.SUNSET).8f else 1f
        }
        val bright=when(t){Daylight.MORNING->.9f;Daylight.EVENING->.6f;Daylight.NIGHT->.14f;else->1f}
        cover=.62f;density=.55f;cloudSpeed=.004f;haze=.42f;rain=0f
        when(weather){
            Weather.CLOUDY->{
                mul(tint,.88f,.90f,.95f);saturation*=.82f
                val g=(zenith[0]*.3f+zenith[1]*.59f+zenith[2]*.11f)*1.1f+.06f*bright
                toward(zenith,g,g*1.02f,g*1.06f,.55f)
                cover=.44f;density=.92f;glow*=.45f;sun[3]*=.3f;stars*=.2f
                mul(light,.86f,.88f,.92f);haze=.55f
            }
            Weather.WINDY->{
                mul(tint,1.02f,.98f,.92f);saturation*=.92f
                cover=.52f;density=.75f;cloudSpeed=.02f;haze=.6f
            }
            Weather.RAIN->{
                mul(tint,.60f,.64f,.70f);saturation*=.66f
                toward(zenith,.30f*bright,.33f*bright,.37f*bright,.85f)
                v(cloudLit,.46f*bright,.49f*bright,.54f*bright);v(cloudShade,.22f*bright,.24f*bright,.28f*bright)
                cover=.26f;density=1f;cloudSpeed=.012f;glow*=.12f;sun[3]=0f;stars=0f
                mul(light,.64f,.68f,.74f);haze=.7f;rain=1f;people*=.8f
            }
        }
        if(photo){
            // The sky meets the skyline in the graded color of the photo's own haze.
            val h=Places.haze[place]
            val gray=h[0]*.2126f+h[1]*.7152f+h[2]*.0722f
            for(i in 0..2)horizon[i]=max(0f,(gray+(h[i]-gray)*saturation)*tint[i]+lift[i])
            if(t==Daylight.NIGHT){horizon[0]+=.07f;horizon[1]+=.04f;horizon[2]+=.025f}
            for(i in 0..2)hazeColor[i]=horizon[i]
        }else{
            v(horizon,.58f,.74f,.84f);v(zenith,.2f,.42f,.8f)
            if(place==Places.SUNSET)v(hazeColor,.45f,.19f,.24f) else v(hazeColor,.58f,.74f,.84f)
            if(weather==Weather.RAIN)mul(hazeColor,.7f,.72f,.76f)
        }
        val n=sqrt(sunDir[0]*sunDir[0]+sunDir[1]*sunDir[1]+sunDir[2]*sunDir[2])
        for(i in 0..2)sunDir[i]/=n
    }
}
