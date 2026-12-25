import com.lazypie.Flight;
import com.lazypie.Flyer;
import com.lazypie.Rival;
import com.lazypie.Tournament;
import com.lazypie.Weather;

// Run with java -ea -cp <compiled Kotlin classes>:<kotlin-stdlib.jar> android/checks/FlightCheck.java
class FlightCheck {
    static void step(Flight f, int count) {
        for (int i = 0; i < count; i++) {
            f.tick(1f / 120);
            assert f.getX() >= 28 && f.getX() <= 372;
            assert f.getY() >= 120 && f.getY() <= 566;
            assert f.getDistance() >= 345 && f.getDistance() <= 620;
            assert f.getTension() >= 0 && f.getTension() <= 1;
            assert f.getGust() >= 0 && f.getGust() <= 1;
            assert f.getPower() >= 0 && f.getPower() <= 1;
            assert f.getLineSag() >= 0 && f.getLineSag() <= 55;
            assert f.getDanger() >= 0 && f.getDanger() <= 1;
            for (Rival r : f.getRivals()) {
                assert r.getState() >= Rival.FLYING && r.getState() <= Rival.LAUNCHING;
                assert r.getX() > -80 && r.getX() < 480 && r.getY() > 100 && r.getY() < 620;
            }
        }
    }

    // The hand follows the camera in the app; mirror that here.
    static void follow(Flight f) {
        float pan = .36f * (f.getX() - 200), tilt = .22f * (f.getY() - 340);
        f.setAnchorX(203 + pan + .095f * (f.getX() - 200));
        f.setAnchorY(636 + tilt);
    }

    // A simple pilot: catch falling kites, otherwise cross the nearest line and cut.
    static void hunt(Flight f) {
        follow(f);
        Rival falling = null, nearest = null;
        double best = 1e9;
        for (Rival r : f.getRivals()) {
            if (r.getState() == Rival.LOOSE) falling = r;
            if (r.getState() != Rival.FLYING) continue;
            double d = Math.hypot(r.getX() - f.getX(), r.getY() - f.getY());
            if (d < best) { best = d; nearest = r; }
        }
        if (falling != null) {
            f.setTargetX(falling.getX());
            f.setTargetY(falling.getY());
            f.setReel(0);
        } else if (nearest != null) {
            float px = nearest.getAnchorX() + .62f * (nearest.getX() - nearest.getAnchorX());
            float py = nearest.getAnchorY() + .62f * (nearest.getY() - nearest.getAnchorY());
            float dx = px - f.getAnchorX(), dy = py - f.getAnchorY();
            float length = (float) Math.max(1, Math.hypot(dx, dy));
            f.setTargetX(px + dx / length * 55);
            f.setTargetY(py + dy / length * 55);
            f.setReel(1);
        }
        if (f.getCrossing()) f.pull();
    }

