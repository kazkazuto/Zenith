package dev.zenith.ui;

import dev.zenith.feature.price.Achievements;
import dev.zenith.feature.price.Achievements.Reward;
import dev.zenith.feature.price.Medals;
import java.time.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import static dev.zenith.ui.Draw.*;

public final class AchievementScreen extends FrostedScreen {
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.US).withZone(ZoneId.systemDefault());
    private static final String[] FILTER={"All","In progress","Earned"};
    private static final int GOLD=0xFFFFD074, GREEN=0xFF70E2B3, WHITE=0xFFF3F3FF, SOFT=0xFFBBC2D8;
    private final EnumMap<Reward,ItemStack> icons=new EnumMap<>(Reward.class);
    private final Screen parent;
    private final Medals demo;
    private final TextField search=new TextField(48);
    private final List<Hit> hits=new ArrayList<>();
    private record Hit(int x,int y,int w,int h,Runnable click) {}
    private boolean focus,rewards;
    private Reward confirm;
    private int goalsScroll;
    private static final int ROW=37;
    private int group,filter,scroll,limit,mx,my;
    private MenuTooltip tip;

    private AchievementScreen(Screen parent, Medals demo) {
        super(Component.literal("Achievements"));
        this.parent=parent; this.demo=demo;
    }
    public static void open() {
        var mc=Minecraft.getInstance();
        mc.setScreen(new AchievementScreen(mc.screen,null));
    }
    public static void shop() {
        var mc=Minecraft.getInstance();
        var screen=new AchievementScreen(mc.screen,null);
        screen.rewards=true;
        mc.setScreen(screen);
    }
    public static AchievementScreen preview() { return new AchievementScreen(null,Medals.sample()); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }

    private void button(GuiGraphicsExtractor g,int x,int y,int w,String title,boolean active,Runnable action) {
        int accent=FriendsScreen.accent(x,y);
        boolean over=inside(mx,my,x,y,w,17);
        round(g,x,y,w,17,5,active?Anim.withAlpha(accent,.34f):over?0x35FFFFFF:0x65070816);
        roundOutline(g,x,y,w,17,5,active?accent:0x26FFFFFF);
        textCentered(g,font,fit(font,title,w-4),x+w/2,y+5,over||active?WHITE:SOFT);
        hits.add(new Hit(x,y,w,17,action));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float tick) {
        Theme.refresh();
        mx=mouseX; my=mouseY; hits.clear(); tip=null;
        int w=Math.min(width-10,536),h=Math.min(height-10,356),x=(width-w)/2,y=(height-h)/2;
        var data=demo==null?Achievements.current():demo;
        rect(g,0,0,width,height,0x50050914);
        FriendsScreen.panel(g,x,y,w,h);
        x+=10; w-=20;
        button(g,x,y+7,36,"Done",false,this::onClose);
        text(g,font,demo==null?"Achievements":"Preview",x+43,y+12,WHITE);
        if(data==null) {
            textCentered(g,font,Achievements.on()?"Waiting for your DragSim history…":"Turn on Achievements to start.",x+w/2,y+h/2,SOFT);
            return;
        }
        button(g,x+w-53,y+7,53,rewards?"Goals":"Shop",rewards,()->{
            if(!rewards) goalsScroll=scroll;
            rewards=!rewards;
            scroll=rewards?0:goalsScroll;
            confirm=null;
        });
        textRight(g,font,data.balance()+" pts",x+w-62,y+12,GOLD);
        int top=y+33, bottom=y+h-9;
        if(rewards) shop(g,data,x,top,w,bottom);
        else {
            int cols=w>=354?8:4;
            for(int i=0;i<Medals.GROUPS.size();i++) {
                int tx=x+w*(i%cols)/cols, ty=top+19*(i/cols), tw=x+w*(i%cols+1)/cols-tx;
                int id=i;
                boolean over=inside(mx,my,tx,ty,tw,17);
                if(i==group || over) round(g,tx,ty,tw,17,5,i==group?Anim.withAlpha(FriendsScreen.accent(tx,ty),.28f):0x18FFFFFF);
                textCentered(g,font,Medals.GROUPS.get(i),tx+tw/2,ty+5,i==group?WHITE:SOFT);
                hits.add(new Hit(tx,ty,tw,17,()->change(id-group)));
            }
            top+=cols==8?22:41;
            int input=Math.max(62,w-251), searchX=x+6;
            round(g,x,top,input,17,5,0x74060917);
            if(focus) roundOutline(g,x,top,input,17,5,FriendsScreen.accent(x,top));
            if(search.isEmpty()&&!focus) text(g,font,"Search",x+6,top+5,SOFT);
            else search.draw(g,font,searchX,top+5,input-12,WHITE,focus);
            hits.add(new Hit(x,top,input,17,()->{focus=true; search.click(font,searchX,input-12,mx,false);}));
            int tx=x+input+6;
            for(int i=0;i<FILTER.length;i++) {
                int id=i, tw=font.width(FILTER[i])+10;
                button(g,tx,top,tw,FILTER[i],filter==i,()->{filter=id;scroll=0;});
                tx+=tw+3;
            }
            String count=data.dates.size()+" / "+Medals.ALL.size();
            if(x+w-tx>font.width(count)) textRight(g,font,count,x+w,top+5,SOFT);
            top+=24;
            var found=filtered(data);
            int room=bottom-top;
            window(g,x,top,w,room,found.size()*ROW);
            if(found.isEmpty()) textCentered(g,font,"No matching goals",x+w/2,top+16,SOFT);
            for(int i=scroll/ROW;i<found.size() && i*ROW-scroll<room;i++)
                row(g,data,found.get(i),x,top+i*ROW-scroll,w-9,top,bottom);
            g.disableScissor();
        }
        if(tip!=null) tip.beside(g,font,mx,my,width,height,-1,my,my+4);
    }

    private void shop(GuiGraphicsExtractor g,Medals data,int x,int top,int w,int bottom) {
        text(g,font,fit(font,"Cosmetics",w-100),x,top+3,SOFT);
        textRight(g,font,data.points()+" pts earned",x+w,top+3,GOLD);
        top+=20;
        int cols=w>=382?2:1, cw=(w-9-(cols-1)*6)/cols;
        int pitch=Math.clamp((bottom-top)/3,72,88);
        window(g,x,top,w,bottom-top,pitch*((Reward.values().length+cols-1)/cols));
        for(var r:Reward.values()) {
            int left=x+(r.ordinal()%cols)*(cw+6), y=top+pitch*(r.ordinal()/cols)-scroll;
            if(y+pitch<=top || y>=bottom) continue;
            boolean owned=data.owned.contains(r.name()), wearing=data.worn.contains(r.name());
            boolean canBuy=data.balance()>=r.cost;
            int color=wearing?GREEN:owned?SOFT:GOLD;
            round(g,left,y,cw,pitch-5,6,wearing?0x3744B68F:0x69060B15);
            round(g,left+5,y+3,18,18,4,0x22FFFFFF);
            g.item(icons.computeIfAbsent(r,key -> new ItemStack(switch(key) {
                case TITLE -> Items.NAME_TAG;
                case BADGE -> Items.NETHER_STAR;
                case STARS -> Items.AMETHYST_SHARD;
                case SALUTE -> Items.FIREWORK_ROCKET;
                case NOVA -> Items.FIRE_CHARGE;
                case CAPE -> Items.ELYTRA;
            })),left+6,y+4);
            text(g,font,r.name,left+28,y+8,WHITE);
            textRight(g,font,owned?"Owned":r.cost+" pts",left+cw-9,y+8,color);
            int ty=y+23;
            for(String line:wrap(font,r.detail,cw-18)) {
                text(g,font,line,left+9,ty,SOFT);
                ty+=10;
            }
            int by=y+pitch-25;
            if(demo!=null || !owned && !canBuy) {
                text(g,font,demo!=null?"Preview only":(r.cost-data.balance())+" more points needed",left+9,by+4,SOFT);
            } else if(by>=top && by+17<=bottom) {
                if(owned) button(g,left+8,by,68,r==Reward.SALUTE?"Play":wearing?"Remove":"Equip",wearing,()->{
                    Achievements.equip(r);
                    if(r==Reward.SALUTE) minecraft.setScreen(null);
                });
                else if(confirm==r) {
                    button(g,left+8,by,86,"Spend "+r.cost+" pts",true,()->{Achievements.buy(r);confirm=null;});
                    button(g,left+99,by,53,"Cancel",false,()->confirm=null);
                } else button(g,left+8,by,60,"Buy",false,()->confirm=r);
            }
        }
        g.disableScissor();
    }
    private void change(int direction) {
        group=Math.floorMod(group+direction,Medals.GROUPS.size()); scroll=0;
    }
    private List<Medals.Goal> filtered(Medals data) {
        String query=search.text().strip().toLowerCase(Locale.ROOT);
        List<Medals.Goal> out=new ArrayList<>();
        for(var goal:Medals.ALL) {
            boolean earned=data.dates.containsKey(goal.id());
            if(group>0 && !goal.group().equals(Medals.GROUPS.get(group))) continue;
            if(filter==1 && earned || filter==2 && !earned) continue;
            if(!query.isEmpty()) {
                String key=goal.secret()&&!earned?"secret "+goal.hint():goal.name()+" "+goal.text()+" "+goal.tier()+" "+goal.group();
                if(!key.toLowerCase(Locale.ROOT).contains(query)) continue;
            }
            out.add(goal);
        }
        return out;
    }
    private void window(GuiGraphicsExtractor g,int x,int y,int w,int h,int total) {
        limit=Math.max(0,total-h); scroll=Math.clamp(scroll,0,limit);
        Scrollbar.draw(g,x+w-4,y,h,total,scroll,v -> scroll=v);
        g.enableScissor(x,y,x+w,y+h);
    }
    private void row(GuiGraphicsExtractor g,Medals data,Medals.Goal goal,int x,int y,int w,int top,int bottom) {
        Long when=data.dates.get(goal.id());
        boolean earned=when!=null, secret=goal.secret()&&!earned;
        boolean over=my>=top && my<bottom && inside(mx,my,x,y,w,ROW-2);
        String name=secret?"Hidden goal":goal.name();
        String desc=secret?goal.hint():goal.text();
        String progress=earned?DATE.format(Instant.ofEpochMilli(when)):secret?"?":goal.amount(data.value(goal))+" / "+goal.amount(goal.need());
        int right=x+w-8;
        if(over) round(g,x,y,w,ROW-2,4,0x1FFFFFFF);
        if(earned) {
            circle(g,x+10,y+16,7,0x3924E99C);
            textCentered(g,font,"✔",x+10,y+12,GREEN);
        } else textCentered(g,font,secret?"?":"◆",x+10,y+12,secret?SOFT:goal.tier().color);
        text(g,font,name,x+24,y+6,WHITE);
        textRight(g,font,goal.tier().points+" pts",right,y+6,earned?GREEN:GOLD);
        int space=w-42-(secret?0:font.width(progress));
        text(g,font,fit(font,desc,space),x+24,y+18,SOFT);
        if(!secret) textRight(g,font,progress,right,y+18,SOFT);
        if(!earned && !secret) {
            int len=w-32;
            round(g,x+24,y+30,len,2,1,0x35FFFFFF);
            int filled=(int)(len*data.value(goal)/goal.need());
            if(filled>0) round(g,x+24,y+30,filled,2,1,FriendsScreen.accent(x,y));
        } else rect(g,x+24,y+33,w-32,1,0x19FFFFFF);
        if(over && (mx<x+21 || font.width(desc)>space))
            tip=new MenuTooltip(name,desc,goal.group()+"  ·  "+goal.tier().name());
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        focus=false;
        mx=(int)e.x(); my=(int)e.y();
        if(e.button()==0) for(var hit:hits) if(inside(e.x(),e.y(),hit.x,hit.y,hit.w,hit.h)) { hit.click.run(); return true; }
        return false;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        scroll=Math.clamp(scroll-(int)Math.round(dy*30),0,limit); return true;
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if(e.key()==256) { if(confirm!=null) confirm=null; else if(focus) focus=false; else onClose(); return true; }
        if(focus) { if(search.key(e)) scroll=0; return true; }
        if(!rewards && (e.key()==262 || e.key()==263)) { change(e.key()==262?1:-1); return true; }
        return super.keyPressed(e);
    }
    @Override public boolean charTyped(CharacterEvent e) {
        if(!focus) return false;
        search.type(e.codepointAsString()); scroll=0; return true;
    }
}
