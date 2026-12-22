import com.pyla.ai.config.PylaConfig;
import com.pyla.ai.engine.PhoneVisualCues;
import com.pyla.ai.engine.StateFinder;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import java.io.File;
import java.util.*;

/** Host-only synthetic pixel tests, not included in the app. No device or input service. */
public class GeometryReplay {
    static void fill(Mat m, int x, int y, int w, int h, int r, int g, int b) {
        Mat view = m.submat(new Rect(x, y, w, h));
        try { view.setTo(new Scalar(r, g, b)); } finally { view.release(); }
    }

    static Mat progress() {
        Mat m = Mat.zeros(360,640,CvType.CV_8UC3);
        fill(m,70,20,500,310,88,0,120);
        fill(m,538,23,36,23,234,50,45);
        fill(m,169,215,302,18,255,255,255);
        fill(m,260,295,119,30,0,110,250);
        for (int x : new int[]{552,560}) for (int y : new int[]{30,38}) fill(m,x-2,y-1,5,3,255,255,255);
        fill(m,553,32,7,5,255,255,255);
        return m;
    }

    static Mat news() {
        Mat m = Mat.zeros(90,160,CvType.CV_8UC3);
        fill(m,18,5,124,80,155,155,155);
        fill(m,45,55,66,4,240,240,240);
        fill(m,66,74,28,7,50,100,230);
        fill(m,72,76,16,2,235,235,235);
        return m;
    }

    static Mat bling() {
        Mat m = new Mat(90,160,CvType.CV_8UC3,new Scalar(60,130,245));
        fill(m,0,0,160,10,155,80,245);
        fill(m,70,11,20,6,255,255,255);
        fill(m,71,35,15,12,240,180,60);
        fill(m,71,49,15,10,255,255,255);
        fill(m,70,67,16,6,0,0,0);
        fill(m,72,68,12,4,255,255,255);
        return m;
    }

    static Mat winner() {
        int[] counts = {0,0,0,0,0,0,0,0,0,0,0,1,4,10,4,
            0,17,18,6,6,4,13,11,13,13,5,30,15,32,8,
            0,21,24,34,37,12,40,24,22,13,13,18,8,16,0,
            0,5,2,3,3,0,0,0,0,0,0,0,0,0,0};
        Mat m = Mat.zeros(180,320,CvType.CV_8UC3);
        for (int i=0;i<counts.length;i++) for (int j=0;j<counts[i];j++)
            fill(m,7*(i%15)+j%7,7*(i/15)+j/7,1,1,255,245,185);
        return m;
    }

    static boolean near(Point p, double x, double y) {
        return p != null && Math.abs(p.x-x) < 1.1 && Math.abs(p.y-y) < 1.1;
    }

    public static void main(String[] args) throws Exception {
        System.load(args[0]);
        var root = PylaConfig.class.getDeclaredField("rootDir");
        root.setAccessible(true);
        root.set(null,new File("app/src/main/assets/pyla"));
        var finder = StateFinder.INSTANCE;
        var win = StateFinder.class.getDeclaredMethod("winnerHeading",Mat.class);
        win.setAccessible(true);
        var cues = PhoneVisualCues.INSTANCE;
        var failures = new ArrayList<String>();
        int cases = 0;
        for (int h : new int[]{540,640,720}) for (int[] d : new int[][]{
                {1920,1080},{2160,1080},{2340,1080},{3200,1440},{2560,1600},{2048,1536}}) {
            int w = (int)(d[0] * ((double)h/d[1])) / 2 * 2;
            int cw = Math.min(w,(int)Math.round(h*16.0/9));
            int ch = d[0]*9 >= d[1]*16 ? h : (int)Math.round(w*9.0/16);
            int x = (w-cw)/2, y = (h-ch)/2;
            for (String cue : List.of("news","progress","bling","winner")) {
                Mat src = switch(cue) {
                    case "news" -> news(); case "progress" -> progress();
                    case "bling" -> bling(); default -> winner();
                };
                Mat full = Mat.zeros(h,w,CvType.CV_8UC3);
                Mat panel = full.submat(new Rect(cue.equals("winner")?0:x,cue.equals("winner")?0:y,cw,ch));
                try {
                    for (int pass=0;pass<2;pass++) {
                        if (pass==1) switch(cue) {
                            case "news" -> fill(src,147,59,8,8,220,220,220);
                            case "progress" -> fill(src,538,23,36,23,234,50,45);
                            case "bling" -> fill(src,65,66,30,12,60,130,245);
                            default -> src.setTo(new Scalar(0));
                        }
                        Imgproc.resize(src,panel,panel.size(),0,0,Imgproc.INTER_NEAREST_EXACT);
                        Point hit = null;
                        boolean ok = switch(cue) {
                            case "news" -> (hit=finder.newsMargin(full))!=null;
                            case "progress" -> (hit=finder.progressClose(full))!=null;
                            case "bling" -> cues.isBlingReveal$app_debug(full);
                            default -> (boolean)win.invoke(finder,full);
                        };
                        if (ok != (pass==0) || (hit!=null && !(cue.equals("news") ?
                            near(hit,x+cw*151.0/160,y+ch*63.0/90) : near(hit,x+cw*556.0/640,y+ch*34.0/360))))
                            failures.add(w+"x"+h+":"+cue+":"+pass);
                        cases++;
                    }
                } finally { panel.release(); full.release(); src.release(); }
            }
        }
        System.out.println("cases="+cases+" failures="+failures.size()+" "+failures);
        if (!failures.isEmpty()) throw new AssertionError("Geometry matrix");
    }
}
