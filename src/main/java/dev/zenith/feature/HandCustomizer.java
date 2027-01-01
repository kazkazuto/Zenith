package dev.zenith.feature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.ZenithScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** Where the items you hold sit in first person, how big they are, and how they move. */
public final class HandCustomizer extends Feature {
	public static final String NAME = "Hand & Item Animations";
	private static HandCustomizer instance;

	/** A look to start from: size, height, distance, swing speed, swing strength, switch dip and sway. */
	enum Look {
		VANILLA(100, 0, 0, 100, 100, 100, 100), SMALL(70, 6, 0, 90, 80, 100, 100), TINY(45, 10, 0, 85, 60, 100, 100), CLOSE(90, 6, 12, 100, 100, 40, 100), STEADY(100, 0, 0, 100, 100, 0, 0), CUSTOM;

		final int[] values;

		Look(int... values) {
			this.values = values;
		}
	}

	private final ChoiceSetting<Look> look = add(new ChoiceSetting<>("look", "Preset", "A look to start from. It fills in the settings below, which you can then change. Vanilla puts everything back.", Look.VANILLA)).preview(this::fill);
	private final IntSetting size = slider("size", "Item size", "How big the item you hold is.", 100, 20, 200, "%");
	private final IntSetting side = slider("x", "Left or right", "Moves your hand toward the middle of the screen (left) or the edge (right).", 0, -100, 100, "%");
	private final IntSetting height = slider("y", "Up or down", "Moves your hand down (left) or up (right).", 0, -100, 100, "%");
	private final IntSetting near = slider("z", "Closer or farther", "Moves your hand away from you (left) or toward you (right).", 0, -100, 100, "%");
	private final IntSetting speed = slider("speed", "Swing speed", "How fast your hand swings. Only how it looks: you don't hit faster.", 100, 25, 300, "%");
	private final IntSetting strength = slider("strength", "Swing strength", "How far the item moves when you swing. 0% keeps it still.", 100, 0, 200, "%");
	private final IntSetting dip = slider("dip", "Switch animation", "How far your hand dips when you change items or after a hit. 0% turns it off.", 100, 0, 100, "%");
	private final IntSetting sway = slider("sway", "Hand sway", "How much your hand lags behind when you look around. 0% turns it off.", 100, 0, 100, "%");
	private final BoolSetting finish = add(new BoolSetting("finish", "Finish each swing", "Clicking quickly lets the swing finish before the next one starts.", false));
	private final BoolSetting turned = add(new BoolSetting("turned", "Rotate the item", "Turn the item in your hand.", false));
	private final IntSetting pitch = add(new IntSetting("pitch", "Tilt forward or back", "Tips the item away from you or toward you.", 0, -180, 180, "°").under(turned));
	private final IntSetting yaw = add(new IntSetting("yaw", "Turn left or right", "Turns the item around its upright axis.", 0, -180, 180, "°").under(turned));
	private final IntSetting roll = add(new IntSetting("roll", "Lean left or right", "Leans the item to one side.", 0, -180, 180, "°").under(turned));
	private final BoolSetting other = add(new BoolSetting("offhand", "Different offhand", "Gives your offhand its own size and place. Off uses the same as your main hand.", false));
	private final IntSetting offSize = add(new IntSetting("offSize", "Offhand item size", "How big the item in your offhand is.", 100, 20, 200, "%").under(other));
	private final IntSetting offSide = add(new IntSetting("offX", "Offhand left or right", "Moves your offhand toward the middle of the screen or the edge.", 0, -100, 100, "%").under(other));
	private final IntSetting offHeight = add(new IntSetting("offY", "Offhand up or down", "Moves your offhand down or up.", 0, -100, 100, "%").under(other));
	private final IntSetting offNear = add(new IntSetting("offZ", "Offhand closer or farther", "Moves your offhand away from you or toward you.", 0, -100, 100, "%").under(other));

	public HandCustomizer() {
		super("handCustomizer", NAME, "Changes the size and place of the items you hold in first person, and how they swing, switch and sway. Your hand shows beside the menu while you set it up, or behind it as you drag a slider.", Category.VISUAL, false);
		instance = this;
	}

	@Override
	public void init() {
		PunchyHands.init();
	}

	/** A slider a preset fills in. Moving it yourself makes the look your own. */
	private IntSetting slider(String key, String name, String description, int fallback, int min, int max, String unit) {
		return add(new IntSetting(key, name, description, fallback, min, max, unit)).preview(() -> {
			if (!filling) look.set(Look.CUSTOM);
		});
	}

	private boolean filling;

	private void fill() {
		int[] to = look.get().values;
		if (to.length == 0) return;
		filling = true;
		IntSetting[] all = {size, height, near, speed, strength, dip, sway};
		for (int i = 0; i < all.length; i++) all[i].set(to[i]);
		side.set(0);
		filling = false;
		finish.set(false);
		turned.set(false);
		other.set(false);
	}

