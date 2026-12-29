package dev.zenith.feature.price;

import java.util.*;

/** Stable metric IDs are also used for the saved progress. Only a proven maximum is retained. */
public final class Medals {
    public enum Tier {
        BRONZE(5,0xFFE7AA79), SILVER(10,0xFFCCDBF2), GOLD(20,0xFFFFD170), MYTHIC(40,0xFFF8A1EA);
        public final int points,color;
        Tier(int points,int color) { this.points=points; this.color=color; }
    }
    public record Goal(String metric,long need,String name,String text,String group,Tier tier) {
        public String id() { return metric+"_"+need; }
        public String hint() {
            return switch(metric) {
                case "near" -> "Sometimes the best stories start with bad luck.";
                case "egg" -> "Keep an eye out for a shiny surprise.";
                case "back" -> "Feeling a little déjà vu?";
                case "fast" -> "Some battles end before you can blink.";
                case "pin" -> "Make room for a few more wishes.";
                default -> "";
            };
        }
        public String amount(long n) {
            if(metric.equals("worth")) return n>=1000 ? java.math.BigDecimal.valueOf(n,3).stripTrailingZeros().toPlainString()+"B" : n+"M";
            return String.format(Locale.US,"%,d",n);
        }
        public boolean secret() { return group.equals("Secret"); }
    }
    public static final List<String> GROUPS=List.of("All","Drops","Slayers","Dragons","Mining","Social","Silly","Secret");
    public static final List<Goal> ALL=goals();
    private static List<Goal> goals() {
        List<Goal> out=new ArrayList<>();
        series(out,"Drops","unique","Collect %d different drops",new int[]{1,10,50,100},"First find","Pocket museum","Curator","Century club");
        series(out,"Drops","dry","Go %d kills without a drop in its pool",new int[]{100,500,1000,5000},"Dry spell","Desert walk","One thousand dry","Rainmaker");
        series(out,"Drops","eye","Collect %d Summoning Eyes",new int[]{1,25,250,1000},"Eye spy","Wide awake","Always watching","All-seeing");
        series(out,"Drops","worth","Find a drop worth at least %dM coins",new int[]{1,100,1000,10000},"Payday","Windfall","Billionaire","Vault breaker");
        series(out,"Slayers","slayer","Defeat %d slayer bosses",new int[]{1,100,1000,10000},"First bounty","On contract","Slayer veteran","Final notice");
        series(out,"Slayers","shard","Collect %d Shards of the Shredded",new int[]{1,5,20},"Splinter","Sharp edges","Shredded");
        series(out,"Slayers","core","Collect %d Judgement Cores",new int[]{1,3,10},"Judgement day","Triple verdict","Jury duty");
        series(out,"Slayers","nihil","Defeat Nihil %d times",new int[]{1,25,250},"Eclipse","Dusk hunter","Midnight sun");
        series(out,"Dragons","dragon","Record %d dragon kills",new int[]{1,25,250,1000},"First flight","Dragon hunter","Sky guard","Sky sovereign");
        series(out,"Dragons","kinds","Defeat %d different dragon types",new int[]{3,6,10},"Field guide","Dragon census","Know your wings");
        series(out,"Dragons","gold","Defeat %d Golden Dragons",new int[]{1,10,100},"Golden hour","Gilded","Gold rush");
        series(out,"Mining","orion","Defeat %d Orion monsters",new int[]{1,10,100},"Starstruck","Deep space","Star miner");
        series(out,"Mining","worm","Log %d different Wormhole Core rewards",new int[]{1,3,6},"Through the portal","Cave explorer","Prospector");
        series(out,"Mining","ore","Gain %d Mining XP in one tracked session",new int[]{1000,100000,1000000},"Dusty boots","Rock solid","Bedrock");
        series(out,"Social","friends","Have %d Zenith friends",new int[]{1,5,15},"Hello there","My crew","Social butterfly");
        out.add(new Goal("dancers",5,"In sync","Dance in sync with five other Zenith players","Social",Tier.GOLD));
        series(out,"Social","online","Have %d Zenith friends online at once",new int[]{2,5,10},"Company","Full house","Reunion");
        series(out,"Silly","goop","Collect %d Goop",new int[]{1,69,420},"Sticky fingers","Nice","Slime time");
        series(out,"Silly","time","Play %d active minutes in one recap",new int[]{15,60,180},"Just five more","Time flies","Marathon");
        out.add(new Goal("near",1,"Photo finish","Miss a roll by less than 0.1 percentage points","Secret",Tier.GOLD));
        out.add(new Goal("egg",1,"Breakfast","Find a Golden Egg","Secret",Tier.MYTHIC));
        out.add(new Goal("back",1,"Again?!","Find the same drop on consecutive kills","Secret",Tier.MYTHIC));
        out.add(new Goal("fast",1,"Blink","Beat a timed boss in under 10 seconds","Secret",Tier.GOLD));
        out.add(new Goal("pin",4,"Wish list","Pin four dry streaks at once","Secret",Tier.SILVER));
        return List.copyOf(out);
    }
    private static void series(List<Goal> out,String group,String metric,String text,int[] targets,String... names) {
        for(int i=0;i<targets.length;i++) out.add(new Goal(metric,targets[i],names[i],
            wording(text,targets[i]),group,Tier.values()[i]));
    }
    private static String wording(String format,int target) {
        if(format.contains("%dM") && target>=1000) return format.replace("%dM",target/1000+"B");
        String line=String.format(Locale.US,format.replace("%d","%,d"),target);
        if(target!=1) return line;
        return line.replace("1 different drops","your first drop").replace("1 different Wormhole Core rewards","one Wormhole Core reward")
            .replace("1 slayer bosses","one slayer boss")
            .replace("1 Shards","one Shard").replace("1 Judgement Cores","one Judgement Core").replace("1 times","once")
            .replace("1 dragon kills","one dragon kill").replace("1 Golden Dragons","one Golden Dragon")
            .replace("1 Orion monsters","one Orion monster").replace("1 Zenith friends","one Zenith friend")
            .replace("1 Summoning Eyes","one Summoning Eye");
    }

