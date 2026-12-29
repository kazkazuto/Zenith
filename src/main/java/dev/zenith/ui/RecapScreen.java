package dev.zenith.ui;

import dev.zenith.feature.Screenshots;
import dev.zenith.feature.price.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import java.io.File;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static dev.zenith.ui.Draw.*;

/** One session at a time, with the others down the side to look back at or compare with. */
public final class RecapScreen extends Screen {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d",Locale.US).withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("MMM d, h:mm a",Locale.US).withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FILE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss",Locale.US).withZone(ZoneId.systemDefault());
    private final Screen parent;
    private final List<PlaySession> preview;
    private final Map<String,ItemStack> icons = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private List<PlaySession> sessions = List.of();
    private List<PlaySession.Line> highlights = List.of();
    private List<Map.Entry<String,PlaySession.Loot>> drops = List.of();
    private PlaySession shown, other;
    private boolean comparing, busy, deleting;
    private int mx, my, scroll, limit, listScroll, listLimit, listRight;
    private long readAt;
    private String tip;
    private record Hit(int x,int y,int w,int h,Runnable action) {}

    private RecapScreen(Screen parent, List<PlaySession> preview) {
        super(Component.literal("Session Recap"));
        this.parent=parent;
        this.preview=preview;
    }
    public static void open() {
        var mc=Minecraft.getInstance();
        SessionRecap.refresh();
        mc.setScreen(new RecapScreen(mc.screen,null));
    }
    public static RecapScreen preview() { return new RecapScreen(null,SessionRecap.samples()); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float tick) {
        // Left the server: there is no game behind it to look through to.
        if (minecraft.level==null) super.extractBackground(g,x,y,tick);
    }
    @Override public void removed() { FriendsScreen.unfrost(); super.removed(); }
    @Override public void onClose() { minecraft.setScreen(parent); }

    private void pick(PlaySession s) {
        if (comparing && s!=shown) other=s;
        else { shown=s; comparing=false; other=null; }
        scroll=0; readAt=0; deleting=false;
    }
    private void read() {
        long now=System.currentTimeMillis();
        if (now<readAt) return;
        readAt=now+1000;
        sessions=preview!=null?preview:SessionRecap.all();
        if (shown==null || !sessions.contains(shown)) { shown=sessions.isEmpty()?null:sessions.getFirst(); comparing=false; other=null; }
        if (shown==null) return;
        highlights=shown.highlights(SessionRecap.least(),true);
        drops=shown.notable(SessionRecap.least());
    }
    private boolean over(int x,int y,int w,int h) { return inside(mx,my,x,y,w,h); }
    private void button(GuiGraphicsExtractor g,int x,int y,int w,String label,boolean active,String hint,Runnable action) {
        int c=FriendsScreen.accent(x,y);
        boolean hover=over(x,y,w,16);
        round(g,x,y,w,16,5,active?c:hover?0x45FFFFFF:0x6607101E);
        textCentered(g,font,fit(font,label,w-4),x+w/2,y+4,active?0xFF101424:Theme.TEXT);
        if (hover && hint!=null) tip=hint;
        hits.add(new Hit(x,y,w,16,action));
    }
    private String day(PlaySession s) { return s==SessionRecap.current() || preview!=null && s==preview.getFirst()?"This session":DAY.format(Instant.ofEpochMilli(s.start)); }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float tick) {
        Theme.refresh();
        mx=mouseX; my=mouseY; hits.clear(); tip=null;
        int w=Math.min(width-12,558),h=Math.min(height-12,366),x=(width-w)/2,y=(height-h)/2;
        rect(g,0,0,width,height,0x69030813);
        FriendsScreen.panel(g,x,y,w,h);
        x+=9; w-=18;
        read();
        button(g,x,y+7,34,"Done",false,null,this::onClose);
        String title=preview==null?"Session Recap":"Preview · Sample data";
        if (shown==null) {
            text(g,font,title,x+41,y+11,Theme.TEXT);
            textCentered(g,font,"Play on DragSim for a minute to start your first recap.",width/2,height/2,Theme.MUTED);
            return;
        }
        int right=x+w;
        button(g,right-38,y+7,38,"Save",false,"Save the card with your screenshots",()->share(false)); right-=41;
        button(g,right-38,y+7,38,"Copy",false,"Copy the card as a picture",()->share(true)); right-=41;
        if (sessions.size()>1) {
            button(g,right-52,y+7,52,"Compare",comparing,"Put another session next to this one",()->{
                comparing=!comparing;
                other=comparing?sessions.stream().filter(s->s!=shown).findFirst().orElse(null):null;
                scroll=0; deleting=false;
            }); right-=55;
        }
        text(g,font,fit(font,title,right-x-45),x+41,y+11,Theme.TEXT);
        int top=y+36,bottom=y+h-8,side=w>=395?112:0;
        listRight=x+side;
        if (side>0) { list(g,x,top,side-8,bottom); x+=side; w-=side; }
        else if (sessions.size()>1) {
            button(g,x,top,18,"<",false,null,()->step(-1));
            var s=comparing?other:shown;
            textCentered(g,font,day(s)+"  ·  "+PlaySession.time(s.played),x+w/2,top+4,Theme.TEXT);
            button(g,x+w-18,top,18,">",false,null,()->step(1));
            top+=20;
        }
        if (comparing && other!=null) compare(g,x,top,w,bottom);
        else detail(g,x,top,w,bottom);
        if (tip!=null) tooltip(g,font,tip,mx,my,width,height);
    }
    private void step(int by) {
        int at=sessions.indexOf(comparing?other:shown),n=sessions.size();
        do at=Math.floorMod(at+by,n); while (comparing && sessions.get(at)==shown);
        pick(sessions.get(at));
    }
    private void list(GuiGraphicsExtractor g,int x,int y,int w,int bottom) {
        listLimit=Math.max(0,sessions.size()*31-(bottom-y));
        listScroll=Math.clamp(listScroll,0,listLimit);
        Scrollbar.draw(g,x+w+1,y,bottom-y,sessions.size()*31,listScroll,v -> listScroll=v);
        g.enableScissor(x,y,x+w,bottom);
        for (int i=listScroll/31;i<sessions.size();i++) {
            int yy=y+i*31-listScroll;
            if (yy>=bottom) break;
            var s=sessions.get(i);
            boolean on=s==shown,with=s==other,hover=my>=y && my<bottom && over(x,yy,w,28);
            round(g,x,yy,w,28,5,on?0x4DFFFFFF:hover||with?0x30FFFFFF:0x40081120);
            if (on||with) rect(g,x+2,yy+6,2,16,on?FriendsScreen.accent(x,yy):0xFFFFD385);
            text(g,font,fit(font,day(s),w-14),x+8,yy+4,Theme.TEXT);
            text(g,font,PlaySession.time(s.played),x+8,yy+16,on||with?Theme.TEXT:Theme.MUTED);
            if (!s.empty()) textRight(g,font,PlaySession.signed(s.profit()),x+w-6,yy+16,s.profit()<0?Theme.BAD:Theme.GOOD);
            hits.add(new Hit(x,Math.max(y,yy),w,Math.min(bottom,yy+28)-Math.max(y,yy),()->pick(s)));
        }
        g.disableScissor();
    }
    private void clip(GuiGraphicsExtractor g,int x,int y,int w,int bottom,int total) {
        int height=bottom-y;
        limit=Math.max(0,total-height);
        scroll=Math.clamp(scroll,0,limit);
        Scrollbar.draw(g,x+w-2,y,height,total,scroll,v -> scroll=v);
        g.enableScissor(x,y,x+w,bottom);
    }
    private int section(GuiGraphicsExtractor g,String title,String hint,int x,int y,int w) {
        text(g,font,title,x,y+4,FriendsScreen.accent(x,y));
        textRight(g,font,hint,x+w,y+4,Theme.MUTED);
        rect(g,x+font.width(title)+6,y+8,w-font.width(title)-(hint.isEmpty()?0:font.width(hint)+6)-6,1,0x38FFFFFF);
        return y+19;
    }
    private void icon(GuiGraphicsExtractor g,String name,int x,int y) {
        if (minecraft.level==null) return;
        ItemStack stack=icons.computeIfAbsent(name,k->{
            var item=Tracker.itemFor(k);
            return item==null || item.isEmpty()?new ItemStack(Items.NETHER_STAR):item;
        });
        g.item(stack,x,y);
    }
    private void detail(GuiGraphicsExtractor g,int x,int top,int w,int bottom) {
        var s=shown;
        List<PlaySession.Line> tiles=new ArrayList<>();
        tiles.add(new PlaySession.Line("Played",PlaySession.time(s.played),""));
        if (s.afk>=60_000) tiles.add(new PlaySession.Line("AFK",PlaySession.time(s.afk),""));
        if (!s.empty()) {
            tiles.add(new PlaySession.Line("Profit",PlaySession.signed(s.profit()),""));
            if (Double.isFinite(s.hourly())) tiles.add(new PlaySession.Line("Per hour",PlaySession.signed(s.hourly()),""));
        }
        int cols=w-6>=260?tiles.size():Math.min(2,tiles.size()),tall=(tiles.size()+cols-1)/cols*31;
        boolean two=w-6>=340;
        int lines=two?(highlights.size()+1)/2:highlights.size();
        var kills=s.ranked();
        int total=13+tall+(lines==0?0:22+lines*33)+(drops.isEmpty()?0:22+drops.size()*24)+(kills.isEmpty()?0:22+kills.size()*14)+(s!=SessionRecap.current()&&preview==null?22:0)+4;
        clip(g,x,top,w,bottom,total);
        int y=top-scroll;
        w-=6;
        text(g,font,fit(font,FULL.format(Instant.ofEpochMilli(s.start))+" – "+FULL.format(Instant.ofEpochMilli(s.end)),w),x+1,y+1,Theme.MUTED);
        y+=13;
        for (int i=0;i<tiles.size();i++) {
            var t=tiles.get(i);
            int cw=w/cols,xx=x+i%cols*cw,yy=y+i/cols*31;
            boolean money=t.label().equals("Profit")||t.label().equals("Per hour");
            round(g,xx,yy,cw-3,28,5,0x55081120);
            text(g,font,t.label(),xx+6,yy+4,Theme.MUTED);
            text(g,font,fit(font,t.value(),cw-13),xx+6,yy+16,money?s.profit()<0?Theme.BAD:Theme.GOOD:Theme.TEXT);
            if (my>=top && my<bottom && over(xx,yy,cw-3,28)) tip=switch (t.label()) {
                case "Profit" -> "Drops at their price when they landed: "+PriceMath.coins(s.earned())+(s.spent>0?". Slayer quests and caches: -"+PriceMath.coins(s.spent):"");
                case "Per hour" -> "Profit for each hour played, AFK time left out";
                case "AFK" -> "Not counted as time played";
                default -> "Time you were active";
            };
        }
        y+=tall;
        if (highlights.isEmpty() && drops.isEmpty() && kills.isEmpty()) {
            textCentered(g,font,"Nothing to show yet. Drops and kills appear here.",x+w/2,y+14,Theme.MUTED);
        }
        if (!highlights.isEmpty()) {
            y=section(g,"Highlights","",x,y+3,w);
            for (int i=0;i<highlights.size();i++) {
                var line=highlights.get(i);
                int cw=two?w/2:w,xx=x+(two?i%2*cw:0),yy=y+(two?i/2:i)*33;
                round(g,xx,yy,cw-3,30,5,0x4907101C);
                text(g,font,line.label(),xx+6,yy+5,Theme.MUTED);
                textRight(g,font,fit(font,line.note(),cw-20-font.width(line.label())),xx+cw-9,yy+5,Theme.FAINT);
                text(g,font,fit(font,line.value(),cw-15),xx+6,yy+17,Theme.TEXT);
                if (my>=top && my<bottom && over(xx,yy,cw-3,30)) tip=line.value()+(line.note().isEmpty()?"":" · "+line.note());
            }
            y+=lines*33;
        }
        if (!drops.isEmpty()) {
            y=section(g,"Notable drops",drops.size()+(drops.size()==1?" item":" items"),x,y+3,w);
            for (var drop : drops) {
                if (y+22>=top && y<bottom) {
                    var loot=drop.getValue();
                    round(g,x,y,w,22,5,0x4907101C);
                    icon(g,drop.getKey(),x+4,y+3);
                    String worth=loot.value>0?PriceMath.coins(loot.value):"No price",count="×"+String.format(Locale.US,"%,d",loot.count);
                    int room=w-38-font.width(worth)-font.width(count);
                    String name=fit(font,drop.getKey(),room);
                    text(g,font,name,x+25,y+7,Theme.TEXT);
                    text(g,font,count,x+31+font.width(name),y+7,Theme.MUTED);
                    textRight(g,font,worth,x+w-6,y+7,loot.value>0?0xFFFFD385:Theme.FAINT);
                    if (my>=top && my<bottom && over(x,y,w,22)) tip=loot.source+(shown.fresh.contains(drop.getKey())?" · New in your log":"");
                }
                y+=24;
            }
        }
        if (!kills.isEmpty()) {
            y=section(g,"Kills","",x,y+3,w);
            for (var kill : kills) {
                boolean boss=PlaySession.boss(kill.getKey());
                String count=String.format(Locale.US,"%,d",kill.getValue());
                text(g,font,fit(font,kill.getKey(),w-20-font.width(count)),x+6,y+2,boss?Theme.TEXT:Theme.MUTED);
                textRight(g,font,count,x+w-6,y+2,boss?Theme.TEXT:Theme.MUTED);
                y+=14;
            }
        }
        if (s!=SessionRecap.current() && preview==null && y+4>=top && y+20<=bottom)
            button(g,x+w-84,y+4,84,deleting?"Click again":"Delete session",deleting,deleting?"This can't be undone":null,()->{
                if (!deleting) { deleting=true; return; }
                SessionRecap.delete(s);
                deleting=false; readAt=0; scroll=0;
            });
        g.disableScissor();
    }
    private record Row(String label,double a,double b,java.util.function.DoubleFunction<String> say) {}
    private List<Row> rows(PlaySession a,PlaySession b) {
        List<Row> out=new ArrayList<>();
        out.add(new Row("Played",a.played,b.played,v->PlaySession.time((long)v)));
        if (Math.max(a.afk,b.afk)>=60_000) out.add(new Row("AFK",a.afk,b.afk,v->PlaySession.time((long)v)));
        out.add(new Row("Profit",a.profit(),b.profit(),PlaySession::signed));
        out.add(new Row("Per hour",a.hourly(),b.hourly(),PlaySession::signed));
        Set<String> names=new LinkedHashSet<>();
        a.ranked().forEach(k->names.add(k.getKey())); b.ranked().forEach(k->names.add(k.getKey()));
        for (String boss:names) if (PlaySession.boss(boss))
            out.add(new Row(boss,a.kills.getOrDefault(boss,0L),b.kills.getOrDefault(boss,0L),v->String.format(Locale.US,"%,.0f",v)));
        Set<String> skills=new LinkedHashSet<>(a.xp.keySet()); skills.addAll(b.xp.keySet());
        for (String skill:skills) out.add(new Row(PlaySession.title(skill)+" XP",a.xp.getOrDefault(skill,0d),b.xp.getOrDefault(skill,0d),PriceMath::coins));
        Set<String> items=new LinkedHashSet<>();
        a.notable(SessionRecap.least()).forEach(d->items.add(d.getKey())); b.notable(SessionRecap.least()).forEach(d->items.add(d.getKey()));
        for (String item:items) out.add(new Row(item,count(a,item),count(b,item),v->"×"+String.format(Locale.US,"%,.0f",v)));
        return out;
    }
    private static double count(PlaySession s,String item) { var d=s.drops.get(item); return d==null?0:d.count; }
    private void compare(GuiGraphicsExtractor g,int x,int top,int w,int bottom) {
        var rows=rows(shown,other);
        int c1=x+w*62/100,c2=x+w*81/100,c3=x+w-8;
        if (w>=300 && sessions.size()>2) text(g,font,fit(font,"Pick another to compare",w*62/100-font.width(day(shown))-16),x+4,top+2,Theme.FAINT);
        textRight(g,font,fit(font,day(shown),w*24/100),c1,top+2,FriendsScreen.accent(x,top));
        textRight(g,font,fit(font,day(other),w*18/100),c2,top+2,0xFFFFD385);
        textRight(g,font,"Change",c3,top+2,Theme.MUTED);
        top+=14;
        clip(g,x,top,w,bottom,rows.size()*18);
        int y=top-scroll;
        for (int i=0;i<rows.size();i++,y+=18) {
            var r=rows.get(i);
            if (y+18<top || y>=bottom) continue;
            if (i%2==0) round(g,x,y,w-4,17,4,0x3807101C);
            String a=Double.isFinite(r.a)?r.say.apply(r.a):"—",b=Double.isFinite(r.b)?r.say.apply(r.b):"—";
            text(g,font,fit(font,r.label,w*62/100-font.width(a)-10),x+6,y+5,Theme.TEXT);
            textRight(g,font,a,c1,y+5,Theme.TEXT);
            textRight(g,font,b,c2,y+5,Theme.MUTED);
            double by=r.a-r.b;
            if (Double.isFinite(by) && by!=0) {
                String change=(by>0?"+":"-")+r.say.apply(Math.abs(by)).replace("×","");
                textRight(g,font,change,c3,y+5,r.label.equals("AFK")||r.label.equals("Played")?Theme.MUTED:by>0?Theme.GOOD:Theme.BAD);
            }
        }
        g.disableScissor();
    }

    /** Settled here, then drawn and copied or saved on another thread. */
    private void share(boolean copy) {
        if (busy || shown==null) return;
        busy=true;
        var card=RecapImage.card(shown,SessionRecap.least(),!SessionRecap.nameHidden().on(),!SessionRecap.coinsHidden().on(),
            FriendsScreen.accent(width/2,height/2),FriendsScreen.base(false),FriendsScreen.base(true));
        File saved=new File(Screenshots.folder(),"recap-"+FILE.format(Instant.now())+".png");
        Thread.ofPlatform().daemon().name("Zenith recap card").start(()->{
            boolean ok=false;
            File file=saved;
            try {
                if (copy) file=File.createTempFile("zenith-recap",".png");
                ok=RecapImage.write(card,file) && (!copy || Screenshots.toClipboard(file));
            } catch (java.io.IOException e) {
                dev.zenith.Zenith.LOG.error("Could not share the recap",e);
            } finally {
                if (copy && file!=saved) file.delete();
            }
            boolean done=ok;
            Minecraft.getInstance().execute(()->{
                busy=false;
                Toasts.show(done?copy?"Recap copied, ready to paste":"Recap saved with your screenshots":copy?"Couldn't copy the recap":"Couldn't save the recap",done);
            });
        });
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        if (e.button()==0) for (Hit hit:hits) if (inside(e.x(),e.y(),hit.x,hit.y,hit.w,hit.h)) { hit.action.run(); return true; }
        return false;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        int by=(int)Math.round(dy*30);
        if (x<listRight) listScroll=Math.clamp(listScroll-by,0,listLimit);
        else scroll=Math.clamp(scroll-by,0,limit);
        return true;
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key()==256) { onClose(); return true; }
        if (sessions.size()>1 && (e.key()==262||e.key()==263)) { step(e.key()==262?1:-1); return true; }
        return super.keyPressed(e);
    }
}
