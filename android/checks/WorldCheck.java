import com.lazypie.*;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

// Run the same way as FlightCheck, from the android folder. Checks places, scene light,
// weather and the tournament ladder.
class WorldCheck {
    static void color(float[] c, float max, String what) {
        for (float v : c) assert !Float.isNaN(v) && v >= 0 && v <= max : what + " " + Arrays.toString(c);
    }

    static float luma(float[] c) {
        return c[0] * .2126f + c[1] * .7152f + c[2] * .0722f;
    }

    static BufferedImage image(String name) throws Exception {
        File file = new File("app/src/main/res/drawable-nodpi/" + name);
        assert file.isFile() : "missing " + file;
        BufferedImage image = ImageIO.read(file);
        assert image != null : "unreadable " + file;
        return image;
    }

    public static void main(String[] args) throws Exception {
        assert Places.names.length == Places.COUNT && Daylight.names.length == 4 && Weather.names.length == 4;
        assert Places.frames.length == 4 && Places.haze.length == 4 && Places.walls.length == 4;
        for (int p = 0; p < Places.COUNT; p++) assert Places.photo(p) == (p <= Places.VARANASI);

        // Each photo fits a 2048 texture, matches the shape of its frame and has a sky mask
        // of the same shape. The frame reaches below the player's parapet.
        String[] photos = {"old_delhi.jpg", "loc_jaipur.jpg", "loc_jodhpur.jpg", "loc_varanasi.jpg"};
        String[] masks = {"loc_delhi_sky.png", "loc_jaipur_sky.png", "loc_jodhpur_sky.png", "loc_varanasi_sky.png"};
        for (int p = 0; p < 4; p++) {
            float[] f = Places.frames[p];
            BufferedImage photo = image(photos[p]), mask = image(masks[p]);
            assert photo.getWidth() <= 2048 && photo.getHeight() <= 2048 : photos[p] + " is too big";
            float shape = f[2] / f[3], photoShape = (float) photo.getWidth() / photo.getHeight();
            float maskShape = (float) mask.getWidth() / mask.getHeight();
            assert Math.abs(shape - photoShape) < .005f : photos[p] + " frame " + shape + " photo " + photoShape;
            assert Math.abs(shape - maskShape) < .01f : masks[p] + " frame " + shape + " mask " + maskShape;
            assert f[1] + f[3] > Places.WALL_TOP : Places.names[p] + " ends above the parapet";
            assert f[4] > f[1] && f[4] < f[1] + f[3] : Places.names[p] + " skyline outside the photo";
        }

        // Weather changes the breeze; clear weather is the baseline.
        assert Weather.wind(Weather.CLEAR) == 1 && Weather.gusts(Weather.CLEAR) == 1;
        assert Weather.wind(Weather.WINDY) > 1 && Weather.gusts(Weather.WINDY) > Weather.gusts(Weather.RAIN);
        assert Weather.gusts(Weather.RAIN) > 1 && Weather.wind(Weather.CLOUDY) < 1 && Weather.gusts(Weather.CLOUDY) < 1;

        // Kite Battle levels: the first eight are fixed, later ones repeat for the same level.
        Set<Scene> firstEight = new HashSet<>();
        for (int level = 1; level <= 8; level++) firstEight.add(Scenes.forLevel(level));
        assert firstEight.size() == 8;
        int[] times = new int[4], weathers = new int[4], places = new int[4];
        for (int level = 1; level <= 400; level++) {
            Scene s = Scenes.forLevel(level);
            assert s.equals(Scenes.forLevel(level));
            assert Places.photo(s.place) && s.time >= 0 && s.time < 4 && s.weather >= 0 && s.weather < 4;
            places[s.place]++; times[s.time]++; weathers[s.weather]++;
        }
        for (int i = 0; i < 4; i++) assert places[i] > 20 && times[i] > 20 && weathers[i] > 20 : "level mix";

        // The player's choices override the level; -1 keeps it. 360° places keep their own light.
        Scene auto = new Scene(Places.JAIPUR, Daylight.EVENING, Weather.WINDY);
        assert Scenes.pick(-1, -1, -1, auto).equals(auto);
        assert Scenes.pick(Places.COUNT, 4, 4, auto).equals(auto);
        assert Scenes.pick(Places.VARANASI, Daylight.NIGHT, -1, auto).equals(new Scene(Places.VARANASI, Daylight.NIGHT, Weather.WINDY));
        assert Scenes.pick(Places.CITY, Daylight.NIGHT, Weather.RAIN, auto).equals(new Scene(Places.CITY, Daylight.DAY, Weather.RAIN));
        assert Scenes.pick(Places.SUNSET, Daylight.MORNING, -1, auto).time == Daylight.EVENING;
        assert Scenes.describe(auto).equals("Jaipur  ·  Evening  ·  Windy") : Scenes.describe(auto);
        assert Scenes.describe(new Scene(Places.COAST, Daylight.DAY, Weather.CLEAR)).equals("Coast  ·  Clear");

        // Every scene gives sane light: colors in range, a unit sun direction, visible people.
        Look look = new Look();
        float[] dayPeople = new float[4];
        for (int p = 0; p < Places.COUNT; p++)
            for (int t = 0; t < 4; t++)
                for (int w = 0; w < 4; w++) {
                    look.set(p, t, w);
                    String what = Places.names[p] + " " + Daylight.names[t] + " " + Weather.names[w];
                    color(look.tint, 1.2f, what + " tint");
                    color(look.lift, .1f, what + " lift");
                    color(look.zenith, 1, what + " zenith");
                    color(look.horizon, 1.1f, what + " horizon");
                    color(look.light, 1.2f, what + " light");
                    color(look.hazeColor, 1.1f, what + " haze");
                    color(look.cloudLit, 1, what + " cloud");
                    color(look.cloudShade, 1, what + " cloud shade");
                    float n = (float) Math.sqrt(look.sunDir[0] * look.sunDir[0] + look.sunDir[1] * look.sunDir[1] + look.sunDir[2] * look.sunDir[2]);
                    assert Math.abs(n - 1) < 1e-4 : what + " sun direction";
                    assert look.people > .2f && look.people <= 1 : what + " people " + look.people;
                    assert look.saturation > .2f && look.saturation <= 1.1f;
                    assert look.rain == (w == Weather.RAIN ? 1 : 0) : what + " rain";
                    assert look.lanterns == (Places.photo(p) && t == Daylight.NIGHT) : what + " lanterns";
                    assert look.stars == 0 || (t == Daylight.NIGHT && w != Weather.RAIN) : what + " stars";
                    if (w == Weather.RAIN) assert look.sun[3] == 0 : what + " sun in rain";
                    if (Places.photo(p) && w == Weather.CLEAR) {
                        if (t == Daylight.DAY) dayPeople[p] = look.people;
                        if (t == Daylight.NIGHT) {
                            assert look.people < dayPeople[p] && luma(look.zenith) < .05f && look.stars == 1 : what + " is not night";
                        }
                    }
                }
        // A rainy photo is darker than the clear one; a 360° place ignores the time of day.
        look.set(Places.JODHPUR, Daylight.DAY, Weather.CLEAR);
        float clearTint = luma(look.tint);
        look.set(Places.JODHPUR, Daylight.DAY, Weather.RAIN);
        assert luma(look.tint) < clearTint * .8f;
        look.set(Places.COAST, Daylight.NIGHT, Weather.CLEAR);
        assert !look.lanterns && look.stars == 0 && look.people == 1;

        // Far rooftop kites fly above their flyers.
        float[] kite = new float[Crowd.STRIDE];
        for (int quality = 0; quality < 3; quality++) assert Crowd.count(quality) >= 3 && Crowd.count(quality) <= 5;
        for (int i = 0; i < Crowd.count(2); i++)
            for (float t = 0; t < 120; t += .37f) {
                Crowd.kite(i, t, kite, 0);
                for (float v : kite) assert !Float.isNaN(v);
                assert kite[1] < kite[6] - 40 && kite[2] > 1000 && kite[4] >= 3 && kite[4] <= 7 : "crowd kite " + i;
            }

        // Tournament: six named rivals, each tougher in later seasons.
        assert Tournament.ROUNDS == 6 && Tournament.styleNames.length == 6 && Tournament.styleNotes.length == 6;
        Set<String> names = new HashSet<>();
        for (int r = 0; r < Tournament.ROUNDS; r++) names.add(Tournament.name(r));
        assert names.size() == 6 && Tournament.name(-1).equals(Tournament.name(0)) && Tournament.name(9).equals("Ustad Salim");
        assert Tournament.roundName(0).equals("Round 1") && Tournament.roundName(4).equals("Round 5") && Tournament.roundName(5).equals("Final");
        float lastLock = 0;
        for (int r = 0; r < Tournament.ROUNDS; r++) {
            Flyer previous = null;
            for (int season = 1; season <= 12; season++) {
                Flyer f = Tournament.flyer(r, season);
                String what = f.name + " season " + season;
                assert f.name.equals(Tournament.name(r)) && f.style == r && f.round == r && f.season == season;
                assert Places.photo(f.scene.place) && f.scene.time >= 0 && f.scene.time < 4 && f.scene.weather >= 0 && f.scene.weather < 4;
                assert f.design >= 2 && f.design <= 7;
                assert f.attack > 0 && f.attack <= .8f && f.dodge > 0 && f.dodge <= .85f && f.fight > 0 && f.fight <= .7f : what;
                assert f.pace >= .8f && f.pace <= 1.6f && f.strength >= .2f && f.strength <= .4f : what;
                assert f.bite >= 1.4f && f.bite <= 3 && f.rest >= 1.6f && f.rest <= 6 && f.lock >= .45f && f.lock <= .85f : what;
                assert f.low == (r == Tournament.SNEAKY || r == Tournament.CHAMPION);
                if (previous != null) {
                    assert f.attack >= previous.attack && f.dodge >= previous.dodge && f.pace >= previous.pace : what;
                    assert f.strength >= previous.strength && f.bite <= previous.bite && f.rest <= previous.rest : what;
                    assert f.scene.place == previous.scene.place : what + " moved city";
                }
                previous = f;
            }
            Flyer first = Tournament.flyer(r, 1);
            assert first.lock > lastLock;
            lastLock = first.lock;
        }
        Flyer clamped = Tournament.flyer(-2, 0);
        assert clamped.round == 0 && clamped.season == 1;
        assert Tournament.flyer(Tournament.CHAMPION, 1).bite < Tournament.flyer(Tournament.CALM, 1).bite;

        // XP grows with the round and the season.
        assert Tournament.winXp(0, 1) == 250 && Tournament.winXp(5, 1) == 625 && Tournament.winXp(0, 2) == 350 && Tournament.winXp(0, 0) == 250;

        // The ladder: a loss replays the match, the final starts the next season.
        assert Arrays.equals(Tournament.after(1, 2, false), new int[]{1, 2});
        assert Arrays.equals(Tournament.after(1, 2, true), new int[]{1, 3});
        assert Arrays.equals(Tournament.after(1, 5, true), new int[]{2, 0});
        assert Arrays.equals(Tournament.after(3, 5, false), new int[]{3, 5});
        int[] ladder = {1, 0};
        for (int i = 0; i < Tournament.ROUNDS; i++) ladder = Tournament.after(ladder[0], ladder[1], true);
        assert Arrays.equals(ladder, new int[]{2, 0});

        // A tournament match counts cuts and catches but never clears a Kite Battle level.
        RoundResult match = new RoundResult(true, false, false, true, 3, 1, 0, 70, false, true);
        assert Daily.advance(new Challenge(Daily.CUT, 8, 250), 0, match) == 3;
        assert Daily.advance(new Challenge(Daily.CATCH, 3, 250), 0, match) == 1;
        assert Daily.advance(new Challenge(Daily.CLEAR, 2, 300), 0, match) == 0;
        assert Daily.advance(new Challenge(Daily.PERFECT, 1, 400), 0, match) == 0;
        assert Daily.advance(new Challenge(Daily.AIR, 300, 200), 0, match) == 70;

        System.out.println("Places, photos, level scenes, choices, light, crowd and tournament ladder passed.");
    }
}
