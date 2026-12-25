package com.lazypie

import kotlin.math.*

/**
 * Procedural mono mixer for Windward: a soft ambient music bed with occasional bells,
 * wind that follows the simulated breeze, sail flutter, a faint line hum, reel clicks,
 * line friction, rain, thunder and short one-shot effects. Pure Kotlin so it can be
 * checked on a JVM.
 */
class KiteSynth(private val rate:Int) {
    var effects=true
    var music=true
    var flying=false
    /** Breeze strength 0..1. */
    var wind=.2f
    var gust=0f
    var turbulence=0f
    var tension=0f
    var reel=0
    /** Line friction while lines are crossed, 0..1. */
    var rub=0f
    /** How close the player's kite is, 0..1. */
    var near=.5f
    /** Rain on the rooftops, 0..1. */
    var rain=0f

    private class Voice {
        var active=false
        var delay=0
        var age=0
        var attack=1
        var freq=0f; var freqMul=1f; var glide=0
        var amp=0f; var env=1f; var decayMul=.999f
        var partial=0f; var ratio=2.76f
        var p0=0f; var p1=0f
        var noise=0f; var highpass=false
        var lp=0f; var color=.3f; var colorTarget=.3f; var colorRate=0f
        var musicBus=false
    }

    private val inv=1f/rate
    private val voices=Array(28){Voice()}
    private var clock=0.0
    private var seed=0x2545F491
    private val padPhase=Array(4){FloatArray(8)}
    private var padLp=0f
    private var bellTimer=1.5f
    private var lfoA=0f; private var lfoB=0f; private var breath=0f
    private var w1=0f; private var w2=0f; private var w3=0f
    private var fA=0f; private var fB=0f; private var flutter=0f
    private var hum=0f; private var humVibrato=0f
    private var rbA=0f; private var rbB=0f; private var rubPhase=0f
    private var ratchet=0f; private var click=0f; private var clickLp=0f
    private val clickDecay=exp(-1.0/(.0025*rate)).toFloat()
    private var rn1=0f; private var rn2=0f; private var drop=0f; private var dropLp=0f
    private val dropDecay=exp(-1.0/(.004*rate)).toFloat()
    private var start=0f

    // Smoothed controls.
    private var gMusic=0f; private var gFx=0f; private var gFly=0f
    private var sWind=0f; private var sGust=0f; private var sTurb=0f
    private var sTension=0f; private var sRub=0f; private var sNear=.5f; private var sRain=0f
    private var windColor=.03f; private var windNorm=1f; private var control=0

    fun trigger(sound:Int){
        when(sound){
            TAP->tone(1250f,amp=.07f,decay=.035f)
            CUT->{
                snap(.30f)
                tone(1900f,to=420f,glide=.16f,amp=.15f,decay=.2f)
                tone(880f,amp=.13f,decay=.55f,partial=.3f,delay=.10f)
                tone(1318.5f,amp=.11f,decay=.6f,partial=.3f,delay=.20f)
            }
            LOST->{
                snap(.26f)
                tone(720f,to=160f,glide=.6f,amp=.15f,decay=.55f)
                tone(220f,amp=.10f,decay=.7f,partial=.2f,delay=.25f)
            }
            CATCH->{
                tone(1108.7f,amp=.11f,decay=.45f,partial=.25f)
                tone(1318.5f,amp=.11f,decay=.45f,partial=.25f,delay=.07f)
                tone(1760f,amp=.10f,decay=.5f,partial=.25f,delay=.14f)
            }
            MISS->{
                tone(190f,to=120f,glide=.1f,amp=.15f,decay=.09f)
                snap(.06f)
            }
            GATE->{
                tone(1568f,amp=.11f,decay=.5f,partial=.3f)
                tone(2349.3f,amp=.06f,decay=.35f,delay=.06f)
            }
            WIN->{
                val notes=floatArrayOf(587.33f,739.99f,880f,1174.66f)
                for(i in notes.indices)tone(notes[i],amp=.12f,decay=.9f,partial=.25f,delay=i*.12f)
            }
            FAIL->{
                tone(440f,amp=.11f,decay=.7f,partial=.15f)
                tone(349.23f,amp=.11f,decay=.9f,partial=.15f,delay=.32f)
            }
            LAUNCH->whoosh(.09f)
            START->{
                tone(659.25f,amp=.09f,decay=.6f,partial=.2f)
                tone(987.77f,amp=.07f,decay=.6f,partial=.2f,delay=.1f)
            }
            THUNDER->{
                // Sound travels slower than light: the rumble follows the flash.
                val delay=.25f+random01()*1.1f
                crack(.09f,delay)
                rumble(.2f,delay+.03f)
            }
            SLICE->{
                snap(.22f)
                tone(2600f,to=900f,glide=.12f,amp=.12f,decay=.15f)
            }
            HOOK->{
                tone(880f,amp=.09f,decay=.18f,partial=.2f)
                tone(1318.5f,amp=.09f,decay=.28f,partial=.2f,delay=.06f)
            }
            SNAG->{
                // Line grinding on metal: a sharp scrape and a short crackle.
                snap(.16f)
                tone(3200f,to=2400f,glide=.05f,amp=.06f,decay=.08f)
                crack(.05f,.02f)
            }
            FIREWORK->{
                crack(.10f,0f)
                rumble(.10f,.02f)
                tone(2093f,amp=.04f,decay=.3f,partial=.4f,delay=.1f)
            }
            STREAK->{
                val notes=floatArrayOf(783.99f,987.77f,1174.66f,1567.98f)
                for(i in notes.indices)tone(notes[i],amp=.10f,decay=.9f,partial=.3f,delay=i*.08f)
            }
            FAR_CUT->{
                snap(.08f)
                tone(1500f,to=500f,glide=.14f,amp=.05f,decay=.18f)
            }
            YANK->{
                whoosh(.12f)
                snap(.08f)
            }
        }
    }

