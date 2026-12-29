package dev.zenith.feature.price;

import dev.zenith.core.*;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.setting.*;
import dev.zenith.ui.*;
import dev.zenith.testmode.TestMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import java.util.*;
import static dev.zenith.feature.price.DropBook.*;

public final class DryStreaks extends Feature implements Hud.Element {
    private static DryStreaks hud;
    private final BoolSetting message = add(new BoolSetting("message","Drought ended","Tell me how many kills it took for a tracked drop.",true));
    private final BoolSetting rates = add(new BoolSetting("rates","Server odds","Show the last odds reported for this item and boss.",true));
    private String enemy = "";
    private long until, update;
    private boolean demo;
    private List<Target> automatic = List.of();
    private List<String> lines = List.of();
    private int[] size;
    private static final List<String> SAMPLE = List.of("Riftborn Seraph", "412 kills since Judgement Core","Avg 296   Longest 531   1/1,200");

    public DryStreaks() {
        super("dryStreaks","Dry Streaks","Follow your current fight or pin up to four items in the Collection Log.", Category.TRACKERS,false);
        hud = this;
        add(new ActionSetting("follow","Follow drops","Open an item and choose its source. Unpin all for automatic tracking.","Choose",CollectionScreen::open));
    }
    @Override public void init() { Hud.register(this); }
    static boolean on() { return hud != null && hud.enabled(); }
    public static void preview() {
        if (!TestMode.running()) return;
        hud.demo = true;
        Toasts.show("New!  Judgement Core",true);
        DropHistory.chime();
    }
    static void clear() {
        hud.enemy = "";
        hud.until = hud.update = 0;
        hud.automatic = List.of();
        hud.lines = List.of();
        hud.demo = false;
    }
    static void fighting(String from,long now) {
        if (!on()) return;
        if (!hud.enemy.equals(from)) {
            hud.enemy = from;
            List<String> pool = DropHistory.POOLS.getOrDefault(from,List.of());
            Map<String,Double> values = new HashMap<>();
            hud.automatic = pool.stream().distinct()
                .sorted(Comparator.<String>comparingDouble(k -> values.computeIfAbsent(k,Tracker::each)).reversed())
                .limit(3).map(item -> new Target(from,item)).toList();
        }
        hud.until = now + 180000;
    }
    private List<Target> targets(DropBook data) {
        return data.pins.isEmpty() ? automatic : List.copyOf(data.pins);
    }
    static void landed(Find f, long previous) {
        if (!on() || !hud.message.on() || f.gap() <= 0 || TestMode.running()) return;
        if (!hud.targets(DropHistory.current()).contains(new Target(f.source(),f.item()))) return;
        Chat.show(Component.literal("§b[Zenith] §f"+f.item()+" §7after §b"+f.gap()+" §7"+(f.gap()==1?"kill":"kills")
            +(f.gap()>previous && previous>0 ? " §6· Your longest yet!" : ".")));
    }
    public String id() { return id; }
    public String name() { return name; }
    public float defaultX() { return .02f; }
    public float defaultY() { return .38f; }
    private void refresh(boolean sample) {
        long now = System.currentTimeMillis();
        if (!TestMode.running()) demo = false;
        if (sample || demo) lines = SAMPLE;
        else if (!enabled() || Gamble.hidesHistory() || DropHistory.current()==null) { lines = List.of(); update=0; }
        else if (now < update && lines != SAMPLE) return;
        else {
            update = now+250;
            DropBook data = DropHistory.current();
            List<String> next = new ArrayList<>();
            String last = "";
            if (!data.pins.isEmpty() || now < until) for (Target t : targets(data)) {
                if (!last.equals(t.source())) next.add(last=t.source());
                long dry = data.dry(t);
                Run r = data.runs.get(t);
                next.add(dry + (dry==1?" kill":" kills") + (r==null || r.last<0 ? " tracked · " : " since ") + t.item());
                String stats = r == null || r.ended==0 ? "No completed streaks" : "Avg "+r.average()+"   Longest "+r.longest;
                next.add(stats+(rates.on() && r!=null && r.odds!=null ? "   "+r.odds : ""));
            }
            lines = next;
        }
        size = lines.isEmpty()? null : new int[]{lines.stream().mapToInt(Minecraft.getInstance().font::width).max().orElse(0)+14,lines.size()*11+9};
    }
    public int[] size(boolean sample) { refresh(sample); return size; }
    public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
        if (size == null) return;
        HudStyle.panel(g,x,y,size[0],size[1]);
        int row=y+5;
        for (String line : lines) {
            int color = Character.isDigit(line.charAt(0)) ? HudStyle.text()
                : line.startsWith("Avg ") || line.startsWith("No completed") ? 0xFFB7BDCF : HudStyle.accent(x,row);
            Draw.text(g,Minecraft.getInstance().font,line,x+7,row,color);
            row+=11;
        }
    }
}
