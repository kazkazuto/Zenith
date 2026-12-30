package dev.zenith.feature.party;

import net.minecraft.world.item.*;

/** What a party is for. */
public enum PartyType {
	DRAGONS("Dragons", "Dragons", 0xFFB06CFF, 3, "The End", "skill:combat", Items.DRAGON_HEAD),
	GOLDEN("Golden Dragons", "Golden", 0xFFFFC53D, 3, "The End", "skill:combat", Items.GOLD_BLOCK),
	ANCIENT("Ancient Dragons", "Ancient", 0xFFFF7A4D, 3, "The End", "skill:combat", Items.ANCIENT_DEBRIS),
	WARDEN("Warden", "Warden", 0xFF2FD6C8, 4, "The Rift", "skill:combat", Items.SCULK_CATALYST),
	DISTURBED("The Disturbed", "Disturbed", 0xFFFF5C8A, 4, "The End", "skill:combat", Items.WITHER_SKELETON_SKULL),
	WORMHOLE("Wormhole", "Wormhole", 0xFF6C8CFF, 3, "The Rift", "skill:mining", Items.ENDER_EYE),
	CORE("Wormhole Core", "WH Core", 0xFFE36CFF, 3, "The Rift", "skill:mining", Items.NETHER_STAR),
	ORION("Orion's Starfall", "Orion", 0xFF7FA8FF, 4, "The End", "skill:combat", Items.SPYGLASS);

	public final String label, tab, region, need;
	public final int color, size;
	private final Item item;
	private ItemStack icon;

	PartyType(String label, String tab, int color, int size, String region, String need, Item item) {
		this.label = label;
		this.tab = tab;
		this.color = color;
		this.size = size;
		this.region = region;
		this.need = need;
		this.item = item;
	}

	public ItemStack icon() {
		if (icon == null) icon = new ItemStack(item);
		return icon;
	}
}