    // Noise voices are normalised to unit loudness, so [amp] is close to the output level.
    // Phone speakers barely play below 150 Hz; the rumble sits just above that.
    private fun crack(amp:Float,delay:Float){
        val v=voice()?:return
        v.active=true;v.musicBus=false;v.delay=(delay*rate).toInt();v.age=0;v.attack=max(1,(.003f*rate).toInt())
        v.freq=0f;v.amp=amp;v.env=1f;v.decayMul=exp(-1.0/(.12*rate)).toFloat()
        v.partial=0f;v.noise=1f;v.highpass=false;v.lp=0f;v.color=.25f;v.colorTarget=.06f;v.colorRate=10f/rate
    }

    private fun rumble(amp:Float,delay:Float){
        val v=voice()?:return
        v.active=true;v.musicBus=false;v.delay=(delay*rate).toInt();v.age=0;v.attack=(.12f*rate).toInt()
        v.freq=0f;v.amp=amp;v.env=1f;v.decayMul=exp(-1.0/(1.6*rate)).toFloat()
        v.partial=0f;v.noise=1f;v.highpass=false;v.lp=0f;v.color=.04f;v.colorTarget=.015f;v.colorRate=1f/rate
    }

    private fun voice():Voice?{
        for(v in voices)if(!v.active)return v
        return null
    }

    private fun tone(freq:Float,to:Float=freq,glide:Float=0f,amp:Float,decay:Float,
                     partial:Float=0f,delay:Float=0f,musicBus:Boolean=false){
        val v=voice()?:return
        v.active=true;v.musicBus=musicBus
        v.delay=(delay*rate).toInt();v.age=0;v.attack=max(1,(.004f*rate).toInt())
        v.freq=freq;v.glide=(glide*rate).toInt()
        v.freqMul=if(v.glide>0)exp(ln(to/freq)/v.glide) else 1f
        v.amp=amp;v.env=1f;v.decayMul=exp(-1.0/(decay*rate)).toFloat()
        v.partial=partial;v.ratio=2.76f;v.p0=0f;v.p1=0f;v.noise=0f
    }

    private fun snap(amp:Float){
        val v=voice()?:return
        v.active=true;v.musicBus=false;v.delay=0;v.age=0;v.attack=1
        v.freq=0f;v.amp=amp;v.env=1f;v.decayMul=exp(-1.0/(.022*rate)).toFloat()
        v.partial=0f;v.noise=1f;v.highpass=true;v.lp=0f;v.color=.35f;v.colorTarget=.35f;v.colorRate=0f
    }

    private fun whoosh(amp:Float){
        val v=voice()?:return
        v.active=true;v.musicBus=false;v.delay=0;v.age=0;v.attack=(.12f*rate).toInt()
        v.freq=0f;v.amp=amp;v.env=1f;v.decayMul=exp(-1.0/(.35*rate)).toFloat()
        v.partial=0f;v.noise=1f;v.highpass=false;v.lp=0f;v.color=.01f;v.colorTarget=.2f
        v.colorRate=4f/rate
    }