	public static boolean on() {
		return instance != null && instance.enabled();
	}

	/** Moves the whole hand. */
	public static void place(PoseStack pose, boolean main, HumanoidArm arm) {
		HandCustomizer h = instance;
		boolean own = !main && h.other.on();
		float outward = (own ? h.offSide : h.side).get() / 200f;
		pose.translate(arm == HumanoidArm.RIGHT ? outward : -outward, (own ? h.offHeight : h.height).get() / 200f, (own ? h.offNear : h.near).get() / 200f);
	}

	/** Sizes and turns the item where it's held. */
	public static void shape(PoseStack pose, boolean main, HumanoidArm arm) {
		HandCustomizer h = instance;
		if (h.turned.on()) {
			int sign = arm == HumanoidArm.RIGHT ? 1 : -1;
			pose.mulPose(Axis.YP.rotationDegrees(sign * h.yaw.get()));
			pose.mulPose(Axis.XP.rotationDegrees(h.pitch.get()));
			pose.mulPose(Axis.ZP.rotationDegrees(sign * h.roll.get()));
		}
		float scale = (!main && h.other.on() ? h.offSize : h.size).get() / 100f;
		pose.scale(scale, scale, scale);
	}

	public static float dip(float equip) {
		return equip * instance.dip.get() / 100f;
	}

	public static float sway() {
		return on() ? instance.sway.get() / 100f : 1f;
	}

	/** Whether the swing itself is drawn here instead of by the game. */
	public static boolean ownSwing() {
		return on() && instance.strength.get() != 100;
	}

	/** An empty hand can't swing by part of its way, but it can stay still. */
	public static boolean still() {
		return on() && instance.strength.get() == 0;
	}

	/** The game's own swing of an item, with its moves and turns made larger or smaller. */
	public static void swing(PoseStack pose, HumanoidArm arm, float swing) {
		float by = instance.strength.get() / 100f, wide = Mth.sin(Mth.sqrt(swing) * Mth.PI), late = Mth.sin(swing * swing * Mth.PI);
		int sign = arm == HumanoidArm.RIGHT ? 1 : -1;
		pose.translate(sign * -.4f * wide * by, .2f * Mth.sin(Mth.sqrt(swing) * Mth.TWO_PI) * by, -.2f * Mth.sin(swing * Mth.PI) * by);
		pose.mulPose(Axis.YP.rotationDegrees(sign * (45 - 20 * late * by)));
		pose.mulPose(Axis.ZP.rotationDegrees(sign * -20 * wide * by));
		pose.mulPose(Axis.XP.rotationDegrees(-80 * wide * by));
		pose.mulPose(Axis.YP.rotationDegrees(sign * -45));
	}

	/** Follows your clicks to time a swing of another speed, or one that isn't cut short. */
	public static final class Clock {
		private LocalPlayer of;
		private long last = Long.MIN_VALUE;
		private double start, end;

		/** How far through a swing your hand is, from 0 to 1. {@code ticks} is how long the game's takes. */
		public float progress(LocalPlayer player, float partialTick, float vanilla, int ticks) {
			HandCustomizer h = instance;
			if (previewing()) return loop(6f * 100 / h.speed.get());
			if (!on() || h.speed.get() == 100 && !h.finish.on()) {
				of = null;
				return vanilla;
			}
			if (of != player) {
				of = player;
				last = Long.MIN_VALUE;
				start = end = 0;
			}
			return at(player.tickCount + partialTick, began(player.tickCount, player.swinging, player.swingTime), ticks, h.speed.get(), h.finish.on());
		}

		/** The tick the game's swing counts from, the same all the way through it: a click sets its time to -1, and the next tick to 0. */
		static long began(int tick, boolean swinging, int time) {
			return swinging ? (long) tick - time : Long.MIN_VALUE;
		}

		float at(double now, long began, int ticks, int speed, boolean finish) {
			// A click in the middle of a swing starts the game's over; here it waits its turn if you want it to.
			if (began != Long.MIN_VALUE && began != last && (!finish || now >= end)) {
				last = began;
				// From its first frame, wherever the game's own has got to by now.
				start = now;
				end = start + Math.max(1, ticks) * 100.0 / speed;
			}
			return now < end ? (float) Math.clamp((now - start) / (end - start), 0, 1) : 0;
		}
	}

	/** While the settings are open your hand keeps swinging, with a pause between. */
	private static float loop(float ticks) {
		float at = (System.nanoTime() / 50_000_000f) % (ticks + 8);
		return at < ticks ? at / ticks : 0;
	}

	/** Whether the menu is showing your hand beside these settings. */
	public static boolean previewing() {
		return on() && Minecraft.getInstance().screen instanceof ZenithScreen menu && menu.handPreview();
	}
}
