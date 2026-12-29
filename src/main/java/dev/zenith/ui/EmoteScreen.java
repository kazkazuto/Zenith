package dev.zenith.ui;

import dev.zenith.cape.CapePreview;
import dev.zenith.cape.Capes;
import dev.zenith.feature.emote.Emotes;
import dev.zenith.feature.emote.Move;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static dev.zenith.ui.Draw.*;

public final class EmoteScreen extends FrostedScreen {
    private final Screen parent;
    private final boolean demo;
    private final List<Hit> hits=new ArrayList<>();
    private record Hit(int x,int y,int w,Runnable click) {}
    private long start=Util.getMillis(),paused=-1;
    private int mx,my,trackX,trackW,trackY,stage;
    private float yaw;
    private List<Move> entries=List.of();
    private String id="scenario";
    private boolean rotating,scrubbing;

    private EmoteScreen(Screen parent,boolean demo) {
        super(Component.literal("Emote studio"));
        this.parent=parent; this.demo=demo;
        if(!demo) Emotes.wake();
    }
    public static void open() {
        var mc=Minecraft.getInstance();
        mc.setScreen(new EmoteScreen(mc.screen,false));
    }
    public static EmoteScreen preview() { return new EmoteScreen(null,true); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
    public static EmoteScreen previewAt(String id,long ms) {
        var screen=preview();
        screen.id=id; screen.paused=ms;
        return screen;
    }
    private void button(GuiGraphicsExtractor g,int x,int y,int w,String title,boolean active,Runnable action) {
        boolean over=inside(mx,my,x,y,w,17);
        int c=FriendsScreen.accent(x,y);
        round(g,x,y,w,17,5,active?Anim.withAlpha(c,.35f):over?Theme.CARD_HOVER:0x77070917);
        if(active) roundOutline(g,x,y,w,17,5,c);
        textCentered(g,font,fit(font,title,w-4),x+w/2,y+5,over||active?Theme.TEXT:0xFFD0D4E7);
        hits.add(new Hit(x,y,w,action));
    }
    private void play(String id) {
        if(demo) return;
        minecraft.setScreen(null); Emotes.command(id);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float tick) {
        Theme.refresh(); mx=mouseX; my=mouseY; hits.clear();
        int w=Math.min(width-10,478),h=Math.min(height-10,338),x=(width-w)/2,y=(height-h)/2;
        rect(g,0,0,width,height,0x55050914);
        FriendsScreen.panel(g,x,y,w,h);
        x+=9; w-=18;
        button(g,x,y+7,36,"Done",false,this::onClose);
        text(g,font,demo?"Preview":"Emote studio",x+44,y+12,Theme.TEXT);
        Move move=Move.get(id);
        textRight(g,font,demo || move==null?"Local only":Emotes.status(),x+w,y+12,FriendsScreen.accent(x,y));
        rect(g,x,y+29,w,1,Theme.LINE);
        if(move==null || !move.available()) {
            textCentered(g,font,"Motion test clip unavailable",width/2,height/2,Theme.MUTED);
            return;
        }
        if(entries.isEmpty() || entries.getFirst().page()!=move.page()) entries=Move.page(move.page());
        var moves=entries;
        int listW=Math.min(112,w/3),step=Math.min(23,(h-60)/moves.size());
        for(int i=0;i<2;i++) {
            int page=i;
            button(g,x+i*(listW+3)/2,y+32,(listW-3)/2,"Page "+(i+1),move.page()==i,()->{
                var choices=Move.page(page);
                if(!choices.isEmpty()) select(choices.getFirst().command());
            });
        }
        for(int i=0;i<moves.size();i++) {
            Move entry=moves.get(i);
            button(g,x,y+52+i*step,listW,entry.label(),entry==move,()->select(entry.command()));
        }
        x+=listW+7; w-=listW+7;
        long age=paused>=0?paused:(Util.getMillis()-start)%move.duration();
        trackX=x; trackW=w; trackY=y+h-40; stage=y+35;
        round(g,x,stage,w,trackY-stage-19,8,0x65070815);
        model(g,move,age,yaw,x,stage,w,trackY-stage-19);
        text(g,font,move.traversal()?"Walk forward to travel":"Drag to rotate",x,trackY-14,Theme.MUTED);
        textRight(g,font,String.format(Locale.ROOT,"%.1f / %.1f s",age*.001,move.duration()*.001),x+w,trackY-14,Theme.TEXT);
        int progress=(int)(w*age/move.duration()),accent=FriendsScreen.accent(x,y);
        round(g,x,trackY,w,4,2,Theme.LINE);
        if(progress>0) round(g,x,trackY,progress,4,2,accent);
        round(g,x+progress-3,trackY-2,7,8,3,Theme.TEXT);
        button(g,x,trackY+12,Math.min(52,(w-56)/3),paused>=0?"Resume":"Pause",false,()->{
            if(paused<0) paused=age;
            else { start=Util.getMillis()-paused; paused=-1; }
        });
        int block=Math.min(52,(w-56)/3);
        button(g,x+block+3,trackY+12,block,"Reset",false,()->{ start=Util.getMillis(); paused=-1; yaw=0; });
        boolean join=Emotes.joinable();
        button(g,x+(block+3)*2,trackY+12,block,join?"Join":"Stop",false,()->play(join?"join":"stop"));
        button(g,x+(block+3)*3,trackY+12,w-(block+3)*3,demo?"Preview only":"Play",!demo,()->play(move.id()));
    }
    private void select(String choice) {
        id=choice; paused=-1; start=Util.getMillis(); yaw=0;
    }
    static void model(GuiGraphicsExtractor g,Move selected,long age,float yaw,int x,int y,int w,int h) {
        model(g,selected,age,yaw,x,y,w,h,false);
    }
    static void model(GuiGraphicsExtractor g,Move selected,long age,float yaw,int x,int y,int w,int h,boolean thumbnail) {
        if(!selected.available()) return;
        var s=new Move.Preview();
        s.thumbnail=thumbnail; s.skin=CapePreview.skin(); s.id=Capes.PREVIEW_ID;
        s.showHat=s.showJacket=s.showLeftPants=s.showRightPants=s.showLeftSleeve=s.showRightSleeve=true;
        s.boundingBoxWidth=.6f; s.boundingBoxHeight=1.8f; s.eyeHeight=1.62f; s.bodyRot=180;
        s.frame=new Move.Frame(selected,age);
        boolean tall=selected.id().equals("mikumiku") || selected.id().equals("snowmix");
        float scale=thumbnail?Math.min(h/2.26f,w/2.35f):Math.min((h-3)/(tall?3.09f:selected.page()==1?2.79f:2.52f),w/(selected.effects()?3.25f:2.65f));
        Quaternionf camera=new Quaternionf().rotateX((float)Math.toRadians(-10));
        var rot=new Quaternionf().rotateZ((float)Math.PI).mul(camera).rotateY((float)Math.toRadians(-yaw));
        g.enableScissor(x,y,x+w,y+h);
        g.entity(s,scale,new Vector3f(0,thumbnail?1.01f:tall?1.36f:selected.page()==1?1.21f:1.07f,0),rot,camera,x,y,x+w,y+h);
        g.disableScissor();
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        if(e.button()!=0) return false;
        for(var hit:hits) if(inside(e.x(),e.y(),hit.x,hit.y,hit.w,17)) { hit.click.run(); return true; }
        if(trackW==0 || Move.get(id)==null) return false;
        scrubbing=inside(e.x(),e.y(),trackX-3,trackY-5,trackW+6,14);
        if(scrubbing) seek(e.x());
        rotating=inside(e.x(),e.y(),trackX,stage,trackW,trackY-stage-19);
        return scrubbing || rotating;
    }
    private void seek(double x) {
        paused=(long)(Math.clamp((x-trackX)/trackW,0,1)*(Move.get(id).duration()-1));
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if(scrubbing) seek(e.x());
        if(rotating) yaw+=dx*1.6f;
        return scrubbing || rotating;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { rotating=scrubbing=false; return false; }
}
