package dev.zenith.feature.rune;

import dev.zenith.feature.custom.ItemCustomizer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** The runes there are to pick from, each with what it looks like and the item that stands for it in the menu. */
public enum Rune {
	ANTLERS(On.HELMET, "Antlers", "A pair of brown antlers", Items.STICK),
	BLAZING_SUN(On.HELMET, "Blazing Sun", "A ring of fire with rays going around it", Items.BLAZE_POWDER),
	CROWNED(On.HELMET, "Crowned", "A gold crown with red and blue gems", Items.GOLDEN_HELMET),
	RAINY_DAY(On.HELMET, "Rainy Day", "A rain cloud over your head, with lightning", Items.WATER_BUCKET),
	SMITTEN(On.HELMET, "Smitten", "A heart over your head", Items.PINK_DYE),
	SPELLBOUND(On.HELMET, "Spellbound", "White letters circling your head", Items.ENCHANTED_BOOK),

	BLOOMING(On.CHESTPLATE, "Blooming", "Flowers floating around you", Items.POPPY),
	ENCHANT(On.CHESTPLATE, "Enchant", "Letters flying to you", Items.ENCHANTING_TABLE),
	GRAND_FREEZING(On.CHESTPLATE, "Grand Freezing", "Two rings of frost with bits of ice", Items.PACKED_ICE),
	GRAND_GARDENING(On.CHESTPLATE, "Grand Gardening", "A green ring with two waves rising from it", Items.MOSS_BLOCK),
	GRAND_LEAFING(On.CHESTPLATE, "Grand Leaf-ing", "Petals and leaves around your feet", Items.CHERRY_LEAVES),
	GRAND_SEARING(On.CHESTPLATE, "Grand Searing", "Fire spiraling around your legs", Items.FIRE_CHARGE),
	HARMONY(On.CHESTPLATE, "Harmony", "Soft colored notes", Items.NOTE_BLOCK),
	ORNAMENTAL(On.CHESTPLATE, "Ornamental", "White sparks and colored lights, like a tree", Items.SPRUCE_SAPLING),
	PEAFOWL(On.CHESTPLATE, "Peafowl", "A blue peacock's fan behind you", Items.FEATHER),
	PRIMAL_FEAR(On.CHESTPLATE, "Primal Fear", "Purple and dark sparks", Items.CRYING_OBSIDIAN),
	SUNNY_SPIRAL(On.CHESTPLATE, "Sunny Spiral", "An orange spiral", Items.ORANGE_DYE),
	SUPER_PUMPKIN(On.CHESTPLATE, "Super Pumpkin", "You, inside a glowing pumpkin", Items.CARVED_PUMPKIN),
	TURKEY(On.CHESTPLATE, "Turkey", "A wide fan of brown feathers", Items.COOKED_CHICKEN),

	CLOUDS(On.BOOTS, "Clouds", "Small clouds where you walk", Items.WHITE_WOOL),
	COUTURE(On.BOOTS, "Couture", "A spiral of flames and sparks", Items.CAMPFIRE),
	DARKNESS_WITHIN(On.BOOTS, "Darkness Within", "Dark smoke where you walk", Items.COAL),
	ENDERSNAKE(On.BOOTS, "Endersnake", "A purple zigzag behind you", Items.ENDER_PEARL),
	FLOWER_CARPET(On.BOOTS, "Flowery Carpet", "A green trail with every color in it", Items.PINK_PETALS),
	FLOWING_FALL(On.BOOTS, "Flowing Fall", "Flowers growing behind you", Items.WILDFLOWERS),
	GOLDEN_CARPET(On.BOOTS, "Golden Carpet", "A gold trail lined with flames", Items.YELLOW_CARPET),
	HOT(On.BOOTS, "Hot", "Drops of lava where you walk", Items.LAVA_BUCKET),
	ICE_SKATES(On.BOOTS, "Ice Skates", "Snow and ice where you walk", Items.ICE),
	RAINBOW(On.BOOTS, "Rainbow", "Swirls of every color where you walk", Items.MAGENTA_DYE),
	RAINBOW_CARPET(On.BOOTS, "Rainbow Carpet", "A trail of every color between white sparks", Items.LIGHT_BLUE_CARPET),
	REDSTONE(On.BOOTS, "Redstone", "Redstone dust where you walk", Items.REDSTONE),
	SNAKE(On.BOOTS, "Snake", "Green stars in a zigzag", Items.LIME_DYE),
	SPARKLING(On.BOOTS, "Sparkling", "Firework sparks where you walk", Items.FIREWORK_STAR),
	TIDAL(On.BOOTS, "Tidal", "A blue wave behind you", Items.PRISMARINE_CRYSTALS),
	ZAP(On.BOOTS, "Zap", "Yellow dust where you walk", Items.GLOWSTONE_DUST),

