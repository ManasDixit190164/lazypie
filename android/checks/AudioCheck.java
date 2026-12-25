import com.lazypie.KiteSynth;
import java.util.Arrays;

// Run the same way as FlightCheck. Renders Windward's sound offline and checks levels.
class AudioCheck {
    static final int RATE = 48000;

    static float[] render(KiteSynth s, float seconds) {
        float[] out = new float[(int) (seconds * RATE)];
        for (int i = 0; i < out.length; i += 256) s.render(out, i, Math.min(256, out.length - i));
        return out;
    }

    static double rms(float[] a, int from) {
        double sum = 0;
        for (int i = from; i < a.length; i++) sum += a[i] * a[i];
        return Math.sqrt(sum / (a.length - from));
    }

    static double loudest(float[] a, int window) {
        double best = 0;
        for (int from = 0; from + window <= a.length; from += window / 2) {
            double sum = 0;
            for (int i = from; i < from + window; i++) sum += a[i] * a[i];
            best = Math.max(best, Math.sqrt(sum / window));
        }
        return best;
    }

    static double peak(float[] a) {
        double p = 0;
        for (float v : a) p = Math.max(p, Math.abs(v));
        return p;
    }

    static KiteSynth synth(boolean effects, boolean music) {
        KiteSynth s = new KiteSynth(RATE);
        s.setEffects(effects);
        s.setMusic(music);
        return s;
    }

    public static void main(String[] args) {
        int settle = RATE * 2;

        float[] quiet = render(synth(false, false), 4);
        assert rms(quiet, settle) < 1e-4 : "silence " + rms(quiet, settle);

        float[] music = render(synth(false, true), 24);
        double musicRms = rms(music, settle);
        assert musicRms > .008 && musicRms < .08 && peak(music) < .5 : "music " + musicRms + " " + peak(music);

        float[] menu = render(synth(true, false), 8);
        double menuRms = rms(menu, settle);
        assert menuRms > .004 && menuRms < .06 : "menu wind " + menuRms;

        KiteSynth calm = synth(true, false);
        calm.setFlying(true); calm.setWind(.1f); calm.setGust(0); calm.setTurbulence(.05f);
        double calmRms = rms(render(calm, 8), settle);

        KiteSynth stormy = synth(true, false);
        stormy.setFlying(true); stormy.setWind(1); stormy.setGust(1); stormy.setTurbulence(1); stormy.setTension(.9f);
        float[] storm = render(stormy, 8);
        double stormRms = rms(storm, settle);
        assert stormRms > calmRms * 1.8 && stormRms < .2 && peak(storm) < .9 : "wind calm " + calmRms + " storm " + stormRms;

        KiteSynth reel = synth(true, false);
        reel.setFlying(true); reel.setWind(.1f); reel.setReel(1);
        double reelRms = rms(render(reel, 6), settle);
        assert reelRms > calmRms : "reel " + reelRms + " calm " + calmRms;

        KiteSynth rub = synth(true, false);
        rub.setFlying(true); rub.setWind(.1f); rub.setRub(1);
        double rubRms = rms(render(rub, 6), settle);
        assert rubRms > calmRms : "rub " + rubRms;

        KiteSynth all = synth(true, true);
        all.setFlying(true); all.setWind(.8f); all.setGust(.8f); all.setTurbulence(.8f); all.setTension(.8f); all.setRub(1); all.setReel(1);
        render(all, 2);
        int loud = 0;
        double effectPeak = 0;
        for (int sound = KiteSynth.TAP; sound <= KiteSynth.YANK; sound++) {
            // Thunder is checked on its own below, because it arrives after the flash.
            if (sound == KiteSynth.THUNDER) continue;
            all.trigger(sound);
            all.trigger(KiteSynth.CUT);
            float[] burst = render(all, 1.2f);
            effectPeak = Math.max(effectPeak, peak(burst));
            for (float v : burst) if (Math.abs(v) > .9f) loud++;
        }
        assert effectPeak > .1 && effectPeak < .99 && loud < RATE / 100 : "effects peak " + effectPeak + " loud " + loud;

        // Rain is a soft hiss under the wind; thunder follows the flash without clipping.
        KiteSynth wet = synth(true, false);
        wet.setFlying(true); wet.setWind(.1f); wet.setRain(1);
        float[] rain = render(wet, 8);
        double rainRms = rms(rain, settle);
        assert rainRms > calmRms * 1.1 && rainRms < .08 && peak(rain) < .6 : "rain " + rainRms + " peak " + peak(rain);

        KiteSynth stormSky = synth(true, true);
        stormSky.setFlying(true); stormSky.setWind(.4f); stormSky.setGust(.4f); stormSky.setRain(1);
        render(stormSky, 3);
        // Loudness in 50 ms windows, so single rain drops do not count as thunder.
        double bed = loudest(render(stormSky, 3), RATE / 20);
        double thunderPeak = 1;
        int thunderLoud = 0;
        for (int i = 0; i < 6; i++) {
            stormSky.trigger(KiteSynth.THUNDER);
            float[] boom = render(stormSky, 3.5f);
            // Nothing extra in the first 0.2 s: the sound arrives after the lightning.
            double early = loudest(Arrays.copyOf(boom, RATE / 5), RATE / 20);
            assert early < bed * 1.3 : "thunder too early " + early + " bed " + bed;
            // Every clap stands out from the rain and wind.
            thunderPeak = Math.min(thunderPeak, loudest(boom, RATE / 20));
            for (float v : boom) if (Math.abs(v) > .9f) thunderLoud++;
            assert peak(boom) < .9 : "thunder peak " + peak(boom);
            // Let the rumble die away before the next clap.
            render(stormSky, 5);
        }
        assert thunderPeak > bed * 1.5 && thunderLoud == 0 : "quietest thunder " + thunderPeak + " bed " + bed + " loud " + thunderLoud;
        KiteSynth dry = synth(false, false);
        dry.setRain(1);
        dry.trigger(KiteSynth.THUNDER);
        assert rms(render(dry, 4), 0) < 1e-4 : "thunder or rain with sound effects off";

        long start = System.nanoTime();
        render(all, 60);
        double seconds = (System.nanoTime() - start) / 1e9;
        assert seconds < 6 : "too slow " + seconds;

        System.out.printf("Music %.3f, menu wind %.3f, calm %.3f, storm %.3f, reel %.3f, rub %.3f, rain %.3f, quietest thunder %.2f over %.2f, effects peak %.2f, 60 s in %.2f s%n",
            musicRms, menuRms, calmRms, stormRms, reelRms, rubRms, rainRms, thunderPeak, bed, effectPeak, seconds);
    }
}
