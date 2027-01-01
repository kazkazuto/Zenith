package dev.zenith.feature.price;

import dev.zenith.Config;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.*;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ProfileItems;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.ui.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public final class SackPrices extends Feature {
    enum Shop { NPC, BZ, AH }
    private final ChoiceSetting<Shop> market = add(new ChoiceSetting<>("market","Sell to",
        "NPC shop, instant Bazaar sell, or lowest auction BIN with recent sales as fallback.",Shop.NPC));
    private static final int TEXT=0xFFF2F2FC, MUTED=0xFFB9BED3, GOLD=0xFFFFD176;
    private final SackRoute route = new SackRoute();
    private final Map<String,Integer> sacks = new TreeMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Set<String> indexed = new HashSet<>();
    private static SackPrices instance;
    private final List<String> tabs = new ArrayList<>();
    private record Hit(int x,int y,int w,int h,Runnable action) {}
    private int unpriced;
    private record Entry(String id,String name,String count,String coins,String each,String where) {}
    private final List<Entry> entries = new ArrayList<>();
    private String tab = "All", total = "—", subtotal = "—";
    private boolean told, settings, dragging, sizing, picking;
    private final Map<String,Double> worth = new HashMap<>();
    private float scale=1;
    private int x,y,w,h,mx,my,gx,gy,scroll,maxScroll,pickScroll;
    private long refresh;
    private Font font;
    private MenuTooltip tip;
    private AbstractContainerScreen<?> current;

    public SackPrices() {
        super("sackPrices","Sack Value","Browse sack values and click an item to find its slot.",Category.INVENTORY,true);
        instance=this;
    }

    @Override public void init() {
        ZenithChannel.listen("sacks", reply -> {
            var received = reply.counts("sacks");
            if (!told || !received.equals(sacks)) {
                sacks.clear();
                sacks.putAll(received);
                told=true;
                route.changed();
                refresh=0;
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> {
            sacks.clear(); indexed.clear(); told=false; route.reset(); current=null; tab="All"; refresh=0;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!enabled() || current == null && mc.screen == null) route.stop();
        });
        ScreenEvents.AFTER_INIT.register((mc,screen,sw,sh) -> {
            if (!(screen instanceof AbstractContainerScreen<?> menu)) { route.stop(); return; }
            String title = SackRoute.title(Text.plain(screen.getTitle()));
            if (title == null) { route.stop(); return; }
            current=menu;
            hits.clear();
            dragging=sizing=false;
            route.changed();
            if (route.target == null) {
                tab=title.equals(SackRoute.ROOT) ? "All" : title;
                scroll=0;
                settings=picking=false;
            }
            refresh=0;
            ScreenEvents.remove(screen).register(s -> {
                if (current == menu) { current=null; route.changed(); FriendsScreen.unfrost(); }
            });
            ScreenEvents.afterTick(screen).register(s -> {
                if (!enabled() || current != menu || !sackPage(menu)) return;
                ZenithChannel.request("sacks");
                if (route.tick(menu,title,sacks.keySet()) || System.currentTimeMillis() >= refresh) update();
                if (route.completed!=null) { indexed.add(route.completed); route.completed=null; }
            });
            ScreenEvents.afterExtract(screen).register((s,g,a,b,d) -> {
                if (enabled() && current == menu && sackPage(menu)) draw(g,menu,a,b,sw,sh);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s,e) -> {
                if (!enabled() || !sackPage(menu)) return true;
                if (!Draw.inside(e.x()/scale,e.y()/scale,x,y,w,h)) { route.stop(); return true; }
                if (e.button()==0) for (Hit hit : hits.reversed()) {
                    if (Draw.inside(e.x()/scale,e.y()/scale,hit.x,hit.y,hit.w,hit.h)) { hit.action.run(); break; }
                }
                return false;
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s,e) -> {
                if (!dragging && !sizing) return true;
                dragging=sizing=false;
                Config.save();
                return false;
            });
            ScreenMouseEvents.allowMouseScroll(screen).register((s,a,b,dx,dy) -> {
                if (!enabled() || !sackPage(menu) || !Draw.inside(a/scale,b/scale,x,y,w,h)) return true;
                if (picking) pickScroll=Math.max(0,pickScroll-(int)Math.signum(dy));
                else scroll=Math.clamp(scroll-(int)Math.signum(dy)*2,0,maxScroll);
                return false;
            });
        });
    }

    /**
     * A sack's recipe page is titled like the sack itself, so the title isn't enough: its buttons give it away. Nothing
     * counts as a sack until the server has sent something to look at.
     */
    private static boolean sackPage(AbstractContainerScreen<?> menu) {
        var player = Minecraft.getInstance().player;
        boolean any = false;
        for (var slot : menu.getMenu().slots) {
            if (player != null && slot.container == player.getInventory() || !slot.hasItem()) continue;
            if (recipeButton(dev.zenith.profile.ItemData.name(slot.getItem()))) return false;
            any = true;
        }
        return any;
    }

    static boolean recipeButton(String name) {
        String n = name.strip();
        return n.equals("Item Sources") || n.equals("Material Breakdown") || n.equals("Crafting Table");
    }

    /** What the sacks hold, by item name, as the server last told. */
    public static Map<String,Integer> counts() {
        var out=new HashMap<String,Integer>();
        if(instance!=null) instance.sacks.forEach((id,n) -> out.merge(name(id),n,Integer::sum));
        return out;
    }
    public static boolean countsKnown() { return instance!=null && instance.told; }

    private double price(String id) {
        return switch (market.get()) {
            case NPC -> Catalog.npcSell(id);
            case BZ -> { var p=Market.trade(id,false); yield p==null ? 0 : p.value(); }
            case AH -> { var p=Market.auction(id); yield p==null ? Market.soldFor(id) : p.value(); }
        };
    }
    static String name(String id) {
        var item=Catalog.item(id);
        if (item!=null && !item.name().isBlank()) return item.name();
        return dev.zenith.feature.recipe.Recipes.proper(Arrays.stream(id.split("_")).filter(s -> !s.isBlank()).map(s -> Character.toUpperCase(s.charAt(0))+s.substring(1))
            .collect(java.util.stream.Collectors.joining(" ")));
    }
    private void update() {
        var all=SackValue.of(sacks,this::price);
        tabs.clear();
        tabs.addAll(route.tabs);
        entries.clear();
        worth.clear();
        double sum=0;
        int missing=0;
        for (var line : all.lines()) {
            String where=route.location(line.id());
            if (where!=null && !tabs.contains(where)) tabs.add(where);
            if (where!=null) worth.merge(where,(double)line.total(),Double::sum);
            if (!tab.equals("All") && !tab.equals(where)) continue;
            sum+=line.total();
            if (line.each()<=0) missing++;
            entries.add(new Entry(line.id(),name(line.id()),Text.compact(line.count())+"×",
                line.each()>0 ? PriceMath.coins(line.total()) : "—",
                line.each()>0 ? PriceMath.coins(line.each())+" each" : "No price",where));
        }
        if (!tab.equals("All") && !tabs.contains(tab)) tabs.add(tab);
        unpriced=missing;
        total=told ? PriceMath.coins(all.total()) : "—";
        subtotal=told ? PriceMath.coins(sum) : "—";
        refresh=System.currentTimeMillis()+1500;
    }
    private void select(String name) {
        route.stop(); tab=name; scroll=0; settings=picking=false; update();
        if (!name.equals("All") && !indexed.contains(name)) route.browse(name);
    }

    private void button(GuiGraphicsExtractor g,int a,int b,int width,String label,boolean on,Runnable action) {
        boolean hover=Draw.inside(mx,my,a,b,width,16);
        int color=FriendsScreen.accent(a,b);
        hits.add(new Hit(a,b,width,16,action));
        Draw.round(g,a,b,width,16,5,on ? Anim.withAlpha(color,.38f) : hover ? 0x36FFFFFF : 0x54060C18);
        Draw.roundOutline(g,a,b,width,16,5,on ? color : 0x28FFFFFF);
        Draw.textCentered(g,font,Draw.fit(font,label,width-4),a+width/2,b+4,on||hover ? TEXT : MUTED);
        if (hover && font.width(label)>width-4) tip=MenuTooltip.plain(label);
    }

    private void draw(GuiGraphicsExtractor g,AbstractContainerScreen<?> menu,int a,int b,int sw,int sh) {
        font=Minecraft.getInstance().font;
        var c=Config.get();
        var place=(ContainerScreenAccess)menu;
        scale=Math.clamp((place.zenith$leftPos()-8)/194f,.55f,1f);
        mx=(int)(a/scale); my=(int)(b/scale); tip=null; hits.clear();
        sw=(int)(sw/scale); sh=(int)(sh/scale);
        int home=(int)(place.zenith$leftPos()/scale)-6;
        int top=(int)(place.zenith$topPos()/scale);
        int min=Math.min(194,sw-4);
        w=Math.clamp(c.sackWidth,min,sw-4);
        if (c.sackX==0 && !sizing) w=Math.min(w,Math.max(min,home-2));
        h=c.sackFolded ? 26 : Math.clamp(c.sackHeight,Math.min(178,sh-4),sh-4);
        if (sizing) {
            c.sackWidth=w=Math.clamp(mx-x+gx,min,Math.max(min,sw-x-2));
            c.sackHeight=h=Math.clamp(my-y+gy,178,Math.max(178,sh-y-2));
        }
        if (dragging) {
            c.sackX=mx-gx-home+w;
            c.sackY=my-gy-top;
        }
        if (!sizing) {
            x=Math.clamp(home-w+c.sackX,2,sw-w-2);
            y=Math.clamp(top+c.sackY,2,sh-h-2);
        } else c.sackX=x-home+w;
        g.nextStratum();
        FriendsScreen.sidePanel(g,Math.round(x*scale),Math.round(y*scale),Math.round(w*scale),Math.round(h*scale),c.sackGlass);
        g.pose().pushMatrix();
        g.pose().scale(scale,scale);
        hits.add(new Hit(x,y,w,25,() -> { dragging=true; gx=mx-x; gy=my-y; }));
        button(g,x+w-23,y+5,16,c.sackFolded ? "+" : "–",false,() -> { c.sackFolded=!c.sackFolded; Config.save(); });
        if (c.sackFolded) {
            Draw.text(g,font,"All sacks · "+market.get(),x+9,y+9,TEXT);
            Draw.textRight(g,font,total,x+w-30,y+9,GOLD);
        } else {
            Draw.text(g,font,settings ? "Sack settings" : "Sack value",x+9,y+9,TEXT);
            button(g,x+w-77,y+5,50,settings ? "Back" : "Settings",settings,() -> settings=!settings);
            Draw.rect(g,x+8,y+25,w-16,1,0x2BFFFFFF);
            if (settings) options(g); else list(g);
            for(int i=0;i<3;i++) for(int k=0;k<3-i;k++) Draw.rect(g,x+w-7-3*i,y+h-7-3*k,2,2,MUTED);
            hits.add(new Hit(x+w-16,y+h-16,16,16,() -> { sizing=true; gx=x+w-mx; gy=y+h-my; }));
        }
        if(tip!=null && !dragging && !sizing) tip.beside(g,font,mx,my,sw,sh,x+w,my,my+4);
        g.pose().popMatrix();
        var slot=route.glow();
        if (slot!=null) {
            int sx=place.zenith$leftPos()+slot.x, sy=place.zenith$topPos()+slot.y;
            int glow=Anim.withAlpha(GOLD,.35f+.18f*(float)Math.sin(System.currentTimeMillis()*.009));
            Draw.round(g,sx,sy,16,16,3,glow);
            Draw.roundOutline(g,sx-1,sy-1,18,18,3,GOLD);
        }
    }
    private void options(GuiGraphicsExtractor g) {
        var c=Config.get();
        int part=(w-24)/3;
        Draw.text(g,font,"Show items as",x+9,y+36,MUTED);
        String[] modes={"Name","Both","Icon"};
        for(int i=0;i<3;i++) {
            int view=i;
            button(g,x+8+i*(part+4),y+50,part,modes[i],c.sackView==i,() -> { c.sackView=view; scroll=0; Config.save(); });
        }
        button(g,x+8,y+74,w-16,"Frosted glass  "+(c.sackGlass?"On":"Off"),c.sackGlass,() -> { c.sackGlass=!c.sackGlass; Config.save(); });
        button(g,x+8,y+96,w-16,"Reset position and size",false,() -> {
            c.sackX=c.sackY=0; c.sackWidth=236; c.sackHeight=282; Config.save();
        });
        int at=y+122;
        for(String s:Draw.wrap(font,"Drag the header to move or the corner to resize. Hover an item for the full name.",w-20)) {
            Draw.text(g,font,s,x+9,at,MUTED); at+=11;
        }
    }
    /** Which sack is on show: its whole name, with arrows either side and a list of them all behind it. */
    private void picker(GuiGraphicsExtractor g,int top) {
        List<String> all=new ArrayList<>();
        all.add("All");
        all.addAll(tabs);
        int at=Math.max(0,all.indexOf(tab));
        button(g,x+8,top,16,"‹",false,() -> select(all.get(Math.floorMod(at-1,all.size()))));
        button(g,x+w-24,top,16,"›",false,() -> select(all.get((at+1)%all.size())));
        button(g,x+28,top,w-56,(tab.equals("All")?"All sacks":tab)+(picking?"  ▴":"  ▾"),picking,() -> { picking=!picking; pickScroll=0; });
    }

    /** Every sack on its own row, with what it holds is worth. */
    private void sackList(GuiGraphicsExtractor g,int top) {
        List<String> all=new ArrayList<>();
        all.add("All");
        all.addAll(tabs);
        int visible=Math.max(1,(y+h-28-top)/19);
        pickScroll=Math.clamp(pickScroll,0,Math.max(0,all.size()-visible));
        for(int i=0;i<visible && i+pickScroll<all.size();i++) {
            String name=all.get(i+pickScroll);
            int at=top+i*19;
            boolean on=name.equals(tab), hover=Draw.inside(mx,my,x+8,at,w-16,17);
            Draw.round(g,x+8,at,w-16,17,5,on ? Anim.withAlpha(FriendsScreen.accent(x,at),.38f) : hover ? 0x37FFFFFF : 0x54060B17);
            String value=name.equals("All") ? total : worth.containsKey(name) ? PriceMath.coins(worth.get(name)) : "open once";
            Draw.text(g,font,Draw.fit(font,name.equals("All")?"All sacks":name,w-36-font.width(value)),x+14,at+5,on||hover ? TEXT : MUTED);
            Draw.textRight(g,font,value,x+w-14,at+5,worth.containsKey(name)||name.equals("All") ? GOLD : MUTED);
            hits.add(new Hit(x+8,at,w-16,17,() -> select(name)));
        }
        if(tabs.isEmpty()) Draw.text(g,font,"Open a sack to list it here",x+10,top+24,MUTED);
        Draw.rect(g,x+8,y+h-23,w-16,1,0x2BFFFFFF);
        Draw.text(g,font,tabs.size()+(tabs.size()==1?" sack":" sacks"),x+9,y+h-15,MUTED);
    }

    private void list(GuiGraphicsExtractor g) {
        int top=y+31, part=(w-24)/3;
        picker(g,top);
        if(picking) {
            sackList(g,y+52);
            return;
        }
        for(Shop s:Shop.values()) button(g,x+8+s.ordinal()*(part+4),y+52,part,s.name(),market.get()==s,() -> {
            while(market.get()!=s) market.cycle(1);
            Features.save(); scroll=0; update();
        });
        Draw.text(g,font,Draw.fit(font,tab.equals("All")?"All sacks":tab,w-75),x+10,y+76,MUTED);
        Draw.textRight(g,font,subtotal,x+w-10,y+76,GOLD);
        int mode=Config.get().sackView, cols=mode==2 ? Math.max(1,(w-16)/32) : 1;
        int row=mode==0 ? 21 : 29, cell=(w-16)/cols;
        int visible=Math.max(1,(h-116)/row);
        int rows=(entries.size()+cols-1)/cols;
        maxScroll=Math.max(0,rows-visible);
        scroll=Math.clamp(scroll,0,maxScroll);
        if(entries.isEmpty()) {
            String hint=!told ? (ZenithChannel.on() ? "Reading sacks…" : "Needs /zenith on") :
                tab.equals("All") ? "No items stored" : "Open this sack to learn its items";
            int at=y+96;
            for(String s:Draw.wrap(font,hint,w-22)) { Draw.text(g,font,s,x+10,at,MUTED); at+=11; }
        }
        for(int i=0;i<visible*cols && scroll*cols+i<entries.size();i++) {
            var e=entries.get(scroll*cols+i);
            int left=x+8+(i%cols)*cell, at=y+91+i/cols*row;
            boolean hover=Draw.inside(mx,my,left,at,cell-2,row-2);
            Draw.round(g,left,at,cell-2,row-2,5,hover?0x37FFFFFF:0x54060B17);
            if(mode!=0) {
                var icon=ProfileItems.icon(e.name);
                int px=left+(mode==2?(cell-18)/2:5);
                if(icon!=null && !icon.isEmpty()) g.item(icon,px,at+5);
                else Draw.textCentered(g,font,e.name.isEmpty()?"?":e.name.substring(0,1),px+8,at+9,TEXT);
            }
            if(mode!=2) {
                int tx=left+(mode==0?5:26),right=left+cell-8, ty=at+(mode==0?6:4);
                int space=right-tx-(mode==0?font.width(e.coins)+7:0);
                int overflow=font.width(e.name)-space;
                if(overflow>0 && hover) {
                    g.enableScissor(tx,ty,right-(mode==0?font.width(e.coins)+7:0),ty+11);
                    Draw.text(g,font,e.name,tx-(int)(overflow*(1-Math.cos(System.currentTimeMillis()*.002))/2),ty,TEXT);
                    g.disableScissor();
                } else Draw.text(g,font,Draw.fit(font,e.name,space),tx,ty,TEXT);
                if(mode==1) Draw.text(g,font,Draw.fit(font,e.count+"  "+e.each,right-tx-font.width(e.coins)-5),tx,at+15,MUTED);
                Draw.textRight(g,font,e.coins,right,mode==1?at+15:ty,GOLD);
            }
            if(hover) tip=new MenuTooltip(e.name,e.count+"  ·  "+e.each+"  ·  "+e.coins+" total",
                e.where==null?"Click to locate in your sacks":"Click to find in "+e.where);
            hits.add(new Hit(left,at,cell-2,row-2,() -> route.find(e.id)));
        }
        if(maxScroll>0) dev.zenith.ui.Scrollbar.draw(g, x+w-5,y+91,row*visible,row*rows,scroll*row, v -> scroll=Math.round(v/(float)row));
        Draw.rect(g,x+8,y+h-23,w-16,1,0x2BFFFFFF);
        String note=route.target!=null?route.message:entries.size()+" items  ·  "+unpriced+" unpriced";
        Draw.text(g,font,Draw.fit(font,note,w-30),x+9,y+h-15,MUTED);
    }
}
