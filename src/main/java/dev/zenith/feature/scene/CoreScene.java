package dev.zenith.feature.scene;

import static dev.zenith.feature.scene.SceneFx.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2f;
import java.util.Locale;

/**
 * The Frozen Core and Warden Core scenes, rebuilt beat for beat from recordings of them.
 *
 * Both are laid out on a 640 by 360 stage, the size the recordings were made at, centered on the screen and scaled
 * with its height; only the dim and the border follow the real screen edges. As in the other scenes, everything is a
 * function of the time since the drop.
 */
final class CoreScene {
	private CoreScene() {
	}

	static final int FROZEN_LENGTH = 5_300, WARDEN_LENGTH = 5_450;

	private static Identifier tex(String name) {
		return Identifier.fromNamespaceAndPath("zenith", "textures/gui/drop/" + name + ".png");
	}

	private static final Identifier GLOW = tex("glow"), RAYS = tex("rays"), VIGNETTE = tex("vignette"), TRI = tex("tri"),
			DISC = tex("disc"), RING = tex("ring_thin"), FROST = tex("frost"), FLAKE = tex("flake");

	/** The stage's place on the screen. */
	private record Stage(int width, int height, float u) {
		float x(float sx) {
			return width / 2f + (sx - 320) * u;
		}

		float y(float sy) {
			return sy * u;
		}
	}

	static void draw(GuiGraphicsExtractor g, Font font, boolean frozen, String heading, String item, ItemStack stack,
	                 long since, int width, int height) {
		Stage st = new Stage(width, height, height / 360f);
		float t = since;
		if (frozen) frozen(g, font, st, t, heading, item, stack);
		else warden(g, font, st, t, heading, item, stack);
	}

	// ---------------------------------------------------------------- Frozen Core

	/** When each piece of armor lands on the ring; its slot at the top lights a moment later. */
	private static final int[] LAND = {560, 960, 1_330, 1_640};
	private static final int SHATTER = 2_960;

	private static void frozen(GuiGraphicsExtractor g, Font font, Stage st, float t, String heading, String item, ItemStack stack) {
		float out = 1f - seg(t, 4_900, 5_250), in = outCubic(t / 450f) * out;
		dim(g, st, 0x04102A, .46f * in + .2f * seg(t, SHATTER, SHATTER + 150) * out, 0x000614, .95f * in);
		push(g, st);
		if (t < SHATTER) {
			platform(g, t);
			// The pillar of light the pieces come down.
			float beam = seg(t, 850, 1_000) * (1 - seg(t, 2_300, 2_600));
			if (beam > 0) {
				sprite(g, GLOW, 64, 64, 320, 150, 14, 250, 0, alpha(0xBFEFFF, .55f * beam));
				fill(g, 319.5f, 60, 1, 180, alpha(0xD8F6FF, .25f * beam));
			}
			sparks(g, t);
			if (t > 2_380) sprite(g, GLOW, 64, 64, 320, 157, 14, 14, 0, alpha(0xFFFFFF, seg(t, 2_380, 2_500)));
		}
		pop(g);

		// Frost closing in from the edges, and the shaft of light across it.
		float frost = seg(t, 1_950, 2_450) * (1 - seg(t, SHATTER - 60, SHATTER));
		if (frost > 0) frost(g, st, frost);
		if (t > 2_050 && t < SHATTER) {
			push(g, st);
			float sweep = Mth.sin(seg(t, 2_050, 2_800) * Mth.PI);
			sprite(g, GLOW, 64, 64, 250, 110, 70, 520, -.62f, alpha(0xE8FBFF, .17f * sweep));
			pop(g);
		}
		if (t >= 2_380 && t < SHATTER) cracks(g, st, t);

		push(g, st);
		if (t >= SHATTER) {
			sprite(g, RAYS, 512, 512, 320, 162, 330, 330, t / 9_000f, alpha(0x9FD8FF, .38f * out * seg(t, SHATTER, SHATTER + 200)));
			sprite(g, GLOW, 64, 64, 320, 165, 190, 190, 0, alpha(0xDCF4FF, (.75f - .55f * seg(t, 3_000, 3_450)) * out));
			dottedRing(g, t, 320, 249, 119, 24, alpha(0x8FE6FF, .8f * out * seg(t, 3_100, 3_350)));
			motes(g, t, 3_000, 70, alpha(0xD6F4FF, out));
			flakes(g, t, out);
		}
		pop(g);
		if (t >= SHATTER - 80) shards(g, st, t, out);

		// The core: it comes through as the ice breaks, spinning down to its size.
		if (t >= SHATTER - 20 && !stack.isEmpty()) {
			float k = seg(t, SHATTER - 20, SHATTER + 420);
			float size = st.height * (.25f - .07f * outCubic(k)) * (1f - .06f * seg(t, 4_800, 5_250));
			float spin = (1 - outCubic(seg(t, SHATTER - 40, SHATTER + 500))) * Mth.TWO_PI * 1.5f;
			g.nextStratum();
			SceneItem.draw(g, stack, st.x(320), st.y(162 + Mth.sin(t / 420f) * 2), size, spin + Mth.sin(t / 900f) * .1f, 0, 0);
			float white = seg(t, SHATTER - 20, SHATTER) * (1 - seg(t, SHATTER, SHATTER + 90));
			if (white > 0) {
				g.nextStratum();
				g.fill(0, 0, st.width, st.height, alpha(0xE4F6FF, .5f * white));
			}
		}

		slots(g, st, t);
		border(g, st, t, 0x8FEAFF, .75f * in, true);
		push(g, st);
		title(g, font, t, 3_180, item, heading, playerName(), 0xF2FBFF, 0x8FE6FF, out);
		pop(g);
	}

