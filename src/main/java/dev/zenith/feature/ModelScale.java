package dev.zenith.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.setting.Setting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.List;

/** Client-side model and first-person animation settings. */
public final class ModelScale extends Feature {
	private static ModelScale instance;

	public enum Preset {
		DEFAULT("Default"), SMALL_ITEMS("Small Items"), EXTENDED_HANDS("Extended Hands"), CUSTOM("Custom");

		public final String label;

		Preset(String label) { this.label = label; }
	}

	private final IntSetting self = scale("self", "Your player");
	private final IntSetting others = scale("others", "Other players");
	private final IntSetting npc = scale("npc", "Player-shaped NPCs");
	private final IntSetting villagers = scale("villagers", "Villagers");
	private final BoolSetting preview = add(new BoolSetting("preview", "Live preview", "Clear the backdrop while these settings are open. The swing repeats in first person.", true));

	private final BoolSetting punchyHands = add(new BoolSetting("punchyHands", "Use Punchy hands",
			"Use Punchy's hands, held items, and animations when Punchy is enabled in its own menu.", false));

	private final Hand main = new Hand("main", "Main hand");
	private final Hand off = new Hand("off", "Offhand");
	private final BoolSetting extendedArms = add(new BoolSetting("extendedArms", "Extended arm pose", "Draw the first-person arms and held items together in an extended pose.", false));
	private final BoolSetting weaponHit = add(new BoolSetting("weaponHit", "Weapon hit animation", "Use a different swing for each kind of weapon or tool in the extended arm pose.", false).under(extendedArms));
	private final BoolSetting bowDraw = add(new BoolSetting("bowDraw", "Bow draw animation", "Use the extended arms to draw bows and play a sound as the string starts to pull.", true).under(extendedArms));
	private InteractionHand drawingBow;
	private LocalPlayer bowPlayer;
	private final BoolSetting swing = add(new BoolSetting("swing", "Customize swing", "Set the arc, drift, and playback speed of the first-person swing.", false));
	private final BoolSetting hideSwing = add(new BoolSetting("hideSwing", "Disable swing", "Keep the first-person hand still when swinging.", false).under(swing));
	private final BoolSetting finishSwing = add(new BoolSetting("finishSwing", "Finish swing before restarting",
			"Let the current first-person swing finish before another click can restart it.", true).under(swing));
	private final BoolSetting noBob = add(new BoolSetting("noBob", "Disable swing bobbing", "Remove the default vertical bounce from the swing.", false).under(swing));
	private final BoolSetting ignoreEffects = add(new BoolSetting("ignoreEffects", "Ignore swing effects", "Use a six-tick swing before applying speed, regardless of Haste or Mining Fatigue.", false).under(swing));
	private final IntSetting speed = slider("swingSpeed", "Swing speed", 100, 10, 300, "%", swing);
	private final IntSetting pre = angle("swingPre", "Pre-rotation", 45, swing);
	private final IntSetting arcY = angle("swingY", "Y arc", -20, swing);
	private final IntSetting arcZ = angle("swingZ", "Z arc", -20, swing);
	private final IntSetting arcX = angle("swingX", "X arc", -80, swing);
	private final IntSetting counter = angle("swingCounter", "Counter-rotation", -45, swing);
	private final IntSetting driftX = slider("swingDriftX", "X drift", -40, -200, 200, "%", swing);
	private final IntSetting driftY = slider("swingDriftY", "Y drift", 20, -200, 200, "%", swing);
	private final IntSetting driftZ = slider("swingDriftZ", "Z drift", -20, -200, 200, "%", swing);

	private final SmoothScale ownScale = new SmoothScale();
	private final SmoothScale otherScale = new SmoothScale();
	private final SmoothScale npcScale = new SmoothScale();
	private final SmoothScale villagerScale = new SmoothScale();

