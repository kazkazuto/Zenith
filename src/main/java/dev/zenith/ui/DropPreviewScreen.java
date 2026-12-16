package dev.zenith.ui;

import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.scene.DropScenes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The menu steps aside so a drop preview plays over the game as it really would. Right-click shows the next one
 * (the next rarity's pop-up, or the next scene), left-click plays the same one again, Esc goes back to the menu.
 */
public final class DropPreviewScreen extends Screen {
	public enum Kind { POPUP, SCENE }

	private static final String[][] SCENES = {
			{"Necron's Handle", "CRAZY RARE"}, {"Phoenix", "PET"}, {"Golden Egg", "RNGESUS"}, {"Void Core", "RNGESUS"},
			{"Warden Heart", "CRAZY RARE"}, {"Judgement Core", "CRAZY RARE"}, {"Frozen Core", "RNGESUS"}, {"Warden Core", "LEGENDARY"}};

	private final Screen parent;
	private final Kind kind;
	private int index = -1;
	private String label = "";

	public DropPreviewScreen(Screen parent, Kind kind) {
		super(Component.literal("Drop preview"));
		this.parent = parent;
		this.kind = kind;
	}

	@Override
	protected void init() {
		if (index < 0) next();
	}

	private void next() {
		if (kind == Kind.POPUP) {
			label = DropAlerts.previewNext();
		} else {
			index = (index + 1) % SCENES.length;
			play();
		}
		if (kind == Kind.POPUP) index = Math.max(index, 0);
	}

	private void play() {
		if (kind == Kind.POPUP) {
			label = DropAlerts.previewAgain();
			return;
		}
		String[] s = SCENES[index];
		ItemStack stack = stand(index);
		DropScenes.preview(s[1], s[0], () -> stack);
		label = s[0];
	}

	/** The phoenix pet's head texture, as the server's Phoenix pet item shows it. */
	private static final String PHOENIX_TEXTURE = "eyJ0ZXh0dXJlcyI6IHsiU0tJTiI6IHsidXJsIjogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjNhYWY3YjFhNzc4OTQ5Njk2Y2I5OWQ0ZjA0YWQxYWE1MThjZWVlMjU2YzcyZTVlZDY1YmZhNWMyZDg4ZDllIn19fQ==";

	/** What each drop looks like on the server: the item, its name in its rarity's color, and the rarity line. */
	public static ItemStack stand(int i) {
		ItemStack st;
		String name, rarity;
		int color;
		switch (i) {
			case 0 -> { st = new ItemStack(Items.STICK); name = "Necron's Handle"; rarity = "EPIC"; color = 0xAA00AA; }
			case 1 -> { st = phoenixHead(); name = "[Lvl 1] Phoenix"; rarity = "LEGENDARY PET"; color = 0xFFAA00; }
			case 4 -> { st = head(WARDEN_HEART_TEXTURE, "Warden Heart"); name = "Warden Heart"; rarity = "LEGENDARY"; color = 0xFFAA00; }
			case 5 -> { st = head(JUDGEMENT_CORE_TEXTURE, "Judgement Core"); name = "Judgement Core"; rarity = "LEGENDARY"; color = 0xFFAA00; }
			case 6 -> { st = frozenCore(); name = "Frozen Core"; rarity = "LEGENDARY"; color = 0xFFAA00; }
			case 7 -> { st = held("Warden Core", head(WARDEN_CORE_TEXTURE, "Warden Core")); name = "Warden Core"; rarity = "LEGENDARY"; color = 0xFFAA00; }
			case 2 -> { st = new ItemStack(Items.DRAGON_EGG); name = "Golden Egg"; rarity = "MYTHIC"; color = 0xFF55FF; }
			default -> { st = new ItemStack(Items.HEART_OF_THE_SEA); name = "Void Core"; rarity = "DIVINE"; color = 0x55FFFF; }
		}
		if (!st.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) || i != 7) st.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
				Component.literal(name).withStyle(sty -> sty.withColor(color).withItalic(false)));
		st.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(java.util.List.of(
				Component.literal(rarity).withStyle(sty -> sty.withColor(color).withBold(true).withItalic(false)))));
		return st;
	}

	/** The Warden Heart's and Judgement Core's head textures, as the server's items show them. */
	private static final String WARDEN_HEART_TEXTURE = "ewogICJ0aW1lc3RhbXAiIDogMTYxMDQwMjM1OTkxMSwKICAicHJvZmlsZUlkIiA6ICJiYjdjY2E3MTA0MzQ0NDEyOGQzMDg5ZTEzYmRmYWI1OSIsCiAgInByb2ZpbGVOYW1lIiA6ICJsYXVyZW5jaW8wMSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS8xOWEzYjVmYWIwMWRmYWJmMWY4YTgxNDQ0MGE4Y2U4MGRlMTA5YjEzNWE1MWFlZjIyNWM5ZWU5OGZlNDQ3ZTAiCiAgICB9CiAgfQp9";
	private static final String JUDGEMENT_CORE_TEXTURE = "ewogICJ0aW1lc3RhbXAiIDogMTY1ODkwNDIzNTQ3MywKICAicHJvZmlsZUlkIiA6ICIxNDU1MDNhNDRjZmI0NzcwYmM3NWNjMTRjYjUwMDE4NyIsCiAgInByb2ZpbGVOYW1lIiA6ICJMaWtlbHlFcmljIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzk1ZjM3MjZmNmJmYmM4MWYwNzAyNWYxZDZjYmVjN2Y4ZjdmYTdhYmRmM2EwYTg2YjgxOTdlMDkyMjE0ODYwYmEiCiAgICB9CiAgfQp9";

	/** The Warden Core wears the same head as the Warden Helmet. */
	private static final String WARDEN_CORE_TEXTURE = "eyJ0aW1lc3RhbXAiOjE1ODc4NTE2MTE5NDksInByb2ZpbGVJZCI6ImIwZDczMmZlMDBmNzQwN2U5ZTdmNzQ2MzAxY2Q5OGNhIiwicHJvZmlsZU5hbWUiOiJPUHBscyIsInNpZ25hdHVyZVJlcXVpcmVkIjp0cnVlLCJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZTVlYjBiZDg1YWFkZGYwZDI5ZWQwODJlYWMwM2ZjYWRlNDNkMGVlODAzYjBlODE2MmFkZDI4YTYzNzlmYjU0ZSIsIm1ldGFkYXRhIjp7Im1vZGVsIjoic2xpbSJ9fX19";

	/** Your own copy of an item if you carry one, so its preview shows the real thing; otherwise {@code other}. */
	private static ItemStack held(String name, ItemStack other) {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		if (player != null) {
			for (ItemStack s : player.getInventory().getNonEquipmentItems())
				if (dev.zenith.core.Items.name(s).contains(name)) return s.copy();
		}
		return other;
	}

	/** Your own Frozen Core, or a stand-in wearing the server pack's model for it while that pack is loaded. */
	private static ItemStack frozenCore() {
		ItemStack st = held("Frozen Core", new ItemStack(Items.HEART_OF_THE_SEA));
		var model = net.minecraft.resources.Identifier.fromNamespaceAndPath("dragsim", "f1/frozen_core");
		var files = net.minecraft.client.Minecraft.getInstance().getResourceManager();
		if (st.is(Items.HEART_OF_THE_SEA) && files.getResource(model.withPath(p -> "items/" + p + ".json")).isPresent())
			st.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, model);
		return st;
	}

	private static ItemStack phoenixHead() {
		return head(PHOENIX_TEXTURE, "Phoenix");
	}

	/** A player head wearing a skin texture (the base64 "textures" value). */
	private static ItemStack head(String texture, String owner) {
		ItemStack st = new ItemStack(Items.PLAYER_HEAD);
		try {
			com.google.gson.JsonObject o = new com.google.gson.JsonObject();
			com.google.gson.JsonArray id = new com.google.gson.JsonArray();
			// A made-up account id per head, so the game never mixes up their skins.
			int hsh = texture.hashCode();
			for (int v : new int[]{0x5A3F1C20 ^ hsh, 0x6E8B4D11, 0x9C2A7F03 ^ owner.hashCode(), 0x4B61D9E5}) id.add(v);
			o.add("id", id);
			o.addProperty("name", owner.replace(" ", "").replace("'", ""));
			com.google.gson.JsonArray props = new com.google.gson.JsonArray();
			com.google.gson.JsonObject t = new com.google.gson.JsonObject();
			t.addProperty("name", "textures");
			t.addProperty("value", texture);
			props.add(t);
			o.add("properties", props);
			net.minecraft.world.item.component.ResolvableProfile.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, o).result()
					.ifPresent(pr -> st.set(net.minecraft.core.component.DataComponents.PROFILE, pr));
		} catch (Exception ignored) {
		}
		return st;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// No blur or dimming: the preview should look exactly as it does in game.
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		String hint = "Previewing: " + label + "   ·   Right-click: next " + (kind == Kind.POPUP ? "rarity" : "scene") + "   ·   Left-click: again   ·   Esc: back to menu";
		int w = font.width(hint) + 16, x = (width - w) / 2, y = height - 22;
		Draw.round(g, x, y, w, 16, 5, 0xB0101014);
		Draw.textCentered(g, font, hint, width / 2, y + 4, 0xFFE6E6EE);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 1) next();
		else if (event.button() == 0) play();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 256) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		DropScenes.stop();
		DropAlerts.stopPreview();
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