	BITE(On.BOW, "Bite", "Green stars and lava side by side", Items.SPIDER_EYE),
	END(On.BOW, "End", "Black smoke and purple sparks", Items.ENDER_EYE),
	FIRE_SPIRAL(On.BOW, "Fire Spiral", "Fire spiraling around the arrow", Items.FIRE_CHARGE),
	GEM(On.BOW, "Gem", "Green stars", Items.EMERALD),
	GOLDEN(On.BOW, "Golden", "Gold falling from the arrow", Items.GOLD_INGOT),
	ICE(On.BOW, "Ice", "White smoke", Items.SNOWBALL),
	LAVA(On.BOW, "Lava", "Drops of lava", Items.LAVA_BUCKET),
	MAGICAL(On.BOW, "Magical", "Purple sparks", Items.AMETHYST_SHARD),
	SLIMY(On.BOW, "Slimy", "Bits of slime", Items.SLIME_BALL),
	SMOKEY(On.BOW, "Smokey", "Smoke", Items.GUNPOWDER),
	WAKE(On.BOW, "Wake", "Drops of water", Items.WATER_BUCKET),
	WHITE_SPIRAL(On.BOW, "White Spiral", "White sparks spiraling around the arrow", Items.FIREWORK_ROCKET),

	BLOOD(On.WEAPON, "Blood", "Red sparks where a mob dies", Items.RED_DYE),
	HEARTS(On.WEAPON, "Hearts", "A big heart where a mob dies", Items.PINK_DYE),
	HEARTSPLOSION(On.WEAPON, "Heartsplosion", "Hearts bursting from where a mob dies", Items.TNT),
	JERRY(On.WEAPON, "Jerry", "Villager eggs where a mob dies, and a Jerry", Items.VILLAGER_SPAWN_EGG),
	MEOW_MUSIC(On.WEAPON, "Meow Music", "A note and a meow when a mob dies", Items.COD),
	MUSIC(On.WEAPON, "Music", "Notes and a short tune when a mob dies", Items.NOTE_BLOCK),
	SNOW(On.WEAPON, "Snow", "Snowflakes where a mob dies", Items.SNOWBALL),
	SPIRIT(On.WEAPON, "Spirit", "Letters and souls rising from where a mob dies", Items.SOUL_LANTERN);

	/** What a rune goes on. */
	public enum On {
		HELMET("helmets"), CHESTPLATE("chestplates"), BOOTS("boots"), BOW("bows"), WEAPON("weapons");

		/** What it's called when there are several. */
		public final String many;

		On(String many) {
			this.many = many;
		}

		boolean fits(ItemStack s) {
			EquipmentSlot worn = ItemCustomizer.armorSlot(s);
			return switch (this) {
				case HELMET -> worn == EquipmentSlot.HEAD || worn == null && ItemCustomizer.skull(s);
				case CHESTPLATE -> worn == EquipmentSlot.CHEST;
				case BOOTS -> worn == EquipmentSlot.FEET;
				case BOW -> s.is(Items.BOW);
				case WEAPON -> worn == null && !s.is(Items.BOW) && !s.is(Items.CROSSBOW) && !s.is(ItemTags.HOES) && !s.is(ItemTags.SHOVELS) && !s.is(ItemTags.PICKAXES)
						&& (s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES) || s.has(DataComponents.WEAPON));
			};
		}
	}

	public final On on;
	public final String label, about;
	private final Item icon;

	Rune(On on, String label, String about, Item icon) {
		this.on = on;
		this.label = label;
		this.about = about;
		this.icon = icon;
	}

	public ItemStack icon() {
		return new ItemStack(icon);
	}

	public boolean fits(ItemStack stack) {
		return on.fits(stack);
	}

	/** The runes an item can have; none for most. */
	public static List<Rune> all(ItemStack stack) {
		return Stream.of(values()).filter(r -> r.fits(stack)).toList();
	}

	/** A rune by the name it's saved under, or null. */
	public static Rune of(String id) {
		if (id == null || id.isEmpty()) return null;
		for (Rune r : values()) if (r.name().equals(id)) return r;
		return null;
	}

	public String id() {
		return name();
	}

	@Override
	public String toString() {
		return name().toLowerCase(Locale.ROOT);
	}
}