	private final Setting<JsonObject> presetLibrary = add(new Setting<>("presets", "", "", new JsonObject()) {
		@Override public JsonElement save() { return get(); }
		@Override public void load(JsonElement json) {
			if (json.isJsonObject()) set(json.getAsJsonObject().deepCopy());
		}
	});
	private final JsonObject defaults;

	public ModelScale() {
		super("modelScale", "Model & Hand Scaling", "Scale player and NPC models and customize each first-person hand and swing.", Category.VISUAL, false);
		instance = this;
		defaults = snapshot();
	}

	@Override public void init() {
		PunchyHands.init();
		ClientTickEvents.END_CLIENT_TICK.register(this::bowSound);
		if (editingCustom()) return;
		JsonObject current = snapshot();
		for (Preset preset : List.of(Preset.SMALL_ITEMS, Preset.EXTENDED_HANDS)) {
			if (current.equals(builtin(preset, true))) {
				loadHandSettings(builtin(preset));
				break;
			}
		}
	}

	public boolean weaponHitEnabled() { return weaponHit.on(); }
	public void weaponHitEnabled(boolean on) { weaponHit.set(on); }

	public boolean punchyHandsEnabled() { return punchyHands.on(); }
	public void punchyHandsEnabled(boolean on) {
		punchyHands.set(on);
		Features.save();
	}

	public static boolean usingZenithHands() {
		return instance != null && instance.enabled() && !(PunchyHands.installed() && instance.punchyHands.on());
	}

	public static boolean extendedArms() {
		return usingZenithHands() && instance.extendedArms.on();
	}

	public static boolean bowDraw() {
		return extendedArms() && instance.bowDraw.on();
	}

