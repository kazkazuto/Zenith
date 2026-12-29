package dev.zenith.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zenith.Keys;
import dev.zenith.Zenith;
import dev.zenith.feature.emote.*;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.joml.Matrix3x2f;
import static dev.zenith.ui.Draw.*;
import static java.lang.Math.*;

public final class EmoteWheel extends FrostedScreen {
    private static final double TAU=2*PI;
    private final boolean preview;
    private int selected=-1;
    private int lastX=Integer.MIN_VALUE,lastY;
    private List<Move> moves=List.of();
    private List<Move> catalog;
    private int page;
    private final long opened=Util.getMillis();
    private void setPage(int p) {
        page=p;
        moves=Move.page(p);
        choose(-1);
        lastX=Integer.MIN_VALUE;
    }

    public EmoteWheel() { this(false); }
    public EmoteWheel(boolean preview) {
        super(Component.literal("Emote wheel"));
        this.preview=preview;
    }
    @Override public boolean isPauseScreen() { return false; }

    public static int sector(double x,double y,int radius,int count) {
        if(count==0 || hypot(x,y)<radius*.46) return -1;
        return floorMod((int)round(atan2(x,-y)*count/TAU),count);
    }
    private void choose(int index) {
        selected=index;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(dy!=0 && !moves.isEmpty()) {
            setPage(floorMod(page-(int)signum(dy),2));
            choose(sector(x-width/2,y-height/2+5,min(172,min(width/2-9,height/2-19)),moves.size()));
        }
        return true;
    }
    @Override public void tick() {
        if(!preview && !Keys.held(Zenith.EMOTE_KEY)) {
            minecraft.setScreen(null);
            if(selected>=0 && selected<moves.size()) Emotes.command(moves.get(selected).command());
        }
    }
    private static String title(Move m) {
        return switch(m.id()) {
            case "planetary_vibe" -> "Planetary";
            case "imakittykitty" -> "Kitty Kitty";
            default -> m.label();
        };
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
        Theme.refresh();
        int x=width/2,y=height/2-5,r=min(172,min(x-9,y-14));
        rect(g,0,0,width,height,0x53090716);
        if(catalog!=Move.all()) { catalog=Move.all(); setPage(0); }
        if(moves.isEmpty()) {
            textCentered(g,font,"Dance clips unavailable",x,y,Theme.MUTED);
            return;
        }
        if(mx!=lastX || my!=lastY) {
            choose(sector(mx-x,my-y,r,moves.size()));
            lastX=mx; lastY=my;
        }
        int accent=FriendsScreen.accent(x,y);
        var bounds=new ScreenRectangle(x-r-2,y-r-2,2*r+4,2*r+4);
        g.guiRenderState.addGuiElement(new Ring(new Matrix3x2f(g.pose()),bounds,x,y,r,moves.size(),selected,accent));
        for(int i=0;i<moves.size();i++) {
            double a=i*TAU/moves.size();
            int cx=x+(int)round(sin(a)*r*.75),cy=y-(int)round(cos(a)*r*.75);
            Move move=moves.get(i);
            boolean hot=i==selected;
            int half=(int)(r*(hot?.174:.164));
            // Sample the actual articulated model. Small previews skip particle systems.
            long time=(Util.getMillis()-opened+highlight(move))%move.duration();
            int cyModel=cy-(int)(r*.069);
            EmoteScreen.model(g,move,time,-11,cx-half,cyModel-half,half*2,half*2,true);
            String name=title(move);
            float scale=min(1f,min(r*.008f,(float)(r*(moves.size()==9?.365:.43))/max(1,font.width(name))));
            g.pose().pushMatrix();
            g.pose().translate(cx,cy+r*(moves.size()==9 && i==6?.091f:.113f)).scale(scale);
            textCentered(g,font,name,0,0,i==selected?0xFFFFFFFF:0xFFD5D4EA);
            g.pose().popMatrix();
        }
        if(selected<0) {
            textCentered(g,font,"Emotes   "+(page+1)+" / 2",x,y-12,accent);
            textCentered(g,font,"Aim to preview",x,y+4,Theme.TEXT);
        } else {
            Move m=moves.get(selected);
            int half=(int)(r*.41f);
            EmoteScreen.model(g,m,(Util.getMillis()-opened+highlight(m))%m.duration(),0,x-half,y-half,half*2,half*2-12);
            String label=m.label();
            float scale=min(1f,r*.71f/font.width(label));
            g.pose().pushMatrix();
            g.pose().translate(x,y+r*.275f).scale(scale);
            textCentered(g,font,label,0,0,Theme.TEXT);
            g.pose().popMatrix();
        }
        String hint="Scroll   "+(page+1)+"/2    ·    "+(preview?"Preview only":selected<0?"Release to cancel":"Release to play");
        int w=font.width(hint)+16;
        round(g,x-w/2,y+r+3,w,15,6,0xDD100F1F);
        textCentered(g,font,hint,x,y+r+7,Theme.TEXT);
    }

    private static int highlight(Move m) {
        return switch(m.id()) {
            case "motion" -> 7100;
            case "planetary_vibe" -> 6050;
            case "poki" -> 2800;
            case "drake" -> 2200;
            case "switchway" -> 2730;
            case "imakittykitty" -> 745;
            case "billybounce" -> 2070;
            case "truelove" -> 750;
            case "mikubeam" -> 5140;
            case "mikumiku" -> 1900;
            case "snowmix" -> 930;
            case "mine" -> 1400;
            case "mystery" -> 890;
            case "sixseven" -> 580;
            default -> 800;
        };
    }
    private record Ring(Matrix3x2f pose,ScreenRectangle bounds,int x,int y,int r,int count,int active,int accent) implements GuiElementRenderState {
        @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
        @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        @Override public ScreenRectangle scissorArea() { return null; }
        private void point(VertexConsumer v,double a,double radius,int color) {
            v.addVertexWith2DPose(pose,(float)(x+sin(a)*radius),(float)(y-cos(a)*radius)).setColor(color);
        }
        private void band(VertexConsumer v,double a,double b,double ri,double ro,int inner,int outer) {
            point(v,a,ro,outer); point(v,a,ri,inner); point(v,b,ri,inner); point(v,b,ro,outer);
        }
        @Override public void buildVertices(VertexConsumer v) {
            int steps=24;
            for(int i=0;i<count;i++) {
                boolean hot=active==i;
                double a=TAU*i/count,half=PI/count-1.3/r;
                int tint=hot?(accent&0xFFFFFF)|0xFF000000:0xFF56516D;
                int inner=hot?0xF752335B:0xF5221C31, outer=hot?Anim.withAlpha(accent,.86f):0xEF141523;
                for(int j=0;j<steps;j++) {
                    double l=a-half+2*half*j/steps,h=l+2*half/steps;
                    band(v,l,h,.49*r,r,inner,outer);
                    band(v,l,h,r-(hot?2.5:1),r,tint,tint);
                    double c=TAU*(i*steps+j)/(steps*count);
                    double end=c+TAU/(steps*count);
                    band(v,c,end,0,.466*r,0xFF30213D,0xFE181629);
                    band(v,c,end,.466*r,.466*r+1,0xFF6D627D,0xFF6D627D);
                    if(hot) band(v,l,h,.49*r,.49*r+1.4,0xFFFFE8FF,tint);
                }
            }
        }
    }
}