    public final Map<String,Long> progress=new HashMap<>(), dates=new LinkedHashMap<>();
    public final Set<String> worn=new HashSet<>(), owned=new HashSet<>();
    // Legacy equipped items were free. The ledger records only actual purchases.
    final Set<String> purchases=new HashSet<>();
    public int balance() {
        int balance=points();
        for(var r:Achievements.Reward.values()) if(purchases.contains(r.name())) balance-=r.cost;
        return balance;
    }
    boolean buy(Achievements.Reward r) {
        if(owned.contains(r.name()) || balance()<r.cost) return false;
        purchases.add(r.name());
        owned.add(r.name());
        dirty=true;
        return true;
    }
    public int points() {
        int sum=0;
        for(var goal:ALL) if (dates.containsKey(goal.id())) sum+=goal.tier.points;
        return sum;
    }
    public long value(Goal goal) { return Math.min(goal.need,progress.getOrDefault(goal.metric,0L)); }
    boolean dirty;
    void best(String metric,long n) {
        if(n>progress.getOrDefault(metric,0L)) { progress.put(metric,n); dirty=true; }
    }
    void miss(double distance) { if(distance>=0 && distance<.1-1e-9) best("near",1); }
    void timed(long ms) { if(ms>0 && ms<10000) best("fast",1); }
    List<Goal> award(long now) {
        List<Goal> added=new ArrayList<>();
        for(var goal:ALL) if(value(goal)>=goal.need && dates.putIfAbsent(goal.id(),now)==null) {
            added.add(goal); dirty=true;
        }
        return added;
    }
    private static final Set<String> SLAYERS=new HashSet<>(), DRAGONS=new HashSet<>();
    static {
        for(String key:DropTable.all().keySet()) {
            String name=key.substring(key.indexOf('|')+1);
            if(key.startsWith("Slayers|")) SLAYERS.add(name);
            else if(key.startsWith("Bosses|") && name.endsWith(" Dragon")) DRAGONS.add(name);
        }
    }
    void scan(DropBook book) {
        best("unique",book.items.size());
        best("pin",book.pins.size());
        long dragon=0,slayer=0,kinds=0;
        for(var e:book.kills.entrySet()) {
            String source=e.getKey();
            if(SLAYERS.contains(source)) slayer+=e.getValue();
            if(DRAGONS.contains(source) && e.getValue()>0) { dragon+=e.getValue(); kinds++; }
            // Restrict droughts to actual loot tables for that boss.
            for(String item:book.catalog.getOrDefault(source,List.of()))
                best("dry",book.dry(new DropBook.Target(source,item)));
        }
        best("dragon",dragon); best("kinds",kinds); best("slayer",slayer);
        best("nihil",book.kills.getOrDefault(DropTable.NIHIL,0L));
        best("orion",book.kills.getOrDefault("Orion",0L));
        best("gold",book.kills.getOrDefault("Golden Dragon",0L));
        int worm=0;
        for(var e:book.items.entrySet()) {
            var item=e.getValue();
            switch(e.getKey()) {
                case "Summoning Eye" -> best("eye",item.count);
                case "Judgement Core" -> best("core",item.count);
                case "Shard of the Shredded" -> best("shard",item.count);
                case "Goop" -> best("goop",item.count);
                case "Golden Egg" -> best("egg",item.count);
            }
            if(item.sources.contains("Wormhole Core")) worm++;
            if(item.best==1) best("back",1);
            best("dry",item.worst);
            best("worth",(long)(item.peak/1e6));
        }
        best("worm",worm);
    }
    void session(PlaySession s) {
        best("time",s.played/60000);
        s.xp.forEach((k,v)->{ if(k.equalsIgnoreCase("mining") && Double.isFinite(v)) best("ore",v.longValue()); });
        for(var m:s.misses.values()) miss(m.points());
        for(long ms:s.fastest.values()) timed(ms);
    }
    public static Medals sample() {
        var m=new Medals();
        m.best("unique",37); m.best("dry",694); m.best("eye",62); m.best("worth",920);
        m.best("slayer",122); m.best("dragon",44); m.best("friends",9); m.best("worm",3);
        m.award(System.currentTimeMillis());
        return m;
    }
}
