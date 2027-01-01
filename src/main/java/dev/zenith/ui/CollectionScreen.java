package dev.zenith.ui;

import dev.zenith.feature.price.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static dev.zenith.ui.Draw.*;
import static dev.zenith.feature.price.DropBook.*;

/** The overview counts unique items. Shared drops can be browsed from every relevant source. */
public final class CollectionScreen extends Screen {
    private static final String[] PAGES = {"All","Slayers","Dragons","Zealots & End","Rift","Mining","Dungeons","Seasonal","Other"};
    private static final String[] FILTERS = {"All","Found","Missing","Most valuable","Newest"};
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.US).withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MMM d, yyyy  HH:mm",Locale.US).withZone(ZoneId.systemDefault());
    private final Screen parent;
    private final DropBook preview;
    private final TextField search = new TextField(64);
    private final Map<String,DropGuide.Quote> prices = new HashMap<>();
    private final Map<String,DropGuide.Chance> chances = new HashMap<>();
    private long refreshAt;
    private boolean guideReady;
    private final Map<String,ItemStack> icons = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String,Set<String>> sources = new LinkedHashMap<>();
    private final List<Set<String>> pages = new ArrayList<>();
    private final List<String> shown = new ArrayList<>();
    private final int[] done = new int[PAGES.length];
    private DropBook book;
    private boolean focus, showNames;
    private String selected, tip;
    private int mx,my,tab,filter,scroll,previous,limit,revision=-1,searchX,searchW;
    private record Hit(int x,int y,int w,int h,Runnable action) {}

    private CollectionScreen(Screen parent, DropBook preview) {
        super(Component.literal("Collection Log"));
        this.parent=parent;
        this.preview=preview;
    }
    public static void open() {
        var mc=Minecraft.getInstance();
        mc.setScreen(new CollectionScreen(mc.screen,null));
    }
    public static CollectionScreen preview() { return new CollectionScreen(null,DropHistory.sample()); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float tick) {}
    @Override public void removed() { FriendsScreen.unfrost(); super.removed(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    private void back() {
        if (selected==null) onClose();
        else { selected=null; scroll=previous; }
    }
    private int page(String source) {
        if (DropTable.all().containsKey("Slayers|"+source) || DropTable.all().containsKey("The Ruins|"+source)) return 1;
        if (source.endsWith(" Dragon")) return 2;
        if (DropTable.all().containsKey("The End|"+source) || DropTable.all().containsKey("Bosses|"+source)) return 3;
        if (DropTable.all().containsKey("Rift|"+source) || DropTable.all().containsKey("VoidBound|"+source)) return 4;
        return switch (source) {
            case "Wormhole Core","Orion" -> 5;
            case "Dungeon Chest" -> 6;
            case "Halloween","Advent Calendar" -> 7;
            default -> 8;
        };
    }
    private void add(String item,String source) {
        pages.get(0).add(item);
        pages.get(page(source)).add(item);
        sources.computeIfAbsent(item,k -> new LinkedHashSet<>()).add(source);
    }
    private void rebuild() {
        sources.clear(); pages.clear();
        for (int i=0;i<PAGES.length;i++) pages.add(new TreeSet<>(String.CASE_INSENSITIVE_ORDER));
        book.catalog.forEach((s,list) -> list.forEach(item -> add(item,s)));
        book.items.forEach((name,state) -> {
            if (!sources.containsKey(name)) add(name,state.finds.isEmpty()?"Other":state.finds.getLast().source());
            for (String source : state.sources) if (!source.equals("Other")) add(name,source);
        });
        for (int i=0;i<PAGES.length;i++) done[i]=(int)pages.get(i).stream().filter(book.items::containsKey).count();
        revision=book.revision;
        refresh();
    }
    // Rank shared items by their best documented chance within the selected category.
    private DropGuide.Chance best(String name) {
        DropGuide.Chance best=null;
        for (String source : sources.get(name)) {
            if (tab!=0 && page(source)!=tab) continue;
            Target t=new Target(source,name);
            for (var rate:DropGuide.rates(t)) {
                if (rate.percent()>0 && (best==null || rate.percent()>best.percent())) best=rate;
            }
        }
        return best;
    }
    private DropGuide.Quote quote(String name) {
        return prices.computeIfAbsent(name,k->DropGuide.quote(k,true));
    }
    private void refresh() {
        shown.clear();
        chances.clear();
        guideReady=DropGuide.ready();
        String q=search.text().strip().toLowerCase(Locale.ROOT);
        for (String name : pages.get(tab)) {
            boolean found=book.items.containsKey(name);
            if (filter==2 && found || filter!=0 && filter!=2 && !found) continue;
            if (!q.isEmpty() && (!(showNames||found) || !name.toLowerCase(Locale.ROOT).contains(q)
                && sources.get(name).stream().noneMatch(s->s.toLowerCase(Locale.ROOT).contains(q)))) continue;
            shown.add(name);
            var rate=best(name);
            if (rate!=null) chances.put(name,rate);
        }
        if (filter==3) {
            Map<String,Double> values=new HashMap<>();
            for (String n:shown) {
                var price=prices.get(n);
                if (price==null) price=DropGuide.quote(n,false);
                values.put(n, price.each());
            }
            shown.sort(Comparator.<String>comparingDouble(values::get).reversed());
        } else if (tab!=0 && filter!=4) {
            shown.sort(Comparator.comparingDouble(n->chances.containsKey(n)?chances.get(n).percent():Double.POSITIVE_INFINITY));
        }
        if (filter==4) shown.sort(Comparator.<String>comparingLong(n->book.items.get(n).latest()).reversed());
    }
    private boolean over(int x,int y,int w,int h) { return inside(mx,my,x,y,w,h); }
    private void button(GuiGraphicsExtractor g,int x,int y,int w,String label,boolean active,Runnable action) {
        int c=FriendsScreen.accent(x,y);
        boolean hover=over(x,y,w,16);
        round(g,x,y,w,16,5,active?c:hover?0x45FFFFFF:0x6607101E);
        textCentered(g,font,fit(font,label,w-4),x+w/2,y+4,active?0xFF101424:Theme.TEXT);
        hits.add(new Hit(x,y,w,16,action));
    }
    private void bar(GuiGraphicsExtractor g,int i,int x,int y,int w) {
        round(g,x,y,w,3,1,0x7006101B);
        if (done[i]>0) round(g,x,y,Math.max(2,w*done[i]/pages.get(i).size()),3,1,FriendsScreen.accent(x,y));
    }
    private String fraction(int i) { return done[i]+"/"+pages.get(i).size(); }
    private void icon(GuiGraphicsExtractor g,String name,int x,int y,boolean found) {
        if (minecraft.level==null) {
            textCentered(g,font,found?"*":"?",x+8,y+4,Theme.MUTED);
            return;
        }
        ItemStack stack=icons.computeIfAbsent(name,k->{
            var item=Tracker.itemFor(k);
            return item==null || item.isEmpty()?new ItemStack(Items.NETHER_STAR):item;
        });
        round(g,x-2,y-2,20,20,4,found?0x24FFFFFF:0x9007111E);
        g.item(stack,x,y);
        if (!found) round(g,x-2,y-2,20,20,4,0xD9090C1A);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float tick) {
        Theme.refresh();
        mx=mouseX; my=mouseY; hits.clear(); tip=null;
        int w=Math.min(width-12,558),h=Math.min(height-12,366),x=(width-w)/2,y=(height-h)/2;
        rect(g,0,0,width,height,0x69030813);
        FriendsScreen.panel(g,x,y,w,h);
        x+=9; w-=18;
        button(g,x,y+7,34,selected==null?"Done":"Back",false,this::back);
        text(g,font,preview==null?"Collection Log":"Preview · Sample data",x+41,y+11,Theme.TEXT);
        DropBook next=preview==null?DropHistory.current():preview;
        if (next==null) { textCentered(g,font,DropHistory.active()?"Loading drop history…":"Enable tracking on DragSim to open your log.",width/2,height/2,Theme.MUTED); return; }
        if (book!=next || revision!=next.revision || showNames!=DropHistory.showNames()) {
            if (book!=next) { selected=null; scroll=0; }
            book=next; showNames=DropHistory.showNames(); rebuild();
        }
        long now=System.currentTimeMillis();
        if (now>=refreshAt) {
            refreshAt=now+2500;
            if (filter==3) refresh();
            prices.clear();
        }
        if (guideReady!=DropGuide.ready()) refresh();
        textRight(g,font,fraction(0),x+w,y+11,Theme.GOOD);
        bar(g,0,x+w-116,y+23,116);
        int top=y+36,bottom=y+h-8;
        if (selected==null) overview(g,x,top,w,bottom);
        else detail(g,x,top,w,bottom);
        if (tip!=null) tooltip(g,font,tip,mx,my,width,height);
    }
    private void overview(GuiGraphicsExtractor g,int x,int y,int w,int bottom) {
        int side=w>=395 && bottom-y>=180?110:0;
        if (side>0) {
            int step=Math.min(29,(bottom-y)/PAGES.length);
            for (int i=0;i<PAGES.length;i++) {
                int k=i,ty=y+i*step;
                button(g,x,ty,side-8,PAGES[i],tab==i,()->choose(k));
                bar(g,i,x+4,ty+16,side-16);
                if (over(x,ty,side-8,step)) tip=PAGES[i]+"  "+fraction(i);
            }
            x+=side; w-=side;
        } else {
            button(g,x,y,18,"<",false,()->choose((tab+8)%9));
            textCentered(g,font,PAGES[tab]+"  "+fraction(tab),x+w/2,y+3,Theme.TEXT);
            button(g,x+w-18,y,18,">",false,()->choose((tab+1)%9));
            bar(g,tab,x+25,y+14,w-50);
            y+=20;
        }
        int input=w/2;
        searchX=x+6; searchW=input-12;
        round(g,x,y,input,16,5,0x7607111E);
        if (focus) roundOutline(g,x,y,input,16,5,FriendsScreen.accent(x,y));
        if (search.isEmpty() && !focus) text(g,font,"Item or boss",x+6,y+4,Theme.MUTED);
        else search.draw(g,font,searchX,y+4,searchW,Theme.TEXT,focus);
        hits.add(new Hit(x,y,input,16,()->{focus=true;search.click(font,searchX,searchW,mx,false);}));
        String order=tab!=0 && filter<3?"Rarest first":PAGES[tab];
        textRight(g,font,fit(font,order+"   "+fraction(tab),w-input-5),x+w,y+4,Theme.TEXT);
        if (tab!=0 && filter<3 && over(x+input,y,w-input,16))
            tip="Best base chance in this section · Unknown odds last";
        int[] weights={12,17,20,31,20};
        int at=0;
        for (int i=0;i<FILTERS.length;i++) {
            int k=i,left=x+at*w/100;
            at+=weights[i];
            button(g,left,y+20,x+at*w/100-left-2,FILTERS[i],i==filter,()->{filter=k;scroll=0;refresh();});
        }
        y+=41;
        int cols=w>=376?2:1, cell=w/cols;
        clip(g,x,y,w,bottom,((shown.size()+cols-1)/cols)*32);
        if (shown.isEmpty()) textCentered(g,font,"No matching drops",x+w/2,y+9,Theme.MUTED);
        for (int i=scroll/32*cols;i<shown.size();i++) {
            int xx=x+i%cols*cell,yy=y+i/cols*32-scroll;
            if (yy>=bottom) break;
            String name=shown.get(i);
            var state=book.items.get(name);
            boolean found=state!=null,hover=my>=y && my<bottom && over(xx,yy,cell-4,29);
            round(g,xx,yy,cell-4,29,5,hover?0x38FFFFFF:found?0x23040E1A:0x58050C18);
            icon(g,name,xx+6,yy+6,found);
            String label=found||showNames?name:"???";
            boolean reveal=found||showNames;
            var rate=chances.get(name);
            var price=reveal?quote(name):null;
            String cost=reveal?price.label():"";
            String odds=reveal && rate!=null?rate.label():"";
            int space=cell-42;
            text(g,font,fit(font,label,space-font.width(odds)),xx+30,yy+4,found?Theme.TEXT:Theme.MUTED);
            textRight(g,font,odds,xx+cell-10,yy+4,FriendsScreen.accent(xx,yy));
            String note=!found?"Undiscovered":"×"+state.count+"   "+(state.latest()==0?"Before log":DATE.format(Instant.ofEpochMilli(state.latest())));
            int room=space-font.width(cost);
            if (found && font.width(note)>room) note="×"+state.count;
            text(g,font,fit(font,note,room),xx+30,yy+16,found?Theme.GOOD:Theme.FAINT);
            textRight(g,font,cost,xx+cell-10,yy+16,price!=null && price.each()>0?0xFFFFD385:Theme.FAINT);
            if (hover) tip=label+" · "+(reveal?(found && state.prior>0?state.prior+" counted before the log · ":"")+"Click for details":"Hidden in settings");
            if (found||showNames) hits.add(new Hit(xx,Math.max(y,yy),cell-4,Math.min(bottom,yy+29)-Math.max(y,yy),()->{
                previous=scroll;scroll=0;selected=name;
            }));
        }
        g.disableScissor();
    }
    private void choose(int i) { tab=i;scroll=0;refresh(); }
    private static String coins(double value) { return value>0?PriceMath.coins(value)+" coins":"No price"; }
    private void clip(GuiGraphicsExtractor g,int x,int y,int w,int bottom,int total) {
        int height=bottom-y;
        limit=Math.max(0,total-height);
        scroll=Math.clamp(scroll,0,limit);
        Scrollbar.draw(g,x+w-2,y,height,total,scroll,v -> scroll=v);
        g.enableScissor(x,y,x+w,bottom);
    }
    private void section(GuiGraphicsExtractor g,String title,String hint,int x,int y,int w) {
        text(g,font,title,x,y+4,FriendsScreen.accent(x,y));
        textRight(g,font,hint,x+w,y+4,Theme.MUTED);
        rect(g,x+font.width(title)+6,y+8,w-font.width(title)-font.width(hint)-12,1,0x38FFFFFF);
    }
    private void stat(GuiGraphicsExtractor g,String name,String value,int x,int y,int w) {
        round(g,x,y,w-3,28,5,0x55081120);
        text(g,font,name,x+6,y+4,Theme.MUTED);
        text(g,font,fit(font,value,w-13),x+6,y+16,Theme.TEXT);
    }
    private void detail(GuiGraphicsExtractor g,int x,int top,int w,int bottom) {
        var state=book.items.get(selected);
        if (state==null) state=new DropBook.Item();
        var list=sources.get(selected);
        int header=84+(state.prior>0?13:0);
        int sourceHeight=0;
        for (String source:list) sourceHeight+=31+11*Math.max(0,DropGuide.rates(new Target(source,selected)).size()-1);
        clip(g,x,top,w,bottom,header+sourceHeight+21+Math.max(17,state.finds.size()*39));
        int y=top-scroll;
        w-=6;
        var price=quote(selected);
        icon(g,selected,x+5,y+5,state.count>0);
        String cost=price.each()>0?price.label()+" each":"No current price";
        text(g,font,fit(font,selected,w-font.width(cost)-42),x+30,y+3,Theme.TEXT);
        textRight(g,font,cost,x+w,y+3,price.each()>0?0xFFFFD385:Theme.MUTED);
        String count=state.count==0?"Undiscovered":state.count+" collected";
        text(g,font,count,x+30,y+16,state.count>0?Theme.GOOD:Theme.MUTED);
        if (price.each()>0 && state.count>1)
            textRight(g,font,"Now worth "+coins(price.each()*state.count),x+w,y+16,Theme.MUTED);
        y+=30;
        int col=w/4;
        stat(g,"First",state.finds.isEmpty()?"—":DATE.format(Instant.ofEpochMilli(state.finds.getFirst().time())),x,y,col);
        stat(g,"Latest",state.finds.isEmpty()?"—":DATE.format(Instant.ofEpochMilli(state.latest())),x+col,y,col);
        stat(g,"Best streak",state.best<0?"—":state.best+" kills",x+col*2,y,col);
        stat(g,"Longest",state.worst<0?"—":state.worst+" kills",x+col*3,y,w-col*3+3);
        y+=32;
        if (state.prior>0) { text(g,font,state.prior+" counted before the log",x+3,y,Theme.MUTED); y+=13; }
        section(g,"Sources & odds",book.pins.size()+"/4 pinned",x,y,w); y+=22;
        for (String source : list) {
            Target t=new Target(source,selected);
            var run=book.runs.get(t);
            boolean pinned=book.pins.contains(t);
            boolean canPin=book.kills.containsKey(source) || !Set.of("Other","Crypt Cache","Wormhole Core","Dungeon Chest","Halloween","Advent Calendar").contains(source);
            var rates=DropGuide.rates(t);
            int height=31+11*Math.max(0,rates.size()-1);
            int right=x+w-(canPin?65:6);
            if (y+height>=top && y<bottom) {
                round(g,x,y,w,height-3,5,pinned?0x35A486F0:0x4907101C);
                String kills=book.kills.containsKey(source)?book.dry(t)+" kills":"";
                String last=run!=null && run.odds!=null?"Last roll "+run.odds:"";
                String stats=kills+(kills.isEmpty()||last.isEmpty()?"":" · ")+last;
                if (font.width(stats)>w/2) stats=last;
                text(g,font,fit(font,source,right-x-font.width(stats)-12),x+6,y+4,Theme.TEXT);
                textRight(g,font,stats,right,y+4,Theme.MUTED);
                if (rates.isEmpty()) text(g,font,"Base chance unknown",x+6,y+16,Theme.FAINT);
                for (int i=0;i<rates.size();i++) {
                    var rate=rates.get(i);
                    String line=(rate.percent()>0?"Base "+rate.label():rate.label())+(rate.note().isEmpty()?"":"   ·   "+rate.note());
                    text(g,font,fit(font,line,right-x-6),x+6,y+16+i*11,rate.percent()>0?Theme.GOOD:Theme.MUTED);
                    if (my>=top && my<bottom && over(x,y+14+i*11,right-x,12)) tip=source+" · "+line;
                }
                int by=y+(height-19)/2;
                if (canPin && by>=top && by+16<=bottom) {
                    button(g,x+w-59,by,54,pinned?"Unpin":"Pin",pinned,()->book.pin(t));
                    if (over(x+w-59,by,54,16)) tip=!pinned && book.pins.size()>=4?"Unpin another drop first":"Show in Dry Streaks";
                }
            }
            y+=height;
        }
        section(g,"History",state.finds.size()+" recorded · Value at drop",x,y,w); y+=21;
        if (state.finds.isEmpty()) text(g,font,state.prior>0?"Older totals have no dated records.":"No recorded drops yet.",x+4,y+3,Theme.MUTED);
        for (int i=Math.max(0,(top-y)/39);i<state.finds.size() && y+i*39<bottom;i++) {
            Find f=state.finds.get(state.finds.size()-1-i);
            int yy=y+i*39;
            round(g,x,yy,w,36,5,0x6207101C);
            rect(g,x+3,yy+6,2,24,FriendsScreen.accent(x,yy));
            text(g,font,TIME.format(Instant.ofEpochMilli(f.time()))+"   ×"+f.count(),x+10,yy+3,Theme.TEXT);
            textRight(g,font,coins(f.value()),x+w-7,yy+3,Theme.GOOD);
            text(g,font,fit(font,f.source()+(f.tier().isBlank()||f.tier().equals("NONE")?"":"  ·  "+f.tier()),w-19),x+10,yy+14,Theme.TEXT);
            String info=(f.gap()>0?f.gap()+" kills   ":"")+(f.magic()!=null?"MF "+f.magic()+"   ":"")+(f.roll()!=null?"Roll "+f.roll():"");
            text(g,font,fit(font,info.isBlank()?"No roll details":info,w-19),x+10,yy+25,Theme.MUTED);
        }
        g.disableScissor();
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        focus=false;
        if (e.button()==0) for (Hit hit:hits) if (inside(e.x(),e.y(),hit.x,hit.y,hit.w,hit.h)) {hit.action.run();return true;}
        return false;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        scroll=Math.clamp(scroll-(int)Math.round(dy*30),0,limit);return true;
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key()==256) { if (focus) focus=false; else back();return true; }
        if (focus) { if (search.key(e)) {scroll=0;refresh();} return true; }
        if (selected==null && (e.key()==262||e.key()==263)) { choose((tab+(e.key()==262?1:8))%9);return true; }
        return super.keyPressed(e);
    }
    @Override public boolean charTyped(CharacterEvent e) {
        if (!focus) return false;
        search.type(e.codepointAsString());scroll=0;refresh();return true;
    }
}
