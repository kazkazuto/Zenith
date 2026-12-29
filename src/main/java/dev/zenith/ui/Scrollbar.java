package dev.zenith.ui;

import java.util.ArrayList;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Tracks only bars painted in the current frame. Capture ends on release or a screen change. */
public final class Scrollbar {
    private record Bar(float x, float y, float width, float height, float top, float thumb, int limit, IntConsumer set) {}
    private static final ArrayList<Bar> bars = new ArrayList<>();
    private static Screen owner;
    private static Bar grabbed;
    private static double grab;
    private static int mx,my;

    public static void init() {
        ScreenEvents.BEFORE_INIT.register((mc,screen,w,h) -> {
            ScreenEvents.beforeExtract(screen).register((s,g,x,y,t) -> {
                if(owner!=s) grabbed=null;
                owner=s;
                mx=x; my=y;
                bars.clear();
            });
            ScreenEvents.remove(screen).register(s -> {
                if(owner==s) { owner=null; bars.clear(); grabbed=null; }
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s,e) -> e.button()!=0 || !press(s,e.x(),e.y()));
            ScreenMouseEvents.allowMouseDrag(screen).register((s,e,dx,dy) -> e.button()!=0 || !drag(s,e.y()));
            ScreenMouseEvents.allowMouseRelease(screen).register((s,e) -> {
                if(e.button()!=0 || grabbed==null || owner!=s) return true;
                grabbed=null;
                return false;
            });
        });
    }

    static boolean press(Screen s,double x,double y) {
        grabbed=null;
        if(s!=owner) return false;
        for(int i=bars.size()-1;i>=0;i--) {
            Bar b=bars.get(i);
            if(!over(b,x,y)) continue;
            grabbed=b;
            if(y>=b.top && y<b.top+b.thumb) grab=y-b.top;
            else { grab=b.thumb/2; drag(s,y); }
            return true;
        }
        return false;
    }
    static boolean drag(Screen s,double y) {
        Bar b=grabbed;
        if(b==null || owner!=s) return false;
        double fraction=(y-b.y-grab)/(b.height-b.thumb);
        b.set.accept((int)Math.round(Math.clamp(fraction,0,1)*b.limit));
        return true;
    }
    private static boolean over(Bar b,double x,double y) {
        return Math.abs(x-b.x)<=b.width && y>=b.y && y<b.y+b.height;
    }
    public static void draw(GuiGraphicsExtractor g,int x,int y,int h,int total,float offset,IntConsumer set) {
        if(h<6 || total<=h) return;
        int limit=total-h;
        int thumb=Math.clamp(Math.round(h*(float)h/total),Math.min(h-2,18),h-1);
        int dy=Math.round((h-thumb)*Math.clamp(offset/limit,0f,1f));
        var m=g.pose();
        float scale=m.m11();
        if(scale<=0 || m.m00()<=0) return;
        Bar b=new Bar((x+1)*m.m00()+m.m20(),y*scale+m.m21(),Math.max(4,5*m.m00()),h*scale,
            (y+dy)*scale+m.m21(),thumb*scale,limit,set);
        if(owner!=null) bars.add(b);
        boolean hot=over(b,mx,my) || grabbed!=null && grabbed.x==b.x && grabbed.y==b.y;
        Draw.round(g,x-1,y,5,h,2,0x22FFFFFF);
        Draw.round(g,x-1,y+dy,5,thumb,2,hot?FriendsScreen.accent(x,y):0xBFCBD2EB);
    }
}
