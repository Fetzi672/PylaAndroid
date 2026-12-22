package android.accessibilityservice;
import android.graphics.Path;
public final class GestureDescription {
    public static final class StrokeDescription {
        public final Path path;
        public final long start,duration;
        public final boolean open;
        public StrokeDescription previous;
        public StrokeDescription(Path p,long s,long d,boolean o){ path=p;start=s;duration=d;open=o; }
        public StrokeDescription continueStroke(Path p,long s,long d,boolean o){
            StrokeDescription n=new StrokeDescription(p,s,d,o); n.previous=this; return n;
        }
    }
}
