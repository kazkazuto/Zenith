package dev.zenith.feature;

import dev.zenith.core.Category;
import java.util.List;

/** Uses the same sidebar snapshot as Top Bar, even when that bar is disabled. */
public final class DragonInfo extends Panel {
    private static DragonInfo instance;
    private static List<Row> live = List.of();

    public DragonInfo() {
        super("dragonInfo", "Dragon Info", "Dragon health and your damage during the fight. Replaces the small Top Bar readout.", Category.COMBAT, true, .59f, .22f);
        instance = this;
    }

    static boolean on() { return instance != null && instance.enabled(); }

    static void update(String hp, String damage) {
        live = hp == null || !on() ? List.of() : values(hp,damage);
    }

    private static List<Row> values(String hp, String damage) {
        return List.of(new Row("Dragon HP", TopBar.shorten(hp,1000000), 0xFFFF7186),
            new Row("Your damage", damage == null ? "—" : TopBar.shorten(damage,1000000), 0xFFFFD16C));
    }

    @Override protected List<Row> rows(boolean sample) {
        return sample ? values("75,000,000","1,250,000") : live;
    }
}
