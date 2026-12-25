import com.lazypie.*;

// Run the same way as FlightCheck. Checks gestures, nose steering, automatic cuts, hooking and
// slicing loose kites, line snags, the Sky Festival and its celebrations.
class MovesCheck {
    static final float DT = 1f / 120;

    static int step(Flight f, int count) {
        int events = 0;
        for (int i = 0; i < count; i++) {
            f.tick(DT);
            assert f.getX() >= 28 && f.getX() <= 372 && f.getY() >= 120 && f.getY() <= 566 : "kite " + f.getX() + "," + f.getY();
            assert f.getDistance() >= 345 && f.getDistance() <= 620;
            assert f.getTension() >= 0 && f.getTension() <= 1;
            assert Math.abs(f.getHeading()) <= Math.PI + 1e-3;
            assert f.getSnagWear() >= 0 && f.getSnagWear() <= Hazards.BREAK + .01f;
            for (Rival r : f.getRivals()) assert r.getState() >= Rival.FLYING && r.getState() <= Rival.HOOKED;
            events |= f.getEvents();
            f.setEvents(0);
        }
        return events;
    }

    static Flight nose() {
        Flight f = new Flight(true, false, 1, false);
        f.setGestures(true);
        f.setCalm(true);
        f.setAnchorX(200);
        f.setAnchorY(640);
        return f;
    }

    // The hand follows the camera in the app; mirror that here.
    static void follow(Flight f) {
        float pan = .36f * (f.getX() - 200), tilt = .22f * (f.getY() - 340);
        f.setAnchorX(203 + pan + .095f * (f.getX() - 200));
        f.setAnchorY(636 + tilt);
    }

    static Rival nearest(Flight f) {
        Rival best = null;
        double d = 1e9;
        for (Rival r : f.getRivals()) {
            if (r.getState() != Rival.FLYING) continue;
            double e = Math.hypot(r.getX() - f.getX(), r.getY() - f.getY());
            if (e < d) { d = e; best = r; }
        }
        return best;
    }

    // Drags across the nearest line while holding Pull, as in FlightCheck. Never taps Cut.
    static void hunt(Flight f) {
        follow(f);
        Rival r = nearest(f);
        if (r == null) { f.setReel(0); return; }
        float px = r.getAnchorX() + .62f * (r.getX() - r.getAnchorX());
        float py = r.getAnchorY() + .62f * (r.getY() - r.getAnchorY());
        float dx = px - f.getAnchorX(), dy = py - f.getAnchorY();
        float length = (float) Math.max(1, Math.hypot(dx, dy));
        f.setTargetX(px + dx / length * 55);
        f.setTargetY(py + dy / length * 55);
        f.setReel(1);
    }

    static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    // Steers by the nose only: turn toward a point past the nearest line, then pull.
    static float nextMove = 0;
    static void nosePilot(Flight f) {
        follow(f);
        if (f.getTime() < nextMove || !f.getNose()) return;
        nextMove = f.getTime() + .2f;
        Rival r = nearest(f);
        float px, py;
        if (r == null) { px = 200; py = 260; }
        else {
            float cx = r.getAnchorX() + .62f * (r.getX() - r.getAnchorX());
            float cy = r.getAnchorY() + .62f * (r.getY() - r.getAnchorY());
            float dx = cx - f.getAnchorX(), dy = cy - f.getAnchorY();
            float length = (float) Math.max(1, Math.hypot(dx, dy));
            px = cx + dx / length * 55; py = cy + dy / length * 55;
        }
        double want = Math.atan2(px - f.getX(), -(py - f.getY()));
        double diff = wrap(want - f.getHeading());
        if (Math.abs(diff) > .4) f.turn(diff > 0 ? 1 : -1, Math.abs(diff) > 1.2);
        else f.swipePull(.8f);
    }

