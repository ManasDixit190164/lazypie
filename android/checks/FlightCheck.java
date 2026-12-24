import com.lazypie.Flight;

// Run with java -ea -cp <compiled Kotlin classes>:<kotlin-stdlib.jar> android/checks/FlightCheck.java
class FlightCheck {
    static void step(Flight f, int count) {
        for (int i = 0; i < count; i++) {
            f.tick(1f / 120);
            assert f.getX() >= 28 && f.getX() <= 372;
            assert f.getY() >= 120 && f.getY() <= 566;
            assert f.getDistance() >= 345 && f.getDistance() <= 620;
            assert f.getTension() >= 0 && f.getTension() <= 1;
        }
    }
    public static void main(String[] args) {
        Flight lines = new Flight(true,false,1,false);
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
        for (boolean agile : new boolean[]{true,false}) {
            Flight f = new Flight(false,agile,1,false);
            f.setReel(1);
            step(f,180);
            assert f.getY() > 500 && f.getDistance()==345;
            f.setReel(-1);
            step(f,360);
            assert f.getY() < 150 && f.getDistance()==620;
            f.setReel(0);
            for(int i=0;i<8;i++){
                f.setTargetX(f.getRingX());
                f.setTargetY(f.getRingY());
                step(f,240);
            }
            assert f.getOver() && f.getWon();
            float stopped = f.getTime();
            step(f,120);
            assert f.getTime()==stopped;
            Flight duel=new Flight(true,agile,2,false);
            duel.pull();
            assert duel.getPoints()==0;
            for(int i=0;i<10000 && !duel.getOver();i++){
                // Follow the projected hand and rooftop anchors during a duel.
                float pan = .36f*(duel.getX()-200);
                float tilt = .22f*(duel.getY()-340);
                duel.setAnchorX(203+pan+.095f*(duel.getX()-200));
                duel.setAnchorY(636+tilt);
                duel.setRivalAnchorY(555+tilt);
                duel.setTargetX(duel.getLoose()>0?duel.getRx():365);
                duel.setTargetY(duel.getLoose()>0?duel.getRy()+30:345);
                if(duel.getCrossing())duel.pull();
                step(duel,1);
            }
            assert duel.getPoints()==3 && duel.getCaught()>0;
            Flight loss=new Flight(true,agile,1,false);
            for(int j=0;j<240;j++){loss.setTargetX(370);step(loss,100);}
            assert loss.getRival()==3;
        }
        System.out.println("Course, bounds, reel, cut, catch, win and loss passed.");
    }
}
