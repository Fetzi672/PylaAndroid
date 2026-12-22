import android.accessibilityservice.GestureDescription.StrokeDescription;
import com.pyla.ai.capture.InputCoordinates;
import com.pyla.ai.input.InputService;
import java.lang.reflect.*;
import static java.lang.Math.*;

/** Calls production strokeFor; Android shims record paths only. Models rounded AOSP samples,
 * not Binder, gesture injection or a physical screen. Run outside Android source sets. */
public class GestureReplay {
    static void set(Object c,String name,Object v) throws Exception {
        Field f=c.getClass().getDeclaredField(name);f.setAccessible(true);f.set(c,v);
    }
    static long pixel(float[] p){return ((long)round(p[0])<<32) | (round(p[1])&0xffffffffL);}
    static long end(StrokeDescription s){return pixel(s.path.points.get(s.path.points.size()-1));}
    static boolean hasMove(StrokeDescription s,int interval){
        var pts=s.path.points;
        if(pts.size()==2) return end(s)!=pixel(pts.get(0));
        if(pts.size()!=3 || pixel(pts.get(0))!=end(s))throw new AssertionError("not a closed excursion");
        float[] p=pts.get(0), q=pts.get(1);
        if(hypot(q[0]-p[0],q[1]-p[1])>1.5)throw new AssertionError("excursion");
        for(int t=interval;t<s.duration;t+=interval){
            float a=2f*min(t,s.duration-t)/s.duration;
            if(round(p[0]+a*(q[0]-p[0]))!=round(p[0]) || round(p[1]+a*(q[1]-p[1]))!=round(p[1]))return true;
        }
        return false;
    }
    public static void main(String[] args) throws Exception {
        Field u=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");u.setAccessible(true);
        var service=(InputService)((sun.misc.Unsafe)u.get(null)).allocateInstance(InputService.class);
        Class<?> type=Class.forName("com.pyla.ai.input.InputService$Channel");
        var ctor=type.getDeclaredConstructor(String.class);ctor.setAccessible(true);
        var stroke=InputService.class.getDeclaredMethod("strokeFor",type,boolean.class);stroke.setAccessible(true);
        int checks=0,empty=0,controls=0;
        for(int[] d:new int[][]{{1024,640,1280,800},{1024,640,2560,1600},{1136,640,1280,720},{1600,720,3200,1440}}){
            var g=InputCoordinates.INSTANCE;g.setCaptureSize(d[0],d[1]);g.setScreenSize(d[2],d[3]);
            float x=g.joystick().getFirst(),y=g.joystick().getSecond();
            for(int i=-1;i<360;i++){
                boolean attack=i<0;
                Object c=ctor.newInstance(attack?"attack":"joystick");
                float tx=attack?d[0]*.85f:x+(float)cos(toRadians(i))*40;
                float ty=attack?d[1]*.76f:y+(float)sin(toRadians(i))*44.444443f;
                set(c,"wantDown",true);set(c,"downX",attack?tx:x);set(c,"downY",attack?ty:y);
                set(c,"targetX",tx);set(c,"targetY",ty);
                var down=(StrokeDescription)stroke.invoke(service,c,false);
                if(!down.open || down.previous!=null || end(down)!=pixel(new float[]{g.toScreenX(tx),g.toScreenY(ty)}))throw new AssertionError("target");
                for(int k=0;k<2;k++){
                    if(k==1){set(c,"targetX",tx+.02f);set(c,"targetY",ty+.02f);}
                    var hold=(StrokeDescription)stroke.invoke(service,c,k==1);
                    if(!hold.open||hold.previous!=down||hold.start!=0||pixel(hold.path.points.get(0))!=end(down))throw new AssertionError("handoff");
                    for(int step:new int[]{8,11,16,20,33}){checks++;if(!hasMove(hold,step))empty++;}
                    down=hold;
                }
                set(c,"releasePending",true);
                var up=(StrokeDescription)stroke.invoke(service,c,false);
                if(up.previous!=down||up.open||end(up)!=end(down))throw new AssertionError("lost UP");controls++;
            }
        }
        System.out.printf("hold samples=%d empty=%d release controls=%d%n",checks,empty,controls);
        if(empty!=0)throw new AssertionError("stationary continuation generated zero rounded moves");
    }
}