    private fun white():Float{
        var s=seed
        s=s xor (s shl 13); s=s xor (s ushr 17); s=s xor (s shl 5)
        seed=s
        return s*(1f/2147483648f)
    }

    private fun random01()=(white()+1f)*.5f

    private fun sine(phase:Float):Float{
        val p=phase*TABLE_SIZE
        val i=p.toInt()
        val f=p-i
        val a=TABLE[i and (TABLE_SIZE-1)]
        return a+(TABLE[(i and (TABLE_SIZE-1))+1]-a)*f
    }

    private fun wrap(p:Float)=if(p>=1f)p-floor(p) else p

    private fun updateControls(){
        // Recomputed every 32 samples; cheap enough and smooth to the ear.
        val k=.02f
        gMusic+=((if(music)(if(flying).7f else 1f) else 0f)-gMusic)*k
        gFx+=((if(effects)1f else 0f)-gFx)*k
        gFly+=((if(effects&&flying)1f else 0f)-gFly)*k
        val windTarget=if(flying)(wind*.75f+gust*.25f).coerceIn(0f,1f) else .22f
        sWind+=(windTarget-sWind)*k
        sGust+=(gust.coerceIn(0f,1f)-sGust)*k
        sTurb+=(turbulence.coerceIn(0f,1f)-sTurb)*k
        sTension+=(tension.coerceIn(0f,1f)-sTension)*k
        sRub+=(rub.coerceIn(0f,1f)-sRub)*.08f
        sNear+=(near.coerceIn(0f,1f)-sNear)*k
        sRain+=(rain.coerceIn(0f,1f)-sRain)*k*.5f
        windColor=.012f+.07f*(sGust*.6f+sWind*.4f)
        windNorm=1f/(.3f*sqrt(windColor))
    }

    private fun chord(c:Int,gain:Float):Float{
        if(gain<=0f)return 0f
        val notes=CHORDS[c]; val ph=padPhase[c]
        var s=0f
        for(n in 0 until 4){
            val f=notes[n]
            val p0=wrap(ph[n*2]+f*1.0012f*inv); ph[n*2]=p0
            val p1=wrap(ph[n*2+1]+f*.9988f*inv); ph[n*2+1]=p1
            s+=(sine(p0)+sine(p1)+.18f*sine(wrap(p0*2f)))/(1f+n*.3f)
        }
        return s*gain
    }