	/** The ring the armor lands on: two ellipses with spokes, filling with light as pieces arrive. */
	private static void platform(GuiGraphicsExtractor g, float t) {
		float a = seg(t, 0, 420), grow = .65f + .35f * outCubic(t / 420f);
		float lit = 0;
		for (int at : LAND) lit += .25f * seg(t, at, at + 200);
		float cx = 320, cy = 249, rx = 189 * grow, ry = 57 * grow, ix = 118 * grow, iy = 35 * grow;
		g.nextStratum();
		sprite(g, GLOW, 64, 64, cx, cy, rx * 2.3f, ry * 2.6f, 0, alpha(0x2FA8D8, (.12f + .28f * lit) * a));
		sprite(g, DISC, 256, 256, cx, cy, rx * 2, ry * 2, 0, alpha(0x4FB8E0, (.1f + .22f * lit) * a));
		sprite(g, DISC, 256, 256, cx, cy, ix * 2, iy * 2, 0, alpha(0x9BE4FF, (.16f + .42f * lit) * a));
		g.nextStratum();
		sprite(g, RING, 512, 512, cx, cy, rx * 2.05f, ry * 2.05f, 0, alpha(0xCDF3FF, (.4f + .5f * lit) * a));
		sprite(g, RING, 512, 512, cx, cy, ix * 2.05f, iy * 2.05f, 0, alpha(0xCDF3FF, (.3f + .5f * lit) * a));
		float spokes = seg(t, 250, 550);
		g.nextStratum();
		for (int i = 0; i < 12; i++) {
			float an = i / 12f * Mth.TWO_PI + .26f + t / 9_000f, c = Mth.cos(an), s = Mth.sin(an);
			line(g, cx + c * ix, cy + s * iy, cx + c * rx * 1.07f, cy + s * ry * 1.1f, .7f, alpha(0xD6F6FF, .55f * spokes));
			diamond(g, cx + c * rx, cy + s * ry, 2.6f, alpha(0xEFFFFF, spokes));
		}
		for (int i = 0; i < 4; i++) diamond(g, cx + (i % 2 == 0 ? -54 : 54), cy + (i < 2 ? -12 : 13), 2.6f, alpha(0x9FF0FF, seg(t, 900, 1_200)));
		// The first arcs, drawing themselves before the rings are whole.
		float draw = 1 - seg(t, 200, 500);
		if (draw > 0) {
			arc(g, cx, cy, 150, 45, -1.6f, -1.6f + outCubic(t / 300f) * 3.6f, alpha(0xCDF3FF, .5f * draw));
			arc(g, cx, cy, 205, 62, 1.2f, 1.2f + outCubic(t / 320f) * 3.2f, alpha(0xCDF3FF, .35f * draw));
		}
		pieces(g, t);
	}

	/** The Wise Dragon helmet's skull, as SkyBlock gives it. */
	private static final String WISE_SKULL = "ewogICJ0aW1lc3RhbXAiIDogMTcwODQ4MDQzMDY1NywKICAicHJvZmlsZUlkIiA6ICJmZjQ3NzI5YmQwZDI0YWYwOThiMTFjMGE3ZTFiMGVlZiIsCiAgInByb2ZpbGVOYW1lIiA6ICJtYXRzY2FuIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzU3OTdjNzdjY2VlM2MwNGMzZGVlZDc3MDU5NWVhODNlYTFlODRjOWE0NjI5Yjc1M2FmNWQzNTFjMGNjMTFhNzQiLAogICAgICAibWV0YWRhdGEiIDogewogICAgICAgICJtb2RlbCIgOiAic2xpbSIKICAgICAgfQogICAgfQogIH0KfQ==";

