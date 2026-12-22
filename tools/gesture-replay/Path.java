package android.graphics;
import java.util.ArrayList;
public final class Path {
    public final ArrayList<float[]> points = new ArrayList<>();
    public void moveTo(float x,float y){ points.add(new float[]{x,y}); }
    public void lineTo(float x,float y){ points.add(new float[]{x,y}); }
}
