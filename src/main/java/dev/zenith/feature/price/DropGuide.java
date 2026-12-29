package dev.zenith.feature.price;

import dev.zenith.Zenith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static dev.zenith.feature.price.DropBook.Target;

/** Shipped base chances are independent of the last server roll (which may include bonuses). */
public final class DropGuide {
    public record Chance(String label, double percent, String note) {}
    public record Quote(String source, double each) {
        public String label() { return each > 0 ? source+" "+PriceMath.coins(each) : "No price"; }
    }
    private static volatile Map<Target,List<Chance>> rates = Map.of();

    static void load() {
        Map<Target,List<Chance>> parsed = new HashMap<>();
        try (var input = DropGuide.class.getResourceAsStream("/assets/zenith/drop_chances.tsv");
             var in = new BufferedReader(new InputStreamReader(Objects.requireNonNull(input), StandardCharsets.UTF_8))) {
            for (String row; (row=in.readLine())!=null; ) {
                if (row.startsWith("#")) continue;
                String[] f=row.split("\t");
                if (f.length!=4) continue;
                Target key=new Target(f[0],DropHistory.item(f[1]));
                double pct=percent(f[2]);
                parsed.computeIfAbsent(key,k->new ArrayList<>()).add(new Chance(
                    pct>0?f[2]:"Conditional",pct,f[3].equals("-")?"":f[3]));
            }
            parsed.replaceAll((key,list)->List.copyOf(list));
            rates=Map.copyOf(parsed);
        } catch (IOException | RuntimeException e) { Zenith.LOG.warn("Could not read bestiary rates",e); }
    }

    public static List<Chance> rates(Target t) { return rates.getOrDefault(t,List.of()); }
    public static boolean ready() { return !rates.isEmpty(); }
    public static double percent(String label) {
        if (label==null) return 0;
        try {
            String s=label.replace(",","");
            double n=s.startsWith("1/")?100/Double.parseDouble(s.substring(2))
                :s.endsWith("%")?Double.parseDouble(s.substring(0,s.length()-1)):0;
            return n>0 && n<=100?n:0;
        } catch (NumberFormatException ignored) { return 0; }
    }

    /** Use the snapshot first. Only visible items can schedule a sales lookup, with Market's concurrency cap. */
    public static Quote quote(String name, boolean visible) {
        if (IronmanPrices.on()) return new Quote("Ironman",Tracker.each(name));
        double own=DropPrices.of(name);
        if (own>=0) return new Quote("Custom",own);
        String id=ItemValue.id(name);
        if (id!=null) {
            var bz=Market.trade(id,false);
            if (bz!=null && bz.value()>0) return new Quote("BZ",bz.value());
            bz=Market.trade(id,true);
            if (bz!=null && bz.value()>0) return new Quote("BZ ask",bz.value());
            var ah=Market.auction(id);
            if (ah!=null && ah.value()>0) return new Quote("AH",ah.value());
            if (visible) {
                double recent=Market.soldFor(id);
                if (recent>0) return new Quote("Sales",recent);
            }
            Long any=Market.lowestBin(id);
            if (any!=null && any>0) return new Quote("Any BIN",any);
            double last=visible ? Market.last(id) : 0;
            if (last>0) return new Quote("Last sale",last);
        }
        return new Quote("NPC",ItemValue.npc(name));
    }
}