    public static void main(String[] args) {
        // Line geometry used by the Wi-Fi duel's single rival line.
        Flight lines = new Flight(true, false, 1, true);
        lines.setAnchorY(641);
        lines.setX(310);
        lines.setRx(140);
        assert lines.getCrossing();
        lines.setRx(360);
        assert !lines.getCrossing();
        lines.setAnchorY(686);
        lines.setX(152);
        lines.setRx(252);
        assert !lines.getCrossing();

        for (boolean agile : new boolean[]{true, false}) {
            // Pulling climbs and shortens the line. Releasing sinks and lengthens it.
            Flight f = new Flight(false, agile, 1, false);
            f.setReel(1);
            step(f, 240);
            assert f.getY() < 160 && f.getDistance() == 345 : "pull y=" + f.getY();
            f.setReel(-1);
            step(f, 360);
            assert f.getY() > 500 && f.getDistance() == 620 : "release y=" + f.getY();
            f.setReel(0);
            for (int i = 0; i < 8; i++) {
                f.setTargetX(f.getRingX());
                f.setTargetY(f.getRingY());
                step(f, 240);
            }
            assert f.getOver() && f.getWon();
            float stopped = f.getTime();
            step(f, 120);
            assert f.getTime() == stopped;
        }
        for (int course = 1; course <= 2; course++) {
            Flight c = new Flight(false, false, 1, false);
            c.setCourse(course);
            for (int i = 0; i < 8; i++) {
                c.setTargetX(c.getRingX());
                c.setTargetY(c.getRingY());
                step(c, 240);
            }
            assert c.getOver() && c.getWon();
        }

        // Kite Battle: several CPU kites, a cut target and three kites per level.
        int caught = 0;
        for (int level : new int[]{1, 3, 6, 9}) {
            Flight b = new Flight(true, false, level, false);
            assert b.getBattle();
            assert b.getRivals().size() == Flight.battleKites(level) && b.getRivals().size() >= 3;
            assert b.getGoal() == Flight.battleGoal(level) && b.getLives() == 3;
            int events = 0;
            for (int i = 0; i < 120 * 900 && !b.getOver(); i++) {
                hunt(b);
                step(b, 1);
                events |= b.getEvents();
                b.setEvents(0);
            }
            assert b.getOver() && b.getWon() && b.getPoints() == b.getGoal()
                : "level " + level + " cut " + b.getPoints() + " lost " + b.getRival() + " t=" + b.getTime();
            assert (events & Flight.EVENT_CUT) != 0;
            caught += b.getCaught();
            System.out.println("Level " + level + ": cut " + b.getPoints() + ", caught " + b.getCaught()
                + ", lost " + b.getRival() + ", " + Math.round(b.getTime()) + " s");
        }
        assert caught > 0;

        // A pilot who never cuts loses all three kites to attacks.
        Flight idle = new Flight(true, false, 2, false);
        int lostEvents = 0;
        for (int i = 0; i < 120 * 400 && !idle.getOver(); i++) {
            follow(idle);
            idle.setTargetX(200);
            idle.setTargetY(330);
            step(idle, 1);
            if ((idle.getEvents() & Flight.EVENT_LOST) != 0) lostEvents++;
            idle.setEvents(0);
        }
        assert idle.getOver() && !idle.getWon() && idle.getRival() == 3 && lostEvents == 3
            : "idle lost " + idle.getRival() + " t=" + idle.getTime();
        System.out.println("Idle pilot lost three kites in " + Math.round(idle.getTime()) + " s");

        // Tournament: one named rival on the right-hand roof, first to three cuts, three kites each.
        int matches = 0, matchesWon = 0;
        for (int season : new int[]{1, 3})
            for (int round = 0; round < Tournament.ROUNDS; round++) {
                Flyer o = Tournament.flyer(round, season);
                Flight m = new Flight(true, false, 1, false, o.scene.weather, o);
                assert m.getBattle() && m.getTournament() && m.getGoal() == Tournament.FIRST_TO && m.getLives() == 3;
                assert m.getRivals().size() == 1 && m.getRivals().get(0).getStrength() == o.strength;
                for (int i = 0; i < 120 * 600 && !m.getOver(); i++) {
                    hunt(m);
                    step(m, 1);
                    m.setEvents(0);
                }
                assert m.getOver() && (m.getPoints() == 3 || m.getRival() == 3)
                    : o.name + " season " + season + " " + m.getPoints() + ":" + m.getRival();
                matches++;
                if (m.getWon()) matchesWon++;
            }
        assert matchesWon >= matches * 2 / 3 : "hunter won " + matchesWon + " of " + matches;
        System.out.println("Tournament: hunter won " + matchesWon + " of " + matches + " matches");

        // A pilot who never cuts loses the match, and the rival cheers after each cut.
        Flyer kabir = Tournament.flyer(Tournament.AGGRESSIVE, 1);
        Flight beaten = new Flight(true, false, 1, false, Weather.CLEAR, kabir);
        int cheers = 0;
        for (int i = 0; i < 120 * 400 && !beaten.getOver(); i++) {
            follow(beaten);
            beaten.setTargetX(200);
            beaten.setTargetY(330);
            step(beaten, 1);
            if ((beaten.getEvents() & Flight.EVENT_LOST) != 0 && beaten.getRivals().get(0).getCheer() > 2.5f) cheers++;
            beaten.setEvents(0);
        }
        assert beaten.getOver() && !beaten.getWon() && beaten.getRival() == 3 && cheers == 3
            : "idle match " + beaten.getPoints() + ":" + beaten.getRival() + " cheers " + cheers;
        assert beaten.getMessage().equals("Kabir wins the match") : beaten.getMessage();
        System.out.println("Idle pilot lost the match to Kabir in " + Math.round(beaten.getTime()) + " s");

        // Weather: windy and rainy skies swing the breeze harder, and every value stays in range.
        float[] swing = new float[4];
        double[] rough = new double[4];
        for (int w = 0; w < 4; w++) {
            Flight f = new Flight(true, false, 1, false, w, null);
            f.setCalm(true);
            float low = 1e9f, high = -1e9f;
            for (int i = 0; i < 120 * 120; i++) {
                follow(f);
                f.setTargetX(200 + 120 * (float) Math.sin(i / 300.0));
                f.setTargetY(300);
                step(f, 1);
                low = Math.min(low, f.getWind());
                high = Math.max(high, f.getWind());
                rough[w] += f.getTurbulence();
            }
            swing[w] = high - low;
        }
        assert swing[Weather.WINDY] > swing[Weather.RAIN] && swing[Weather.RAIN] > swing[Weather.CLEAR]
            && swing[Weather.CLEAR] > swing[Weather.CLOUDY] : java.util.Arrays.toString(swing);
        assert rough[Weather.WINDY] > rough[Weather.CLEAR] && rough[Weather.CLOUDY] < rough[Weather.CLEAR];
        Flight rainy = new Flight(true, false, 8, false, Weather.RAIN, null);
        for (int i = 0; i < 120 * 900 && !rainy.getOver(); i++) {
            hunt(rainy);
            step(rainy, 1);
            rainy.setEvents(0);
        }
        assert rainy.getOver() && rainy.getWon() : "rain level 8 " + rainy.getPoints() + " lost " + rainy.getRival();
        System.out.println("Weather: wind swing clear " + Math.round(swing[0]) + ", cloudy " + Math.round(swing[1])
            + ", windy " + Math.round(swing[2]) + ", rain " + Math.round(swing[3]) + "; rain level 8 cleared in "
            + Math.round(rainy.getTime()) + " s");

        // The first-flight lesson keeps rivals calm.
        Flight calm = new Flight(true, false, 8, false);
        calm.setCalm(true);
        for (int i = 0; i < 120 * 90; i++) {
            follow(calm);
            calm.setTargetX(200);
            calm.setTargetY(330);
            step(calm, 1);
        }
        assert calm.getRival() == 0 && !calm.getOver();

        // Wi-Fi clients rebuild the airframe from network snapshots.
        Flight net = new Flight(true, false, 1, true);
        net.setWind(20); net.setTime(4); net.syncAtmosphere();
        assert net.getPower() > 0 && net.getGust() >= 0 && net.getGust() <= 1;
        assert net.getRivals().isEmpty() && !net.getBattle();
        System.out.println("Reel, gusts, airframe, courses, battle levels, catches, losses and calm mode passed.");
    }
}