	private void bowSound(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player != bowPlayer) {
			bowPlayer = player;
			drawingBow = null;
		}
		InteractionHand bow = bowDraw() && player != null && mc.level != null && mc.options.getCameraType().isFirstPerson()
				&& player.isUsingItem() && player.getUseItem().is(Items.BOW) ? player.getUsedItemHand() : null;
		if (bow != null && bow != drawingBow && player.getTicksUsingItem() <= 2) {
			mc.level.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_LOADING_START.value(),
					SoundSource.PLAYERS, .55f, .83f, false);
		}
		drawingBow = bow;
	}

	public static boolean weaponHit() {
		return extendedArms() && instance.weaponHit.on();
	}

	public Hand mainHand() { return main; }
	public Hand offHand() { return off; }

	public List<Setting<?>> advancedSettings() {
		return settings().stream().filter(setting -> setting != presetLibrary).toList();
	}

	private List<Setting<?>> presetSettings() {
		return advancedSettings().stream().filter(setting -> setting != self && setting != others
				&& setting != npc && setting != villagers && setting != preview && setting != punchyHands).toList();
	}

	private JsonObject snapshot() {
		var result = new JsonObject();
		for (Setting<?> setting : presetSettings()) result.add(setting.key, setting.save());
		return result;
	}

	private JsonObject builtin(Preset preset) {
		return builtin(preset, false);
	}

	private JsonObject builtin(Preset preset, boolean previousVersion) {
		var result = defaults.deepCopy();
		if (preset == Preset.SMALL_ITEMS || preset == Preset.EXTENDED_HANDS) {
			for (String side : List.of("main", "off")) {
				result.addProperty(side + "Item", true);
				result.addProperty(side + "Size", preset == Preset.SMALL_ITEMS ? 68 : 90);
				if (preset == Preset.SMALL_ITEMS) {
					result.addProperty(side + "Arm", true);
					result.addProperty(side + "Center", previousVersion ? 18 : -19);
					result.addProperty(side + "ArmY", 16);
					result.addProperty(side + "ArmZ", -26);
				}
			}
		}
		if (preset == Preset.EXTENDED_HANDS) {
			result.addProperty("extendedArms", !previousVersion);
			for (String side : List.of("main", "off")) {
				result.addProperty(side + "Arm", true);
				result.addProperty(side + "HoldArm", true);
				if (previousVersion) {
					result.addProperty(side + "ArmY", 6);
					result.addProperty(side + "ArmZ", -47);
				}
			}
		}
		return result;
	}

	private boolean editingCustom() {
		return presetLibrary.get().get("editingCustom") instanceof com.google.gson.JsonPrimitive flag
				&& flag.isBoolean() && flag.getAsBoolean();
	}

	public Preset preset() {
		if (editingCustom()) return Preset.CUSTOM;
		JsonObject current = snapshot();
		for (Preset preset : List.of(Preset.DEFAULT, Preset.SMALL_ITEMS, Preset.EXTENDED_HANDS)) {
			if (current.equals(builtin(preset))) return preset;
		}
		return Preset.CUSTOM;
	}

	public void select(Preset preset) {
		if (preset == preset()) return;
		rememberCustom();
		var library = presetLibrary.get();
		var custom = library.get("custom");
		library.addProperty("editingCustom", preset == Preset.CUSTOM);
		if (preset != Preset.CUSTOM) apply(builtin(preset));
		else if (custom instanceof JsonObject draft) apply(draft);
		else Features.save();
	}

	private void rememberCustom() {
		if (preset() == Preset.CUSTOM) presetLibrary.get().add("custom", snapshot());
	}

	private void apply(JsonObject values) {
		loadHandSettings(values);
		Features.save();
	}

	private void loadHandSettings(JsonObject values) {
		for (Setting<?> setting : presetSettings()) {
			JsonElement value = values.get(setting.key);
			setting.load(value == null ? defaults.get(setting.key) : value);
		}
	}

	private JsonObject saved() {
		var library = presetLibrary.get();
		if (!(library.get("saved") instanceof JsonObject)) library.add("saved", new JsonObject());
		return library.getAsJsonObject("saved");
	}

	public List<String> savedNames() {
		return saved().keySet().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
	}

	public boolean savePreset(String name) {
		String label = name.strip();
		if (label.isEmpty() || label.length() > 24) return false;
		for (Preset preset : Preset.values()) if (preset.label.equalsIgnoreCase(label)) return false;
		saved().keySet().removeIf(label::equalsIgnoreCase);
		saved().add(label, snapshot());
		Features.save();
		return true;
	}

	public void loadPreset(String name) {
		if (saved().get(name) instanceof JsonObject values) {
			rememberCustom();
			presetLibrary.get().addProperty("editingCustom", true);
			apply(values);
		}
	}

	public void deletePreset(String name) {
		saved().remove(name);
		Features.save();
	}

	private IntSetting scale(String id, String label) {
		return add(new IntSetting(id, label, "Size relative to the original model.", 100, 10, 300, "%"));
	}

	private IntSetting slider(String id, String label, int initial, int low, int high, String unit, Setting<?> parent) {
		return add(new IntSetting(id, label, label + ".", initial, low, high, unit).under(parent));
	}

	private IntSetting angle(String id, String label, int initial, Setting<?> parent) {
		return slider(id, label, initial, -180, 180, "°", parent);
	}

	public static boolean preview() {
		return instance != null && instance.enabled() && instance.preview.on();
	}

	public static void scaleModel(LivingEntity entity, LivingEntityRenderState state) {
		ModelScale settings = instance;
		if (settings == null) return;
		var mc = Minecraft.getInstance();
		float scale;
		if (entity instanceof AbstractVillager) {
			scale = settings.villagerScale.value(settings.target(settings.villagers));
		} else if (entity instanceof Player) {
			if (entity == mc.player) scale = settings.ownScale.value(settings.target(settings.self));
			else if (mc.getConnection() != null && mc.getConnection().getPlayerInfo(entity.getUUID()) == null) {
				scale = settings.npcScale.value(settings.target(settings.npc));
			} else scale = settings.otherScale.value(settings.target(settings.others));
		} else return;

		if (scale == 1f) return;
		state.scale *= scale;
		state.boundingBoxHeight *= scale;
		state.boundingBoxWidth *= scale;
		if (state.nameTagAttachment != null) state.nameTagAttachment = state.nameTagAttachment.scale(scale);
	}

	private float target(IntSetting setting) {
		return enabled() ? setting.get() / 100f : 1f;
	}

	private static final class SmoothScale {
		private float scale = 1f;
		private long updated;

		float value(float target) {
			long now = System.nanoTime();
			float elapsed = updated == 0 ? 0 : Math.min(0.05f, (now - updated) / 1_000_000_000f);
			updated = now;
			scale += (target - scale) * (float) -Math.expm1(-18 * elapsed);
			if (Math.abs(target - scale) < .001f) scale = target;
			return scale;
		}
	}

	public static Hand hand(InteractionHand side) {
		if (!usingZenithHands()) return null;
		return side == InteractionHand.MAIN_HAND ? instance.main : instance.off;
	}

	public final class Hand {
		private final BoolSetting arm;
		private final BoolSetting item;
		private final BoolSetting holdArm;
		private final IntSetting armX, armY, armZ, center, height;
		private final IntSetting itemX, itemY, itemZ, pitch, yaw, roll, size;

		private Hand(String prefix, String name) {
			arm = add(new BoolSetting(prefix + "Arm", name + " arm position", "Move this arm and the item it holds.", false));
			holdArm = add(new BoolSetting(prefix + "HoldArm", name + " visible with item", "Show the player’s arm while holding an item.", false).under(arm));
			armX = offset(prefix + "ArmX", "Arm X", arm);
			armY = offset(prefix + "ArmY", "Arm Y", arm);
			armZ = offset(prefix + "ArmZ", "Arm Z", arm);
			center = offset(prefix + "Center", "Toward screen center", arm);
			height = slider(prefix + "Height", "Arm height bob", 100, 0, 200, "%", arm);
			item = add(new BoolSetting(prefix + "Item", name + " item transform", "Scale, move, or rotate this held item independently of its arm.", false));
			itemX = offset(prefix + "ItemX", "Item X", item);
			itemY = offset(prefix + "ItemY", "Item Y", item);
			itemZ = offset(prefix + "ItemZ", "Item Z", item);
			pitch = angle(prefix + "Pitch", "Item X rotation", 0, item);
			yaw = angle(prefix + "Yaw", "Item Y rotation", 0, item);
			roll = angle(prefix + "Roll", "Item Z rotation", 0, item);
			size = slider(prefix + "Size", "Item size", 100, 10, 300, "%", item);
		}

		private IntSetting offset(String id, String label, Setting<?> parent) {
			return slider(id, label, 0, -200, 200, "%", parent);
		}

		public boolean showHoldingArm() { return holdArm.on(); }
		public void showHoldingArm(boolean value) { holdArm.set(value); }
		public int distance() { return arm.on() ? -armZ.get() : 0; }
		public void distance(int value) { arm.set(true); armZ.set(-value); }
		public int itemSize() { return item.on() ? size.get() : 100; }
		public void itemSize(int value) { item.set(true); size.set(value); }

		public void moveArm(PoseStack pose, boolean empty, HumanoidArm physicalArm) {
			if (!arm.on()) return;
			float depth = armZ.get() / 100f;
			if (empty && holdArm.on() && !extendedArms.on()) depth *= .25f;
			int inward = physicalArm == HumanoidArm.RIGHT ? -center.get() : center.get();
			pose.translate((armX.get() + inward) / 100f, armY.get() / 100f, depth);
		}

		public float equip(float original) {
			return arm.on() ? original * height.get() / 100f : original;
		}

		public void transformItem(PoseStack pose) {
			if (!item.on()) return;
			pose.translate(itemX.get() / 100f, itemY.get() / 100f, itemZ.get() / 100f);
			pose.mulPose(Axis.XP.rotationDegrees(pitch.get()));
			pose.mulPose(Axis.YP.rotationDegrees(yaw.get()));
			pose.mulPose(Axis.ZP.rotationDegrees(roll.get()));
			float factor = size.get() / 100f;
			pose.scale(factor, factor, factor);
		}
	}

	public static boolean customSwing() {
		return usingZenithHands() && instance.swing.on();
	}

	public static boolean finishSwing() {
		return customSwing() && instance.finishSwing.on() && !instance.hideSwing.on() && !previewingSwing();
	}

	private static boolean previewingSwing() {
		return Minecraft.getInstance().screen instanceof dev.zenith.ui.ZenithScreen menu && menu.modelScalePreview();
	}

	public static float swingDuration(int vanilla) {
		ModelScale s = instance;
		return (s.ignoreEffects.on() ? 6 : Math.max(1, vanilla)) * 100f / s.speed.get();
	}

	/** Tracks visual swings independently of vanilla's click-triggered restarts. */
	public static final class SwingClock {
		private long lastTrigger = -1;
		private double start;
		private double end;

		public float advance(double now, long trigger, float duration) {
			if (trigger != -1 && trigger != lastTrigger && now >= end) {
				start = now;
				end = now + duration;
			}
			lastTrigger = trigger;
			return now < end ? (float) ((now - start) / (end - start)) : 0f;
		}

		public void reset() {
			lastTrigger = -1;
			start = end = 0;
		}
	}

	public static float progress(LocalPlayer player, float partial, float original, int duration, long started) {
		if (!customSwing()) return weaponHit() && previewingSwing() ? previewProgress(6f) : original;
		ModelScale s = instance;
		if (s.hideSwing.on()) return 0f;
		if (s.speed.get() == 100 && !s.ignoreEffects.on() && !previewingSwing()) {
			return original;
		}
		float ticks = swingDuration(duration);
		float elapsed = started < 0 ? Float.POSITIVE_INFINITY : (player.tickCount - started) + partial;
		if (previewingSwing()) return previewProgress(ticks);
		float phase = elapsed / ticks;
		return phase < 1 ? Math.max(0, phase) : 0;
	}

	private static float previewProgress(float ticks) {
		long cycle = (long) ((ticks + 6) * 50_000_000d);
		float phase = Math.floorMod(System.nanoTime(), cycle) / (50_000_000f * ticks);
		return phase < 1f ? phase : 0f;
	}

	public static void swingDrift(PoseStack pose, HumanoidArm arm, float progress) {
		ModelScale s = instance;
		float root = Mth.sqrt(progress) * Mth.PI;
		int sign = arm == HumanoidArm.RIGHT ? 1 : -1;
		pose.translate(sign * s.driftX.get() * Mth.sin(root) / 100f,
				s.noBob.on() ? 0f : s.driftY.get() * Mth.sin(2 * root) / 100f,
				s.driftZ.get() * Mth.sin(progress * Mth.PI) / 100f);
	}

	public static void swingArc(PoseStack pose, HumanoidArm arm, float progress) {
		ModelScale s = instance;
		int sign = arm == HumanoidArm.RIGHT ? 1 : -1;
		float wide = Mth.sin(Mth.sqrt(progress) * Mth.PI);
		float tight = Mth.sin(progress * progress * Mth.PI);
		// The pre-rotation and counter-rotation fade together at rest.
		pose.mulPose(Axis.YP.rotationDegrees(sign * (s.pre.get() * wide + s.arcY.get() * tight)));
		pose.mulPose(Axis.ZP.rotationDegrees(sign * s.arcZ.get() * wide));
		pose.mulPose(Axis.XP.rotationDegrees(s.arcX.get() * wide));
		pose.mulPose(Axis.YP.rotationDegrees(sign * s.counter.get() * wide));
	}
}
