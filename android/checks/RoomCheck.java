import com.lazypie.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import kotlin.Unit;

// Run the same way as FlightCheck. Uses TCP loopback only.
class RoomCheck {
    static void until(BooleanSupplier ok) throws Exception {
        for(int i=0;i<250;i++){if(ok.getAsBoolean())return;Thread.sleep(20);}
        throw new AssertionError("Room timed out");
    }
    static LocalMatch room(boolean hosting,int pin,AtomicInteger failures) throws Exception{
        InetAddress ip=InetAddress.getByName("127.0.0.1");
        return new LocalMatch(hosting,ip,hosting?null:ip,pin,ip::equals,
            ()->Unit.INSTANCE,s->{failures.incrementAndGet();return Unit.INSTANCE;});
    }
    public static void main(String[] args)throws Exception{
        AtomicInteger failures=new AtomicInteger();
        try(LocalMatch host=room(true,123456,failures);
            LocalMatch wrong=room(false,123457,failures);
            LocalMatch guest=room(false,123456,failures)){
            Thread h=host.start();
            Thread.sleep(200);
            wrong.start().join(2000);
            assert failures.get()==1 && host.getLatest()==null;
            Thread g=guest.start();
            until(()->guest.getLatest()!=null);
            guest.setPad(new Pad(330,310,0,0,false,true));
            until(()->host.getLatest().getPaused());
            float time=host.getLatest().getTime();
            Thread.sleep(150);
            assert time==host.getLatest().getTime();
            guest.setPad(new Pad(330,310,0,0,false,false));
            for(int i=1;i<=3;i++){
                final int score=i;
                until(()->guest.getLatest().getB().getX()>305 && guest.getLatest().getB().getCooldown()<=0);
                guest.setPad(new Pad(330,310,0,i,false,false));
                until(()->host.getLatest().getB().getScore()==score);
            }
            h.join(2000);g.join(2000);
            assert host.getLatest().equals(guest.getLatest());
            assert host.getLatest().getDone() && failures.get()==1;
            assert !g.isAlive() && !h.isAlive();
            System.out.println("Wrong code, pairing, pause, resume, guest win, matching final state and shutdown passed");
        }
    }
}
