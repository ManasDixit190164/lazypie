import com.lazypie.*;
import java.util.*;

// Run the same way as FlightCheck. Checks XP unlocks and daily challenges.
class ProgressCheck {
    public static void main(String[] args) {
        // Starting gear is free; every other option costs XP.
        assert Unlocks.cost(Unlocks.KITE, 0) == 0 && Unlocks.cost(Unlocks.KITE, 1) > 0;
        assert Unlocks.cost(Unlocks.LINE, 1) == 0 && Unlocks.cost(Unlocks.TAIL, 1) == 0 && Unlocks.cost(Unlocks.COLOR, 0) == 0;
        assert Unlocks.count(Unlocks.COLOR) == 8;
        List<int[]> first = Unlocks.crossed(0, 600);
        assert first.size() == 1 && first.get(0)[0] == Unlocks.COLOR && first.get(0)[1] == 2;
        assert Unlocks.crossed(600, 600).isEmpty();
        int total = Unlocks.crossed(0, 1_000_000).size();
        assert total == 13 : "unlockable options " + total;
        assert Unlocks.count(Unlocks.KITE) == Kites.all.length && Unlocks.count(Unlocks.TAIL) == 4;
        int[] next = Unlocks.next(0);
        assert next != null && next[2] == 500;
        assert Unlocks.next(1_000_000) == null;

        // Daily challenges are stable for a day, differ between days and always include a battle goal.
        Set<String> days = new HashSet<>();
        for (int day = 20260101; day < 20260101 + 300; day++) {
            List<Challenge> a = Daily.forDay(day, false), b = Daily.forDay(day, false);
            assert Daily.encode(a).equals(Daily.encode(b));
            assert a.size() == 3;
            Set<Integer> types = new HashSet<>();
            boolean battle = false;
            for (Challenge c : a) {
                types.add(c.getType());
                assert c.getTarget() > 0 && c.getReward() > 0;
                assert c.getType() != Daily.FIGHTER;
                battle |= c.getType() <= Daily.PERFECT || c.getType() == Daily.FIGHTER;
            }
            assert types.size() == 3 && battle;
            days.add(Daily.encode(a));
            List<Challenge> round = Daily.decode(Daily.encode(a));
            assert round != null && Daily.encode(round).equals(Daily.encode(a));
        }
        assert days.size() > 50;
        assert Daily.decode("") == null && Daily.decode("1:2:3") == null && Daily.decode("9:1:1;0:1:1;0:1:1") == null;

        // Progress follows the round that was just played.
        RoundResult battleWin = new RoundResult(true, false, false, true, 5, 2, 0, 90, false);
        RoundResult gateFast = new RoundResult(false, false, true, true, 0, 0, 0, 40, false);
        RoundResult duel = new RoundResult(false, true, false, false, 2, 0, 3, 120, true);
        assert Daily.advance(new Challenge(Daily.CUT, 8, 250), 4, battleWin) == 8;
        assert Daily.advance(new Challenge(Daily.CUT, 8, 250), 0, duel) == 2;
        assert Daily.advance(new Challenge(Daily.CATCH, 3, 250), 0, battleWin) == 2;
        assert Daily.advance(new Challenge(Daily.CLEAR, 2, 300), 1, battleWin) == 2;
        assert Daily.advance(new Challenge(Daily.PERFECT, 1, 400), 0, battleWin) == 1;
        assert Daily.advance(new Challenge(Daily.PERFECT, 1, 400), 0,
            new RoundResult(true, false, false, true, 3, 0, 1, 80, false)) == 0;
        assert Daily.advance(new Challenge(Daily.GATE, 2, 200), 0, gateFast) == 1;
        assert Daily.advance(new Challenge(Daily.FAST_GATE, 1, 350), 0, gateFast) == 1;
        assert Daily.advance(new Challenge(Daily.FAST_GATE, 1, 350), 0,
            new RoundResult(false, false, true, true, 0, 0, 0, 52, false)) == 0;
        assert Daily.advance(new Challenge(Daily.AIR, 300, 200), 250, battleWin) == 300;
        assert Daily.advance(new Challenge(Daily.FIGHTER, 4, 300), 0, battleWin) == 0;
        assert Daily.advance(new Challenge(Daily.FIGHTER, 4, 300), 0, duel) == 2;
        // A Sky Festival counts its cuts and catches but never clears a Kite Battle level.
        RoundResult festival = new RoundResult(true, false, false, true, 9, 3, 2, 180, false, false, true);
        assert Daily.advance(new Challenge(Daily.CUT, 8, 250), 0, festival) == 8;
        assert Daily.advance(new Challenge(Daily.CATCH, 3, 250), 0, festival) == 3;
        assert Daily.advance(new Challenge(Daily.CLEAR, 2, 300), 0, festival) == 0;
        assert Daily.advance(new Challenge(Daily.PERFECT, 1, 400), 0,
            new RoundResult(true, false, false, true, 6, 0, 0, 180, false, false, true)) == 0;
        System.out.println("Unlock milestones, daily generation, encoding and progress passed.");
    }
}