    public static void main(String[] args) {
        // ---- Gestures ----
        GestureReader g = new GestureReader();
        g.down(100, 300, 1f);
        assert g.up(104, 303, 1.12f) == GestureReader.TAP;
        assert g.getStartX() == 100;
        g.down(100, 300, 2f);
        assert g.move(102, 320, 2.03f) == GestureReader.NONE;
        int down = g.move(103, 360, 2.06f);
        assert down == GestureReader.SWIPE_DOWN && g.getStrength() > .6f : "flick " + g.getStrength();
        assert g.move(103, 420, 2.08f) == GestureReader.NONE && g.up(103, 430, 2.1f) == GestureReader.NONE;
        g.down(100, 300, 3f);
        assert g.move(100, 262, 3.5f) == GestureReader.SWIPE_UP && g.getStrength() < .45f;
        g.up(100, 262, 3.6f);
        g.down(100, 300, 4f);
        assert g.move(150, 310, 4.1f) == GestureReader.SWIPE_RIGHT;
        g.up(150, 310, 4.2f);
        g.down(200, 300, 5f);
        assert g.move(160, 305, 5.1f) == GestureReader.SWIPE_LEFT;
        g.up(160, 305, 5.2f);
        g.down(100, 300, 6f);
        assert g.poll(6.3f) == GestureReader.NONE;
        assert g.poll(6.5f) == GestureReader.HOLD && g.poll(6.7f) == GestureReader.NONE;
        assert g.up(101, 301, 6.9f) == GestureReader.NONE;
        g.down(100, 300, 7f);
        assert g.up(103, 300, 7.4f) == GestureReader.NONE : "a slow press is not a tap";

        // ---- Clash rules ----
        assert Clash.firstWins(Clash.PULL, .2f, Clash.IDLE, 0, .9f);
        assert !Clash.firstWins(Clash.IDLE, 0, Clash.GIVE, .2f, .1f);
        assert Clash.firstWins(Clash.IDLE, 0, Clash.IDLE, 0, .2f) && !Clash.firstWins(Clash.IDLE, 0, Clash.IDLE, 0, .8f);
        assert Clash.firstWins(Clash.BURST, .1f, Clash.DIVE, 1f, .5f) && !Clash.firstWins(Clash.DIVE, 1f, Clash.BURST, .1f, .5f);
        assert Clash.firstWins(Clash.DIVE, .1f, Clash.PULL, 1f, .5f) && Clash.firstWins(Clash.DIVE, .1f, Clash.GIVE, 1f, .5f);
        assert Clash.firstWins(Clash.PULL, .5f, Clash.GIVE, .6f, .5f) : "a steady pull beats a slightly stronger release";
        assert !Clash.firstWins(Clash.PULL, .3f, Clash.GIVE, .6f, .5f) && Clash.firstWins(Clash.GIVE, .6f, Clash.PULL, .3f, .5f);
        assert Clash.firstWins(Clash.PULL, .5f, Clash.PULL, .4f, .5f) && !Clash.firstWins(Clash.GIVE, .3f, Clash.GIVE, .4f, .5f);
        int[] moves = {Clash.IDLE, Clash.GIVE, Clash.PULL, Clash.DIVE, Clash.BURST};
        java.util.Random rnd = new java.util.Random(3);
        for (int i = 0; i < 2000; i++) {
            int a = moves[rnd.nextInt(5)], b = moves[rnd.nextInt(5)];
            float pa = rnd.nextFloat(), pb = rnd.nextFloat();
            if (a == b) continue;
            assert Clash.firstWins(a, pa, b, pb, .5f) != Clash.firstWins(b, pb, a, pa, .5f) : a + " vs " + b;
        }

        // ---- Kites, festival tuning and hazards ----
        assert Kites.all.length == 5 && Unlocks.count(Unlocks.KITE) == 5;
        assert Kites.get(Kites.CLASSIC).response == 19 && Kites.get(Kites.FIGHTER).response == 30;
        assert Kites.get(Kites.CLASSIC).form[0] == 39 && Kites.get(Kites.FIGHTER).form[0] == 29;
        assert !Kites.get(Kites.CLASSIC).agile && Kites.get(Kites.FIGHTER).agile;
        assert Kites.get(99) == Kites.all[4] && Kites.get(-3) == Kites.all[0];
        for (KiteType t : Kites.all) assert t.form.length == 4 && t.form[3] > .5f && t.form[3] < 1.5f && t.cut > .5f;
        assert new Flight(true, true).getKite() == Kites.get(Kites.FIGHTER) && new Flight(true, false).getKite() == Kites.get(Kites.CLASSIC);
        for (int s = 0; s < 20; s++) {
            assert Festival.assist(s) >= Festival.assist(s + 1) && Festival.assist(s) <= .8f && Festival.assist(s) >= .3f;
            float[] routine = Festival.routine(s, 1);
            assert routine.length == 16;
            float[] again = Festival.routine(s, 1);
            for (int i = 0; i < 16; i += 2) {
                assert routine[i] == again[i] && routine[i] >= Festival.PATROL && routine[i] <= Festival.BRAWL;
                assert routine[i + 1] >= 1.2f && routine[i + 1] <= 3.6f;
            }
        }
        for (int place = 0; place < Places.COUNT; place++) {
            assert Hazards.x(place) > 30 && Hazards.x(place) < 370 && Hazards.top(place) > 300 && Hazards.top(place) < 500;
            assert Hazards.kind(place) >= Hazards.ANTENNA && Hazards.kind(place) <= Hazards.LAMP;
        }
        assert Lines.cross(0, 0, 10, 10, 0, 10, 10, 0) == .5f && Lines.cross(0, 0, 10, 0, 0, 1, 10, 1) < 0;

        // ---- Nose steering ----
        Flight turn = nose();
        assert turn.getNose() && turn.getHeading() == 0;
        turn.turn(1, false);
        step(turn, 120);
        assert turn.getHeading() > .5f : "tap right " + turn.getHeading();
        turn.turn(-1, false);
        turn.turn(-1, false);
        step(turn, 150);
        assert turn.getHeading() < 0 : "two taps left " + turn.getHeading();

        Flight climb = nose();
        float y0 = climb.getY();
        climb.swipePull(1);
        assert climb.playerMove() == Clash.PULL;
        step(climb, 72);
        assert y0 - climb.getY() > 40 : "pull with the nose up climbs " + (y0 - climb.getY());
        float pulled = y0 - climb.getY();

        Flight right = nose();
        right.turn(1, true);
        step(right, 100);
        assert right.getHeading() > 1f : "hard right " + right.getHeading();
        float x0 = right.getX();
        right.swipePull(1);
        step(right, 72);
        assert right.getX() - x0 > 40 : "the kite flies where its nose points " + (right.getX() - x0);

        Flight slack = nose();
        y0 = slack.getY();
        float d0 = slack.getDistance();
        slack.swipeGive(1);
        assert slack.playerMove() == Clash.GIVE;
        step(slack, 120);
        assert slack.getY() - y0 > 30 && slack.getDistance() - d0 > 30 : "release " + (slack.getY() - y0) + " " + (slack.getDistance() - d0);
        assert Math.abs(slack.getHeading()) > .3f : "a slack kite without a tail starts to spin " + slack.getHeading();

        Flight tailed = nose();
        tailed.setTail(2);
        tailed.swipeGive(1);
        step(tailed, 120);
        assert Math.abs(tailed.getHeading()) < Math.abs(slack.getHeading()) : "a tail steadies the spin";

        Flight yank = nose();
        y0 = yank.getY();
        yank.yank();
        assert yank.playerMove() == Clash.BURST;
        int yankEvents = step(yank, 84);
        assert (yankEvents & Flight.EVENT_YANK) != 0 : "a yank raises its event for the sound";
        assert y0 - yank.getY() > pulled : "a yank goes further than a pull";

        Flight run = nose();
        for (int i = 0; i < 3; i++) { run.swipePull(.6f); step(run, 12); }
        run.swipeGive(.6f);
        assert run.getRunning() && run.getBurst() > 0 && run.playerMove() == Clash.BURST;
        d0 = run.getDistance();
        step(run, 100);
        assert run.getDistance() > d0 + 60 && !run.getRunning() : "a run feeds line out fast";

        Flight heavy = nose();
        heavy.setKite(Kites.get(Kites.TUKKAL));
        heavy.turn(1, false);
        step(heavy, 120);
        Flight light = nose();
        light.setKite(Kites.get(Kites.GUDDI));
        light.turn(1, false);
        step(light, 120);
        assert light.getHeading() > heavy.getHeading() : "a Guddi turns faster than a Tukkal";

        Flight gate = new Flight(false, false, 1, false);
        gate.setGestures(true);
        gate.turn(1, true);
        gate.swipePull(1);
        assert !gate.getNose() && gate.getHeading() == 0 && gate.getSurge() == 0 : "gate runs keep dragging";

        // ---- Automatic cuts ----
        for (int level = 1; level <= 3; level++) {
            Flight b = new Flight(true, false, level, false);
            b.setAutoCut(true);
            int events = 0;
            for (int i = 0; i < 120 * 240 && !b.getOver(); i++) { hunt(b); events |= step(b, 1); }
            assert b.getOver() && b.getWon() && b.getPoints() == b.getGoal() : "auto level " + level + " cut " + b.getPoints() + " lost " + b.getRival();
            assert (events & Flight.EVENT_CUT) != 0;
            assert !b.cutReady() : "automatic cutting has no Cut button";
        }
        Flight idle = new Flight(true, false, 2, false);
        idle.setAutoCut(true);
        idle.setAnchorX(200);
        idle.setAnchorY(640);
        for (int i = 0; i < 120 * 300 && !idle.getOver(); i++) step(idle, 1);
        assert idle.getOver() && !idle.getWon() && idle.getRival() == 3 : "an idle line loses every clash " + idle.getRival();

        int noseCuts = 0;
        for (int level = 1; level <= 2; level++) {
            Flight n = new Flight(true, false, level, false);
            n.setGestures(true);
            n.setAutoCut(true);
            nextMove = 0;
            for (int i = 0; i < 120 * 150 && !n.getOver(); i++) { nosePilot(n); step(n, 1); }
            noseCuts += n.getPoints();
            assert n.getPoints() >= 2 : "nose pilot level " + level + " cut " + n.getPoints() + " lost " + n.getRival();
        }

        // ---- Hooking and slicing loose kites ----
        Flight hook = new Flight(true, false, 1, false);
        hook.setCalm(true);
        hook.setAnchorX(200); hook.setAnchorY(640);
        hook.setX(300); hook.setY(300); hook.setTargetX(300); hook.setTargetY(300);
        // Let the setup's own steering settle, so the line starts idle.
        for (int i = 0; i < 70; i++) { hook.setX(300); hook.setY(300); hook.setVx(0); hook.setVy(0); step(hook, 1); }
        Rival loose = hook.getRivals().get(0);
        loose.setState(Rival.LOOSE); loose.setTimer(3.5f); loose.setX(259); loose.setY(400); loose.setVx(0); loose.setVy(0);
        step(hook, 2);
        assert loose.getState() == Rival.LOOSE : "an idle line does not hook a falling kite";
        loose.setX(259); loose.setY(400); loose.setVx(0); loose.setVy(0);
        hook.setReel(-1);
        int hookEvents = step(hook, 2);
        hook.setReel(0);
        assert loose.getState() == Rival.HOOKED && (hookEvents & Flight.EVENT_HOOK) != 0 : "hook state " + loose.getState();
        assert hook.hookProgress(loose) >= 0 && hook.hookProgress(loose) < .1f;
        int caughtEvents = 0;
        for (int i = 0; i < 280 && loose.getState() == Rival.HOOKED; i++) {
            hook.setAnchorX(200); hook.setAnchorY(640);
            caughtEvents |= step(hook, 1);
        }
        assert loose.getState() == Rival.WAITING && hook.getCaught() == 1 && (caughtEvents & Flight.EVENT_CATCH) != 0
            : "reel in " + loose.getState() + " caught " + hook.getCaught();

        Flight slice = nose();
        slice.setX(300); slice.setY(300);
        slice.yank();
        Rival cutLine = slice.getRivals().get(0);
        cutLine.setState(Rival.LOOSE); cutLine.setTimer(3.5f); cutLine.setX(259); cutLine.setY(400); cutLine.setVx(0); cutLine.setVy(0);
        int sliceEvents = step(slice, 1);
        assert slice.getSlices() == 1 && cutLine.getSliced() && cutLine.getState() == Rival.LOOSE && (sliceEvents & Flight.EVENT_SLICE) != 0
            : "slice " + slice.getSlices() + " state " + cutLine.getState();
        step(slice, 240);
        assert slice.getCaught() == 0 : "a sliced kite cannot be caught";

        // ---- Line snags ----
        Flight snag = new Flight(true, false, 3, false);
        snag.setCalm(true);
        snag.setHazardPlace(Places.DELHI);
        snag.setTargetX(370); snag.setTargetY(470);
        int snagEvents = 0;
        boolean snagged = false;
        for (int i = 0; i < 120 * 8 && snag.getRival() == 0; i++) {
            snag.setAnchorX(200); snag.setAnchorY(640);
            snagEvents |= step(snag, 1);
            snagged |= snag.getSnagged();
            if (snag.getSnagged()) assert !snag.cutReady();
        }
        assert snagged && (snagEvents & Flight.EVENT_SNAG) != 0 && (snagEvents & Flight.EVENT_LOST) != 0 && snag.getRival() == 1
            : "snag " + snagged + " lost " + snag.getRival();
        assert snag.getMessage().startsWith("Your line broke on the antenna") : snag.getMessage();
        Flight clear = new Flight(true, false, 3, false);
        clear.setCalm(true);
        clear.setHazardPlace(Places.DELHI);
        clear.setTargetX(200); clear.setTargetY(250);
        for (int i = 0; i < 120 * 8; i++) { clear.setAnchorX(200); clear.setAnchorY(640); step(clear, 1); }
        assert !clear.getSnagged() && clear.getRival() == 0 : "a line flown clear of the pole never snags";

        // ---- Sky Festival ----
        Flight quiet = new Flight(true, false, 1, false, Weather.CLEAR, null, true);
        assert quiet.getFestival() && quiet.getBattle() && quiet.getRivals().size() == Festival.KITES && quiet.getGoal() == Festival.GOAL;
        quiet.setCalm(true);
        int farCuts = 0;
        for (int i = 0; i < 120 * 200 && !quiet.getOver(); i++) {
            quiet.setAnchorX(200); quiet.setAnchorY(640);
            if ((step(quiet, 1) & Flight.EVENT_FAR_CUT) != 0) farCuts++;
        }
        assert quiet.getOver() && !quiet.getWon() && quiet.getTime() >= Festival.SECONDS && quiet.getRival() == 0 && quiet.getTimeLeft() == 0;
        assert farCuts >= 3 : "festival kites fight each other " + farCuts;

        // With automatic cutting a crossing settles by itself, so a kite crossed during the launch
        // grace slips away instead of cutting a player who has not moved yet. The app's hand sits
        // near (196, 636) at the start, which puts one festival line across the player's.
        Flight opening = new Flight(true, false, 1, false, Weather.CLEAR, null, true);
        opening.setAutoCut(true);
        int crossedAtStart = 0;
        // The flight tests crossings before it moves each kite, so look one step behind it.
        boolean[] wasCrossed = new boolean[Festival.KITES];
        for (int i = 0; i < 120 * 3 - 1; i++) {
            opening.setAnchorX(196); opening.setAnchorY(636);
            step(opening, 1);
            for (Rival r : opening.getRivals()) {
                boolean crossed = r.getState() == Rival.FLYING && opening.crossingAt(r.getAnchorX(), r.getAnchorY(), r.getX(), r.getY()) >= 0;
                if (crossed && i == 0) crossedAtStart++;
                assert !(crossed && wasCrossed[r.getId()]) || r.getDodge() > 0
                    : "kite " + r.getId() + " crossed in the grace at " + opening.getTime() + " s does not slip away";
                wasCrossed[r.getId()] = crossed;
            }
        }
        assert crossedAtStart > 0 && opening.getRival() == 0 : "crossed at start " + crossedAtStart + " lost " + opening.getRival();

        Flight lazy = new Flight(true, false, 1, false, Weather.CLEAR, null, true);
        lazy.setAutoCut(true);
        for (int i = 0; i < 120 * 200 && !lazy.getOver(); i++) { lazy.setAnchorX(200); lazy.setAnchorY(640); step(lazy, 1); }
        assert lazy.getOver() && lazy.getPoints() == 0 && lazy.getCaught() == 0 && lazy.getRival() > 0
            : "an idle festival line wins nothing: cut " + lazy.getPoints() + " caught " + lazy.getCaught() + " lost " + lazy.getRival();

        Flight party = new Flight(true, false, 1, false, Weather.CLEAR, null, true);
        party.setAutoCut(true);
        int streakEvents = 0, losses = 0, longest = 0;
        for (int i = 0; i < 120 * 200 && !party.getOver(); i++) {
            hunt(party);
            int e = step(party, 1);
            if ((e & Flight.EVENT_STREAK) != 0) { streakEvents++; assert party.getStreak() % Festival.MILESTONE == 0; }
            if ((e & Flight.EVENT_LOST) != 0) { losses++; assert party.getStreak() == 0 : "a lost kite ends the streak"; }
            longest = Math.max(longest, party.getStreak());
        }
        assert party.getOver() && party.getPoints() >= 8 && party.getBestStreak() == longest : "festival cut " + party.getPoints() + " best " + party.getBestStreak();
        assert party.getBestStreak() < Festival.MILESTONE || streakEvents >= 1;
        assert party.getWon() == (party.getBestStreak() >= Festival.GOAL);

        // ---- Celebrations ----
        Celebration sky = new Celebration(5);
        sky.fireworks(5, 40f, 360f);
        int bursts = 0, peak = 0;
        for (int i = 0; i < 120 * 2; i++) { sky.tick(DT, 10); bursts += sky.takeBursts(); peak = Math.max(peak, sky.getSparks().size()); }
        assert bursts == 5 && peak > 100 && peak <= Celebration.MAX : "bursts " + bursts + " peak " + peak;
        for (int i = 0; i < 120 * 4; i++) sky.tick(DT, 10);
        assert !sky.getBusy() : "embers burn out " + sky.getSparks().size();
        sky.lanterns(4, 30f, 370f);
        float start = 0;
        for (int i = 0; i < 120 * 3; i++) sky.tick(DT, 0);
        for (Celebration.Spark s : sky.getSparks()) { assert s.kind == Celebration.LANTERN && s.y < 600; start += s.y; }
        for (int i = 0; i < 120 * 3; i++) sky.tick(DT, 0);
        float later = 0;
        for (Celebration.Spark s : sky.getSparks()) later += s.y;
        assert sky.getSparks().size() == 4 && later < start : "lanterns rise";
        for (int i = 0; i < 120 * 14; i++) sky.tick(DT, 0);
        assert !sky.getBusy() : "lanterns fade";
        sky.scrape(100, 400);
        assert sky.getSparks().size() == 9;
        for (int i = 0; i < 60; i++) sky.tick(DT, 0);
        assert !sky.getBusy();
        for (int i = 0; i < 40; i++) sky.fireworks(5, 40f, 360f);
        for (int i = 0; i < 120 * 3; i++) { sky.tick(DT, 0); assert sky.getSparks().size() <= Celebration.MAX; }

        System.out.printf("Gestures, clash rules, kites, nose steering (pull %.0f), automatic cuts, nose pilot %d cuts, hooks, slices, snags, festival (%d kite fights, %d cut, best streak %d, %d losses) and celebrations passed.%n",
            pulled, noseCuts, farCuts, party.getPoints(), party.getBestStreak(), losses);
    }
}