	/** The Wise Dragon armor: its skull, then leather armor dyed its teal. */
	private static ItemStack piece(int i) {
		if (i == 0) {
			ItemStack head = new ItemStack(Items.PLAYER_HEAD);
			dev.zenith.profile.ProfileItems.skin(head, WISE_SKULL);
			return head;
		}
		ItemStack armor = new ItemStack(switch (i) {
			case 1 -> Items.LEATHER_CHESTPLATE;
			case 2 -> Items.LEATHER_LEGGINGS;
			default -> Items.LEATHER_BOOTS;
		});
		armor.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x29F0E9));
		return armor;
	}

	/** Each piece drops from above, flashes as it lands and sinks into the light. */
	private static void pieces(GuiGraphicsExtractor g, float t) {
		float[] size = {128, 101, 88, 98};
		for (int i = 0; i < 4; i++) {
			float fall = seg(t, LAND[i] - 260, LAND[i]), gone = seg(t, LAND[i] + 300, LAND[i] + 400);
			if (fall <= 0 || gone >= 1) continue;
			float y = Mth.lerp(fall * fall, -10, 211) + gone * 18;
			float spin = (1 - outCubic(fall)) * .5f;
			g.nextStratum();
			sprite(g, GLOW, 64, 64, 320, y, size[i] * 1.5f, size[i] * 1.5f, 0, alpha(0xBDEFFF, .35f * (1 - gone)));
			g.nextStratum();
			item(g, piece(i), 320, y, size[i] * (1 - .6f * gone), spin);
			float flash = seg(t, LAND[i] + 180, LAND[i] + 230) * (1 - seg(t, LAND[i] + 230, LAND[i] + 360));
			if (flash > 0) {
				g.nextStratum();
				sprite(g, GLOW, 64, 64, 320, y, 80, 80, 0, alpha(0xFFFFFF, .9f * flash));
				line(g, 302, y + 26, 338, y - 26, .8f, alpha(0xFFFFFF, flash));
				line(g, 288, y - 6, 352, y + 6, .8f, alpha(0xFFFFFF, .7f * flash));
			}
		}
	}

	private static void sparks(GuiGraphicsExtractor g, float t) {
		float a = seg(t, 900, 1_050) * (1 - seg(t, 2_450, 2_800));
		if (a <= 0) return;
		g.nextStratum();
		for (int i = 0; i < 44; i++) {
			if (i % 24 == 0) g.nextStratum();
			float an = rnd(i, 1) * Mth.TWO_PI + t / (420f + rnd(i, 2) * 500f);
			float d = .35f + .65f * rnd(i, 3), x = 320 + Mth.cos(an) * 82 * d, y = 226 + Mth.sin(an) * 30 * d - rnd(i, 4) * 14;
			line(g, x, y, x - Mth.sin(an) * 5, y + Mth.cos(an) * 2, 1f, alpha(0xE9FBFF, a * (.5f + .5f * Mth.sin(t / 90f + i))));
		}
	}

	/** The four boxes across the top, one per piece, turning to pale ice as each is taken in. */
	private static void slots(GuiGraphicsExtractor g, Stage st, float t) {
		float a = 1 - seg(t, SHATTER - 100, SHATTER);
		if (a <= 0) return;
		push(g, st);
		for (int i = 0; i < 4; i++) {
			float cx = 248 + i * 48, cy = 32;
			float lit = seg(t, LAND[i] + 340, LAND[i] + 440);
			g.nextStratum();
			if (lit > 0) sprite(g, GLOW, 64, 64, cx, cy, 60, 60, 0, alpha(0xBDEFFF, .5f * lit * (1 - .5f * seg(t, LAND[i] + 450, LAND[i] + 900))));
			fill(g, cx - 19, cy - 19, 38, 38, alpha(0x061828, .7f * a));
			outline(g, cx - 19, cy - 19, 38, 38, alpha(0x1E5670, .8f * a));
			g.nextStratum();
			item(g, piece(i), cx, cy, 20, 0);
			if (lit > 0) {
				g.nextStratum();
				fill(g, cx - 19, cy - 19, 38, 38, alpha(0xCDEEFF, .72f * lit * a));
				outline(g, cx - 19, cy - 19, 38, 38, alpha(0xFFFFFF, .9f * lit * a));
			}
		}
		pop(g);
	}

	private static void frost(GuiGraphicsExtractor g, Stage st, float grow) {
		g.nextStratum();
		float u = st.u;
		int w = st.width, h = st.height;
		// A pale wash along each edge, then ferns of ice growing inward from it.
		for (int i = 0; i < 8; i++) {
			int d = Math.round((i + 1) * 6 * u * grow), c = alpha(0xDDF2FF, .055f * grow);
			g.fill(0, 0, w, d, c);
			g.fill(0, h - d, w, h, c);
			g.fill(0, d, d, h - d, c);
			g.fill(w - d, d, w, h - d, c);
		}
		int across = Math.max(8, Math.round(w / (44 * u))), down = 8, n = 0;
		for (int i = 0; i <= across; i++) {
			for (int top = 0; top < 2; top++, n++) {
				if (n % 12 == 0) g.nextStratum();
				float x = i * w / (float) across + (rnd(n, 11) - .5f) * 30 * u;
				fern(g, x, top == 0 ? 0 : h, (top == 0 ? Mth.PI : 0) + (rnd(n, 12) - .5f) * 1.1f, (44 + rnd(n, 13) * 52) * u * grow, grow);
			}
		}
		for (int i = 1; i < down; i++) {
			for (int left = 0; left < 2; left++, n++) {
				if (n % 12 == 0) g.nextStratum();
				float y = i * h / (float) down + (rnd(n, 11) - .5f) * 30 * u;
				fern(g, left == 0 ? 0 : w, y, (left == 0 ? Mth.HALF_PI : -Mth.HALF_PI) + (rnd(n, 12) - .5f) * 1.1f, (48 + rnd(n, 13) * 60) * u * grow, grow);
			}
		}
	}

	/** One frost fern with its root at (x, y), pointing the way {@code rot} turns "up". */
	private static void fern(GuiGraphicsExtractor g, float x, float y, float rot, float length, float a) {
		if (length < 1) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.rotate(rot);
		pose.scale(length / 256f, length / 256f);
		blit(g, FROST, -128, -256, 256, 256, 256, 256, alpha(0xEAF8FF, .7f * a));
		pose.popMatrix();
	}

	// The ice over the screen: a jittered grid cut into triangles, shared by the cracks and the shards.
	private static final int COLS = 9, ROWS = 6;

	private static float nodeX(Stage st, int i, int j) {
		float cell = st.width / (float) (COLS - 1);
		return i * cell + (i == 0 || i == COLS - 1 ? 0 : (rnd(i * 31 + j, 21) - .5f) * cell * .7f);
	}

	private static float nodeY(Stage st, int i, int j) {
		float cell = st.height / (float) (ROWS - 1);
		return j * cell + (j == 0 || j == ROWS - 1 ? 0 : (rnd(i * 31 + j, 22) - .5f) * cell * .7f);
	}

	private static void cracks(GuiGraphicsExtractor g, Stage st, float t) {
		float cx = st.x(320), cy = st.y(157);
		float reach = outCubic(seg(t, 2_380, 2_860)) * (float) Math.hypot(st.width, st.height) * .62f;
		int n = 0;
		g.nextStratum();
		for (int i = 0; i < COLS; i++) {
			for (int j = 0; j < ROWS; j++) {
				int[][] to = {{i + 1, j}, {i, j + 1}, (i + j) % 2 == 0 ? new int[]{i + 1, j + 1} : new int[]{i + 1, j - 1}};
				for (int[] e : to) {
					if (e[0] >= COLS || e[1] >= ROWS || e[1] < 0) continue;
					float ax = nodeX(st, i, j), ay = nodeY(st, i, j), bx = nodeX(st, e[0], e[1]), by = nodeY(st, e[0], e[1]);
					float da = (float) Math.hypot(ax - cx, ay - cy), db = (float) Math.hypot(bx - cx, by - cy);
					if (db < da) {
						float x = ax, y = ay, d = da;
						ax = bx;
						ay = by;
						da = db;
						bx = x;
						by = y;
						db = d;
					}
					float k = seg(reach, da, Math.max(db, da + 1));
					if (k <= 0) continue;
					if (n++ % 24 == 0) g.nextStratum();
					line(g, ax, ay, Mth.lerp(k, ax, bx), Mth.lerp(k, ay, by), Math.max(.6f, .55f * st.u), alpha(0xE4F8FF, .85f));
				}
			}
		}
	}

	/** The panes: they fill in as the screen freezes over, then fly apart from the middle. */
	private static void shards(GuiGraphicsExtractor g, Stage st, float t, float out) {
		float solid = seg(t, SHATTER - 80, SHATTER), fly = seg(t, SHATTER, SHATTER + 560);
		if (fly >= 1) return;
		float cx = st.x(320), cy = st.y(162), o = fly * (2 - fly);
		int n = 0;
		g.nextStratum();
		for (int i = 0; i < COLS - 1; i++) {
			for (int j = 0; j < ROWS - 1; j++) {
				int[][] quad = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
				int[][] tris = (i + j) % 2 == 0 ? new int[][]{{0, 1, 2}, {0, 2, 3}} : new int[][]{{0, 1, 3}, {1, 2, 3}};
				for (int[] tr : tris) {
					n++;
					float[] x = new float[3], y = new float[3];
					for (int k = 0; k < 3; k++) {
						x[k] = nodeX(st, quad[tr[k]][0], quad[tr[k]][1]);
						y[k] = nodeY(st, quad[tr[k]][0], quad[tr[k]][1]);
					}
					float mx = (x[0] + x[1] + x[2]) / 3, my = (y[0] + y[1] + y[2]) / 3;
					float push = o * (.35f + rnd(n, 23) * .85f), turn = o * (rnd(n, 24) - .5f) * 2.6f, shrink = 1 - .55f * o;
					float px = mx + (mx - cx) * push, py = my + (my - cy) * push + o * o * 30 * st.u;
					float c = Mth.cos(turn) * shrink, s = Mth.sin(turn) * shrink;
					for (int k = 0; k < 3; k++) {
						float dx = x[k] - mx, dy = y[k] - my;
						x[k] = px + dx * c - dy * s;
						y[k] = py + dx * s + dy * c;
					}
					if (n % 16 == 0) g.nextStratum();
					float a = solid * (1 - fly * fly) * (.2f + rnd(n, 25) * .35f) * out;
					triangle(g, x[0], y[0], x[1], y[1], x[2], y[2], alpha(0xD6F0FF, a));
				}
			}
		}
	}

	private static void flakes(GuiGraphicsExtractor g, float t, float out) {
		g.nextStratum();
		for (int i = 0; i < 26; i++) {
			if (i % 12 == 0) g.nextStratum();
			float life = seg(t, 3_300 + rnd(i, 31) * 350, 3_900 + rnd(i, 32) * 500);
			if (life <= 0 || life >= 1) continue;
			float an = rnd(i, 33) * Mth.TWO_PI, d = 70 + rnd(i, 34) * 90 + life * 45;
			float size = 5 + rnd(i, 35) * 6;
			sprite(g, FLAKE, 64, 64, 320 + Mth.cos(an) * d * 1.15f, 170 + Mth.sin(an) * d * .8f, size, size, life * 2, alpha(0xAFE4FF, .8f * Mth.sin(life * Mth.PI) * out));
		}
	}

	// ---------------------------------------------------------------- Warden Core

	/** When each warning level starts. */
	private static final int[] LEVEL = {330, 1_130, 1_730, 2_180};
	private static final int COLLAPSE = 3_080, BURST = 3_430;
	private static final int TEAL = 0x3CE8EC, RED = 0xFF3E3A, BONE = 0xE9E3CB, SCULK = 0x14606A;

	private static void warden(GuiGraphicsExtractor g, Font font, Stage st, float t, String heading, String item, ItemStack stack) {
		float out = 1f - seg(t, 5_050, 5_420), in = outCubic(t / 600f) * out;
		float black = seg(t, 1_600, 2_500) * (1 - seg(t, BURST, BURST + 250));
		float collapse = seg(t, COLLAPSE - 120, COLLAPSE) * (1 - seg(t, BURST, BURST + 80));
		dim(g, st, 0x01050C, (.72f + .2f * black) * in, 0x000204, .97f * in);
		if (collapse > 0) g.fill(0, 0, st.width, st.height, alpha(0x000000, .93f * collapse));

		int level = 0;
		for (int i = 0; i < 4; i++) if (t >= LEVEL[i]) level = i + 1;

		push(g, st);
		if (t < COLLAPSE) {
			shriekRings(g, t, level);
			specks(g, t);
			debris(g, t);
			sprite(g, GLOW, 64, 64, 320, 232, 150, 120, 0, alpha(0x1FD8D0, .22f * (.4f + pulse(t, level)) * seg(t, 0, 300)));
		}
		pop(g);

		// The shrieker rises, then is swallowed.
		float shrink = seg(t, 2_750, COLLAPSE);
		if (t < COLLAPSE - 40) {
			float rise = outCubic(t / 420f);
			float size = st.height * (.155f + .12f * rise) * (1f - .45f * shrink * shrink);
			float jolt = level == 4 ? Mth.sin(t / 17f) * 1.2f : 0;
			g.nextStratum();
			SceneItem.draw(g, new ItemStack(Items.SCULK_SHRIEKER), st.x(320 + jolt), st.y(262 - 30 * rise + 30 * shrink), size,
					Mth.sin(t / 900f) * .12f, .1f, 0);
		}

		push(g, st);
		if (t >= COLLAPSE && t < BURST) {
			float k = seg(t, COLLAPSE, BURST);
			g.nextStratum();
			sprite(g, GLOW, 64, 64, 320, 221, 8 + 90 * k * k * k, 8 + 90 * k * k * k, 0, alpha(TEAL, .9f));
			sprite(g, GLOW, 64, 64, 320, 221, 5 + 26 * k * k, 5 + 26 * k * k, 0, alpha(0xFFFFFF, 1f));
			for (int i = 0; i < 22; i++) {
				float an = rnd(i, 41) * Mth.TWO_PI, d = (30 + rnd(i, 42) * 170) * (1 - k);
				fill(g, 320 + Mth.cos(an) * d, 221 + Mth.sin(an) * d, 1.2f, 1.2f, alpha(0xC8FFFF, .8f));
			}
		}
		if (t >= BURST) {
			g.nextStratum();
			sprite(g, RAYS, 512, 512, 320, 157, 300, 300, -t / 9_000f, alpha(TEAL, .34f * out));
			sprite(g, GLOW, 64, 64, 320, 157, 170, 170, 0, alpha(0x57F0F0, (.8f - .55f * seg(t, BURST, BURST + 600)) * out));
			speedLines(g, t);
			float ring = seg(t, 3_800, 4_450);
			if (ring > 0 && ring < 1) {
				for (int i = 0; i < 30; i++) {
					float an = i / 30f * Mth.TWO_PI, d = 40 + 170 * outCubic(ring);
					sprite(g, GLOW, 64, 64, 320 + Mth.cos(an) * d, 165 + Mth.sin(an) * d, 7, 7, 0, alpha(0x9CFFFF, (1 - ring) * out));
				}
			}
			cubes(g, t, out, false);
			motes(g, t, 4_200, 24, alpha(0xB8FFFF, out));
		}
		pop(g);

		// The core flies out of the burst, spinning, and settles.
		if (t >= BURST && !stack.isEmpty()) {
			float grow = seg(t, BURST, BURST + 190), settle = seg(t, 3_650, 4_500);
			float size = st.height * (.06f + .36f * outBack(grow) - .165f * outCubic(settle));
			float spin = (1 - outCubic(seg(t, BURST, 4_550))) * Mth.TWO_PI * 2f;
			g.nextStratum();
			SceneItem.draw(g, stack, st.x(320), st.y(156 + Mth.sin(t / 500f) * 2), size, spin + Mth.sin(t / 1_100f) * .08f, .08f, 0);
		}
		push(g, st);
		if (t >= BURST) cubes(g, t, out, true);
		pop(g);

		if (t >= BURST && t < BURST + 180) {
			float k = 1 - (t - BURST) / 180f;
			g.nextStratum();
			g.fill(0, 0, st.width, st.height, alpha(0x9FF6F6, .5f * k));
		}

		boolean alarm = level == 4 && t < BURST;
		border(g, st, t, alarm ? RED : 0x45D9DE, (alarm ? .6f : .7f) * in * seg(t, 250, 500), false);
		push(g, st);
		if (level > 0 && t < COLLAPSE) warning(g, font, t, level);
		title(g, font, t, 3_700, item, heading, playerName() + " · Warden", 0x8DFCFF, TEAL, out);
		pop(g);
	}

	/** A kick at the start of each warning level, dying away. */
	private static float pulse(float t, int level) {
		if (level == 0) return 0;
		return (float) Math.exp(-(t - LEVEL[level - 1]) / 220f);
	}

	private static void warning(GuiGraphicsExtractor g, Font font, float t, int level) {
		boolean red = level == 4 && !(t < 2_330 || t > 2_720 && t < 2_880);
		int c = level == 4 ? (red ? RED : 0xFFFFFF) : TEAL;
		g.nextStratum();
		centered(g, font, "WARNING", 320, 33, 2f * (1 + .22f * pulse(t, level) * (level > 1 ? 1 : 0)), alpha(c, seg(t, LEVEL[0], LEVEL[0] + 80)));
		for (int i = 0; i < 4; i++) {
			float x = 245 + i * 39;
			boolean on = i < level;
			int bar = i == 3 ? RED : TEAL;
			if (on && i == level - 1) sprite(g, GLOW, 64, 64, x + 16.5f, 60, 44, 16, 0, alpha(bar, .7f * pulse(t, level)));
			fill(g, x, 57, 33, 6, on ? alpha(bar, 1f) : alpha(0x14505A, .45f));
		}
		g.nextStratum();
		centered(g, font, "LEVEL " + level + " / 4", 320, 67, 1f, alpha(c, 1f));
	}

	/** The shriek: flat rings leaving the shrieker's mouth and widening as they climb, more of them each level. */
	private static void shriekRings(GuiGraphicsExtractor g, float t, int level) {
		int n = 0;
		for (int l = 0; l < level; l++) {
			int count = new int[]{3, 5, 6, 9}[l];
			for (int i = 0; i < count; i++) {
				float k = seg(t, LEVEL[l] + i * 68, LEVEL[l] + i * 68 + 700);
				if (k <= 0 || k >= 1) continue;
				if (n++ % 6 == 0) g.nextStratum();
				float rx = 30 + 72 * k, y = 205 - 150 * k;
				int c = l == 3 && i % 3 == 1 ? RED : 0x35C9D0;
				float a = seg(k, 0, .12f) * (1 - seg(k, .55f, 1));
				sprite(g, RING, 512, 512, 320, y, rx * 2.05f, rx * .5f, 0, alpha(c, .9f * a));
			}
		}
	}

	private static void specks(GuiGraphicsExtractor g, float t) {
		g.nextStratum();
		for (int i = 0; i < 60; i++) {
			if (i % 24 == 0) g.nextStratum();
			float start = 300 + rnd(i, 51) * 2_300, life = seg(t, start, start + 700 + rnd(i, 52) * 600);
			if (life <= 0 || life >= 1) continue;
			float x = 320 + (rnd(i, 53) - .5f) * 260, y = 190 - rnd(i, 54) * 150 - life * 18;
			sprite(g, GLOW, 64, 64, x, y, 5.5f, 5.5f, 0, alpha(0x7FF6F6, Mth.sin(life * Mth.PI)));
		}
	}

	/** Bits of sculk and faint streaks rising from the floor as it all gives way. */
	private static void debris(GuiGraphicsExtractor g, float t) {
		float a = seg(t, 2_700, 2_850);
		if (a <= 0) return;
		g.nextStratum();
		for (int i = 0; i < 7; i++) {
			float x = 25 + i * 100 + rnd(i, 61) * 30, len = 30 + rnd(i, 62) * 50 * seg(t, 2_750, 3_050);
			sprite(g, GLOW, 64, 64, x, 360 - len / 2, 7, len * 1.6f, 0, alpha(0x1FB8B8, .5f * a));
		}
		g.nextStratum();
		for (int i = 0; i < 40; i++) {
			if (i % 24 == 0) g.nextStratum();
			float x = rnd(i, 63) * 640, y = 370 - (t - 2_700) * (.06f + rnd(i, 64) * .3f);
			float s = 2 + rnd(i, 65) * 3;
			fill(g, x, y, s, s, alpha(SCULK, .85f * a));
		}
		sprite(g, GLOW, 64, 64, 320, 360, 420, 90, 0, alpha(0x14A8A8, .4f * a));
	}

	private static void speedLines(GuiGraphicsExtractor g, float t) {
		float k = seg(t, BURST, BURST + 420);
		if (k >= 1) return;
		g.nextStratum();
		for (int i = 0; i < 44; i++) {
			if (i % 16 == 0) g.nextStratum();
			float an = rnd(i, 71) * Mth.TWO_PI, c = Mth.cos(an), s = Mth.sin(an);
			float from = 30 + 330 * outCubic(k) * (.4f + rnd(i, 72)), len = (60 + rnd(i, 73) * 110) * (1 - k * .5f);
			line(g, 320 + c * from, 157 + s * from, 320 + c * (from + len), 157 + s * (from + len), .9f, alpha(i % 3 == 0 ? 0xFFFFFF : 0x8FF4F4, (1 - k) * .9f));
		}
	}

	/** The broken shrieker: cubes of bone and sculk thrown out from behind the core, falling as they fade. */
	private static void cubes(GuiGraphicsExtractor g, float t, float out, boolean near) {
		float life = seg(t, BURST, 4_750);
		if (life >= 1) return;
		float o = outCubic(seg(t, BURST, BURST + 900));
		g.nextStratum();
		for (int i = 0; i < 54; i++) {
			if ((i % 3 == 0) != near) continue;
			if (i % 18 < 3) g.nextStratum();
			float an = rnd(i, 81) * Mth.TWO_PI, d = 28 + o * (40 + rnd(i, 82) * 230);
			float x = 320 + Mth.cos(an) * d, y = 160 + Mth.sin(an) * d * .72f + life * life * (60 + rnd(i, 83) * 110);
			float size = 8 + rnd(i, 84) * 17, turn = rnd(i, 85) * 3 + t / 260f * (rnd(i, 86) - .5f) * (1 - .6f * life);
			int kind = i % 5;
			int base = kind < 3 ? BONE : kind == 3 ? TEAL : SCULK;
			float a = (1 - seg(life, .45f, 1)) * out;
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(x, y);
			pose.rotate(turn);
			pose.scale(size / 2, size / 2);
			// Four faces' worth of pixels, so each cube reads as a textured block.
			g.fill(-1, -1, 0, 0, alpha(shade(base, 1.05f), a));
			g.fill(0, -1, 1, 0, alpha(shade(base, .86f), a));
			g.fill(-1, 0, 0, 1, alpha(shade(kind == 4 ? TEAL : base, .72f), a));
			g.fill(0, 0, 1, 1, alpha(shade(base, .95f), a));
			pose.popMatrix();
		}
	}

	// ---------------------------------------------------------------- shared

	/** The world dimmed, darker toward the edges. */
	private static void dim(GuiGraphicsExtractor g, Stage st, int veil, float veilAlpha, int edge, float edgeAlpha) {
		g.nextStratum();
		g.fill(0, 0, st.width, st.height, alpha(veil, veilAlpha));
		sprite(g, VIGNETTE, 256, 160, st.width / 2f, st.height / 2f, st.width, st.height, 0, alpha(edge, edgeAlpha));
	}

	/**
	 * The thin line just inside the screen's edge with a light running round it: a diamond at the middle of each side
	 * for the frozen scene, a row of dots for the warden's.
	 */
	private static void border(GuiGraphicsExtractor g, Stage st, float t, int color, float a, boolean diamonds) {
		if (a <= 0) return;
		int w = st.width, h = st.height;
		float u = st.u;
		g.nextStratum();
		fill(g, 2, 1.5f, w - 4, u * .5f, alpha(color, .8f * a));
		fill(g, 2, h - 2.5f, w - 4, u * .5f, alpha(color, .8f * a));
		fill(g, 1.5f, 2, u * .5f, h - 4, alpha(color, .8f * a));
		fill(g, w - 2.5f, 2, u * .5f, h - 4, alpha(color, .8f * a));
		g.nextStratum();
		float around = 2f * (w + h);
		if (diamonds) {
			float s = (3 + 2 * seg(t, 1_400, 2_000)) * u;
			diamond(g, w / 2f, 2, s, alpha(0xE8FCFF, a));
			diamond(g, w / 2f, h - 2, s, alpha(0xE8FCFF, a));
			diamond(g, 2, h / 2f, s, alpha(0xE8FCFF, a));
			diamond(g, w - 2, h / 2f, s, alpha(0xE8FCFF, a));
		} else {
			float gap = 85 * u;
			int dots = Math.round(around / gap);
			for (int i = 0; i < dots; i++) {
				if (i % 8 == 0) g.nextStratum();
				float[] p = onEdge((i * around / dots + t * .03f * u) % around, w - 4, h - 4);
				sprite(g, GLOW, 64, 64, p[0] + 2, p[1] + 2, 7 * u, 7 * u, 0, alpha(lerp(color, 0xFFFFFF, .5f), a * 1.3f));
			}
		}
		g.nextStratum();
		for (int i = 0; i < 7; i++) {
			float[] p = onEdge(((t * .55f * u) - i * 4 * u + around * 4) % around, w - 4, h - 4);
			float s = (6 - i * .6f) * u;
			sprite(g, GLOW, 64, 64, p[0] + 2, p[1] + 2, s, s, 0, alpha(0xFFFFFF, a * (1 - i / 8f)));
		}
	}

	/** The item's name rising in letter by letter, the tier between hairlines, then who got it. */
	private static void title(GuiGraphicsExtractor g, Font font, float t, int start, String item, String heading, String who, int color, int glow, float out) {
		if (t < start) return;
		String name = item.toUpperCase(Locale.ROOT);
		int total = -1;
		for (int i = 0; i < name.length(); i++) total += font.width(String.valueOf(name.charAt(i))) + 1;
		g.nextStratum();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(320, 269);
		pose.scale(2f, 2f);
		float x = -total / 2f;
		for (int i = 0; i < name.length(); i++) {
			String ch = String.valueOf(name.charAt(i));
			float k = outCubic(seg(t, start + i * 45, start + i * 45 + 220));
			if (k > 0) {
				int ix = Math.round(x), iy = Math.round((1 - k) * 4);
				int halo = alpha(glow, .3f * k * out);
				g.text(font, ch, ix - 1, iy, halo, false);
				g.text(font, ch, ix + 1, iy, halo, false);
				g.text(font, ch, ix, iy - 1, halo, false);
				g.text(font, ch, ix, iy + 1, halo, false);
				g.text(font, ch, ix, iy, alpha(color, k * out));
			}
			x += font.width(ch) + 1;
		}
		pose.popMatrix();

		float s = outCubic(seg(t, start + 350, start + 650)) * out;
		if (s > 0) {
			g.nextStratum();
			centered(g, font, heading, 320, 293, .8f, alpha(glow, s));
			float half = font.width(heading) * .4f + 6;
			for (int i = 0; i < 10; i++) {
				float a = s * (1 - i / 10f);
				fill(g, 320 - half - i * 2 - 2, 296, 2, .7f, alpha(glow, a));
				fill(g, 320 + half + i * 2, 296, 2, .7f, alpha(glow, a));
			}
		}
		float w = seg(t, start + 700, start + 1_000) * out;
		if (w > 0) centered(g, font, who, 320, 306, .6f, alpha(0x9FB8C4, w));
	}

	private static String playerName() {
		var p = Minecraft.getInstance().player;
		return p == null ? "" : p.getName().getString();
	}

	private static void dottedRing(GuiGraphicsExtractor g, float t, float cx, float cy, float rx, float ry, int color) {
		if (color >>> 24 == 0) return;
		g.nextStratum();
		for (int i = 0; i < 40; i++) {
			if (i % 20 == 0) g.nextStratum();
			float an = i / 40f * Mth.TWO_PI + t / 1_700f;
			float s = 3 + 1.5f * Mth.sin(an);
			sprite(g, GLOW, 64, 64, cx + Mth.cos(an) * rx, cy + Mth.sin(an) * ry, s, s, 0, color);
		}
	}

	/** Small lights drifting about the middle. */
	private static void motes(GuiGraphicsExtractor g, float t, int from, int count, int color) {
		g.nextStratum();
		for (int i = 0; i < count; i++) {
			if (i % 24 == 0) g.nextStratum();
			float a = seg(t, from + rnd(i, 91) * 500, from + 700 + rnd(i, 91) * 500);
			if (a <= 0) continue;
			float x = 320 + (rnd(i, 92) - .5f) * 440, y = 170 + (rnd(i, 93) - .5f) * 270 - (t - from) * (.004f + rnd(i, 94) * .008f);
			float s = 1.6f + rnd(i, 95) * 2;
			sprite(g, GLOW, 64, 64, x, y, s, s, 0, alpha(color, (color >>> 24) / 255f * a * (.45f + .55f * Mth.sin(t / 260f + i))));
		}
	}

	private static void push(GuiGraphicsExtractor g, Stage st) {
		g.nextStratum();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(st.width / 2f - 320 * st.u, 0);
		pose.scale(st.u, st.u);
	}

	private static void pop(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
	}

	private static void centered(GuiGraphicsExtractor g, Font font, String s, float x, float y, float scale, int color) {
		if (color >>> 24 < 8) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		g.text(font, s, -font.width(s) / 2, 0, color);
		pose.popMatrix();
	}

	/** A flat item, {@code size} across, as the inventory draws it. */
	private static void item(GuiGraphicsExtractor g, ItemStack stack, float x, float y, float size, float rot) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		if (rot != 0) pose.rotate(rot);
		pose.scale(size / 16f, size / 16f);
		g.item(stack, -8, -8);
		pose.popMatrix();
	}

	private static void fill(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
		if (color >>> 24 == 0 || w <= 0 || h <= 0) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(w, h);
		g.fill(0, 0, 1, 1, color);
		pose.popMatrix();
	}

	private static void outline(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
		fill(g, x, y, w, 1, color);
		fill(g, x, y + h - 1, w, 1, color);
		fill(g, x, y + 1, 1, h - 2, color);
		fill(g, x + w - 1, y + 1, 1, h - 2, color);
	}

	private static void line(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float width, int color) {
		float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (color >>> 24 == 0 || len < .3f) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x0, y0);
		pose.rotate((float) Math.atan2(dy, dx));
		pose.translate(0, -width / 2);
		pose.scale(len, width);
		g.fill(0, 0, 1, 1, color);
		pose.popMatrix();
	}

	private static void arc(GuiGraphicsExtractor g, float cx, float cy, float rx, float ry, float from, float to, int color) {
		g.nextStratum();
		int n = 24;
		for (int i = 0; i < n; i++) {
			float a = Mth.lerp(i / (float) n, from, to), b = Mth.lerp((i + 1) / (float) n, from, to);
			line(g, cx + Mth.cos(a) * rx, cy + Mth.sin(a) * ry, cx + Mth.cos(b) * rx, cy + Mth.sin(b) * ry, .8f, color);
		}
	}

	private static void diamond(GuiGraphicsExtractor g, float x, float y, float size, int color) {
		if (color >>> 24 == 0) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(size * .75f, size);
		pose.rotate(Mth.HALF_PI / 2);
		pose.scale(.7071f, .7071f);
		g.fill(-1, -1, 1, 1, color);
		pose.popMatrix();
	}

	/** Any triangle, by shearing the right-triangle texture onto its three corners. */
	private static void triangle(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float x2, float y2, int color) {
		if (color >>> 24 == 0) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.mul(new Matrix3x2f((x1 - x0) / 128f, (y1 - y0) / 128f, (x2 - x0) / 128f, (y2 - y0) / 128f, x0, y0));
		blit(g, TRI, 0, 0, 128, 128, 128, 128, color);
		pose.popMatrix();
	}

	private static void sprite(GuiGraphicsExtractor g, Identifier tex, int tw, int th, float x, float y, float w, float h, float rot, int color) {
		if (color >>> 24 == 0 || w <= 0 || h <= 0) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		if (rot != 0) pose.rotate(rot);
		pose.scale(w / tw, h / th);
		blit(g, tex, -tw / 2, -th / 2, tw, th, tw, th, color);
		pose.popMatrix();
	}

	private static void blit(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int tw, int th, int color) {
		if (color >>> 24 == 0) return;
		g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, w, h, tw, th, tw, th, color);
	}

	private static int shade(int color, float k) {
		int r = Math.min(255, (int) (((color >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((color >> 8) & 0xFF) * k)),
				b = Math.min(255, (int) ((color & 0xFF) * k));
		return r << 16 | g << 8 | b;
	}

	private static float seg(float t, float a, float b) {
		return Mth.clamp((t - a) / (b - a), 0f, 1f);
	}

	/** A stable pseudo-random number per piece and purpose, so nothing is stored. */
	private static float rnd(int i, int salt) {
		int h = i * 0x9E3779B1 + salt * 0x85EBCA6B;
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		h ^= h >>> 12;
		h *= 0x297A2D39;
		h ^= h >>> 15;
		return (h & 0xFFFFFF) / (float) 0x1000000;
	}

	/** A point p pixels clockwise round a w by h rectangle from its top left corner. */
	private static float[] onEdge(float p, float w, float h) {
		if (p < w) return new float[]{p, 0};
		if ((p -= w) < h) return new float[]{w, p};
		if ((p -= h) < w) return new float[]{w - p, h};
		return new float[]{0, h - (p - w)};
	}
}