    private fun next():Float{
        if(control==0)updateControls()
        control=(control+1) and 31
        clock+=inv
        val noise=white()
        var mix=0f

        if(gMusic>.0005f){
            val bar=clock/8.0
            val c=(bar.toLong()%4).toInt()
            val local=((bar-floor(bar))*8.0).toFloat()
            val fade=(local/2.5f).coerceIn(0f,1f).let{it*it*(3f-2f*it)}
            var pad=chord(c,fade)
            if(fade<1f)pad+=chord((c+3)%4,1f-fade)
            breath=wrap(breath+.07f*inv)
            pad*=.85f+.15f*sine(breath)
            padLp+=(pad-padLp)*.22f
            mix+=padLp*.024f*gMusic
            bellTimer-=inv
            if(bellTimer<=0f){
                bellTimer=2.2f+random01()*2.6f
                val note=BELLS[(random01()*BELLS.size).toInt().coerceAtMost(BELLS.size-1)]
                tone(note,amp=.035f+random01()*.025f,decay=1.6f,partial=.28f,musicBus=true)
            }
        }

        if(gFx>.0005f){
            w1+=(noise-w1)*windColor; w2+=(w1-w2)*windColor; w3+=(w2-w3)*.0035f
            lfoA=wrap(lfoA+.13f*inv); lfoB=wrap(lfoB+.37f*inv)
            val swell=.75f+.18f*sine(lfoA)+.12f*sine(lfoB)
            mix+=(w2-w3)*windNorm*(.022f+.08f*sWind)*swell*gFx

            if(gFly>.0005f){
                flutter=wrap(flutter+(9f+14f*sTurb+8f*sGust)*inv)
                val e=.5f+.5f*sine(flutter); val e2=e*e
                fA+=(noise-fA)*.16f; fB+=(fA-fB)*.025f
                mix+=(fA-fB)*5.5f*e2*e2*e2*(.04f+.18f*sTurb+.12f*sGust)*(.55f+.45f*sNear)*gFly
                humVibrato=wrap(humVibrato+5f*inv)
                hum=wrap(hum+(380f+420f*sTension)*(1f+.01f*sine(humVibrato))*inv)
                mix+=sine(hum)*(.003f+.007f*sTension*sWind)*gFly
                if(sRub>.002f){
                    rbA+=(noise-rbA)*.45f; rbB+=(rbA-rbB)*.09f
                    rubPhase=wrap(rubPhase+31f*inv)
                    mix+=(rbA-rbB)*4f*sRub*(.55f+.45f*sine(rubPhase))*.08f*gFly
                }
            }
            if(sRain>.002f){
                // Rain: a soft hiss with scattered drops on the rooftops.
                rn1+=(noise-rn1)*.55f; rn2+=(rn1-rn2)*.06f
                if(random01()<sRain*38f*inv)drop=.4f+random01()*.6f
                dropLp+=(noise-dropLp)*.3f
                mix+=((rn1-rn2)*.055f+(noise-dropLp)*drop*.06f)*sRain*gFx
                drop*=dropDecay
            }
            if(reel!=0&&effects){
                ratchet+=(if(reel>0)24f else 16f)*inv
                if(ratchet>=1f){ratchet-=1f;click=1f}
            }
            if(click>.0005f){
                clickLp+=(noise-clickLp)*.2f
                mix+=(noise-clickLp)*click*.17f*gFx
                click*=clickDecay
            }
        }

        for(v in voices){
            if(!v.active)continue
            if(v.delay>0){v.delay--;continue}
            v.age++
            val ramp=if(v.age<v.attack)v.age.toFloat()/v.attack else 1f
            if(v.age>=v.attack)v.env*=v.decayMul
            if(v.glide>0){v.freq*=v.freqMul;v.glide--}
            var s=0f
            if(v.freq>0f){
                v.p0=wrap(v.p0+v.freq*inv)
                s+=sine(v.p0)
                if(v.partial>0f){
                    v.p1=wrap(v.p1+v.freq*v.ratio*inv)
                    s+=v.partial*sine(v.p1)*v.env
                }
            }
            if(v.noise>0f){
                v.color+=(v.colorTarget-v.color)*v.colorRate
                v.lp+=(noise-v.lp)*v.color
                s+=if(v.highpass)(noise-v.lp)*v.noise
                    else v.lp*v.noise*1.73f*sqrt(2f/v.color)
            }
            mix+=s*v.amp*v.env*ramp*(if(v.musicBus)gMusic else gFx)
            if(v.env<.0004f)v.active=false
        }

        if(start<1f)start=min(1f,start+inv/.4f)
        val x=mix*.9f*start
        return if(x>3f)1f else if(x< -3f)-1f else x*(27f+x*x)/(27f+9f*x*x)
    }

    /** Fills [out] with samples in -1..1. */
    fun render(out:FloatArray,offset:Int=0,count:Int=out.size-offset){
        for(i in offset until offset+count)out[i]=next()
    }

    /** Fills [out] with 16-bit PCM. */
    fun render(out:ShortArray){
        for(i in out.indices)out[i]=(next()*32767f).toInt().toShort()
    }

    companion object {
        const val TAP=1
        const val CUT=2
        const val LOST=3
        const val CATCH=4
        const val MISS=5
        const val GATE=6
        const val WIN=7
        const val FAIL=8
        const val LAUNCH=9
        const val START=10
        const val THUNDER=11
        const val SLICE=12
        const val HOOK=13
        const val SNAG=14
        const val FIREWORK=15
        const val STREAK=16
        const val FAR_CUT=17
        const val YANK=18
        private const val TABLE_SIZE=4096
        private val TABLE=FloatArray(TABLE_SIZE+1){sin(it*2.0*PI/TABLE_SIZE).toFloat()}
        // Calm D major colours: D, B minor, G and A, eight seconds each.
        private val CHORDS=arrayOf(
            floatArrayOf(146.83f,220.00f,293.66f,369.99f),
            floatArrayOf(123.47f,185.00f,246.94f,293.66f),
            floatArrayOf(98.00f,146.83f,246.94f,293.66f),
            floatArrayOf(110.00f,164.81f,220.00f,277.18f))
        private val BELLS=floatArrayOf(587.33f,659.25f,739.99f,880f,987.77f,1174.66f)
    }
}
