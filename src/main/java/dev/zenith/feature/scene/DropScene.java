package dev.zenith.feature.scene;

import static dev.zenith.feature.scene.SceneFx.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import java.util.Locale;

/**
 * The scene a few special drops play: Necron's Handle, Phoenix, Golden Egg and Void Core.
 * Every other drop, Legendary and RNGesus included, keeps the plain pop-up. Fear briefly had
 * scenes on every Legendary and up, and asked for them back on these four alone, so the good
 * items stay special.
 *
 * These are the browser concept clips Fear picked, ported to the game. Two earlier in-game
 * passes laid effects over vanilla's item fly-up instead. They looked thin, and the
 * edge, built from hundreds of three-pixel strips a frame, dropped FPS badly. What the clips had
 * and those passes lacked: the world dims, the effects sit behind the item, and the item lands
 * on the beat. So the scene now draws the item itself (vanilla's fly-up is hidden for it, see
 * DropPopupPaceMixin), and everything is built from a few tinted textures in
 * textures/gui/drop, drawn by tools/drop_textures.py. A rune ring, the rays or a flame is one
 * quad, so a whole scene is a few hundred elements.
 *
 * Timing is a function of the time since the drop and nothing else. No particle keeps state,
 * so a scene cannot drift, leak, or depend on frame rate.
 */
final class DropScene {
    private DropScene() { }

    enum Kind { NECRON, PHOENIX, EGG, VOID, HEART, JUDGEMENT, FROZEN, WARDEN }

    /** main carries the scene, light is highlights and the title, deep is shadow and the vignette. */
    record Theme(Kind kind, int main, int light, int deep) { }

    static final int LENGTH = 3_600;

    /** How long a scene runs: the two core scenes are longer than the rest. */
    static int length(Theme th) {
        return th.kind == Kind.FROZEN ? CoreScene.FROZEN_LENGTH : th.kind == Kind.WARDEN ? CoreScene.WARDEN_LENGTH : LENGTH;
    }

    private static Identifier tex(String name) { return Identifier.fromNamespaceAndPath("zenith", "textures/gui/drop/" + name + ".png"); }
    private static final Identifier GLOW = tex("glow"), RING = tex("ring"), RAYS = tex("rays"), RUNE = tex("rune_ring"),
            VIGNETTE = tex("vignette"), LINE = tex("line_edge");

    static Theme pick(String item) {
        String name = item.toLowerCase(Locale.ROOT);
        if (name.contains("necron")) return new Theme(Kind.NECRON, 0xD8435A, 0xEFE6D2, 0x2A0F2E);
        if (name.contains("phoenix")) return new Theme(Kind.PHOENIX, 0xFF8A1E, 0xFFD86A, 0x3A0A04);
        if (name.contains("golden egg")) return new Theme(Kind.EGG, 0xFFC93D, 0xFFF3C4, 0x3A2804);
        if (name.contains("void core")) return new Theme(Kind.VOID, 0xA070FF, 0xE6DBFF, 0x12061F);
        if (name.contains("warden heart")) return new Theme(Kind.HEART, 0xB8242C, 0xFFD45A, 0x0A1207);
        if (name.contains("judgement core") || name.contains("judgment core")) return new Theme(Kind.JUDGEMENT, 0xB54CFF, 0xF6F2FF, 0x12041C);
        if (name.contains("frozen core")) return new Theme(Kind.FROZEN, 0x8FE6FF, 0xF2FBFF, 0x000614);
        if (name.contains("warden core")) return new Theme(Kind.WARDEN, 0x3CE8EC, 0x8DFCFF, 0x000204);
        return null;
    }

    static String heading(String tier) {
        return tier.isBlank() ? "DROP" : tier.toUpperCase(Locale.ROOT) + " DROP";
    }

    /** When the item lands in each scene: the beat everything else is timed around. */
    static int hit(Theme th) {
        return switch (th.kind) { case NECRON -> 1_250; case PHOENIX -> 1_300; case EGG -> 250; case VOID -> 1_200; case HEART -> 1_200; case JUDGEMENT -> 1_250; case FROZEN, WARDEN -> 0; };
    }

    // ---------------------------------------------------------------- the scene

    static void draw(GuiGraphicsExtractor g, Font font, Theme th, String heading, String item, ItemStack stack,
                     long now, long since, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (th.kind == Kind.FROZEN || th.kind == Kind.WARDEN) {
            CoreScene.draw(g, font, th.kind == Kind.FROZEN, heading, item, stack, since, width, height);
            return;
        }
        boolean flashes = !mc.options.hideLightningFlash().get();
        float t = since, out = 1f - seg(t, LENGTH - 600, LENGTH - 100);
        float cx = width / 2f, cy = height / 2f - height * .07f, r = Math.min(width, height) * .5f;
        int hit = hit(th);

        // 1. The world dims, so the light has something to be bright against.
        float dimIn = outCubic(t / (th.kind == Kind.VOID || th.kind == Kind.JUDGEMENT ? 1_000f : 500f)) * out;
        float veil = switch (th.kind) { case VOID -> .62f; case JUDGEMENT -> .58f; case HEART -> .55f; case NECRON -> .45f; case EGG -> .42f; default -> .32f; };
        g.nextStratum();
        g.fill(0, 0, width, height, alpha(th.kind == Kind.VOID || th.kind == Kind.JUDGEMENT ? 0x07020F : th.kind == Kind.HEART ? 0x030802 : 0x000000, veil * dimIn));
        sprite(g, VIGNETTE, 256, 160, cx, height / 2f, width, height, 0, alpha(th.deep, .92f * dimIn));

        // The landing shakes everything but the dim: 220 ms, dying away.
        float shake = (th.kind == Kind.NECRON || th.kind == Kind.HEART) && t > hit && t < hit + 220 ? (1f - (t - hit) / 220f) * 5f : 0f;
        // The Warden Heart's beats before it lands shake the screen a little too.
        if (th.kind == Kind.HEART && t < hit) shake = Math.max(shake, heartBeat(t, hit) * 2f);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(Mth.sin(t * .9f) * shake, Mth.cos(t * 1.3f) * shake);

        // 2. Behind the item.
        g.nextStratum();
        switch (th.kind) {
            case NECRON -> necronBack(g, th, t, hit, cx, cy, r, out);
            case PHOENIX -> phoenixBack(g, th, t, hit, cx, cy, r, out);
            case EGG -> eggBack(g, th, now, t, cx, cy, r, out);
            case VOID -> voidBack(g, th, t, hit, cx, cy, r, out);
            case HEART -> heartBack(g, th, t, hit, cx, cy, r, out, width, height);
            case JUDGEMENT -> judgementBack(g, th, t, hit, cx, cy, r, out);
            case FROZEN, WARDEN -> { }
        }

        // 3. The item, landing on the beat.
        if (stack != null && !stack.isEmpty() && t >= hit) itemLanding(g, th, stack, t, hit, cx, cy, r);

        // 4. In front of the item.
        g.nextStratum();
        switch (th.kind) {
            case NECRON -> necronFront(g, th, t, hit, cx, cy, r, out);
            case PHOENIX -> phoenixFront(g, th, t, hit, cx, cy, r, out, width, height);
            case EGG -> eggFront(g, th, now, t, cx, cy, r, out);
            case VOID -> voidFront(g, th, t, hit, cx, cy, r, out, width, height);
            case HEART -> heartFront(g, th, t, hit, cx, cy, r, out, width, height);
            case JUDGEMENT -> judgementFront(g, th, t, hit, cx, cy, r, out, width, height);
            case FROZEN, WARDEN -> { }
        }
        frame(g, th, t, width, height, out);
        title(g, font, th, heading, item, now, t, hit, cx, cy + r * .5f, width, out);
        pose.popMatrix();

        // 5. The hit itself: one short flash in the scene's light colour.
        if (flashes && t >= hit && t < hit + 160) {
            float k = 1f - (t - hit) / 160f;
            g.nextStratum();
            int flash = th.kind == Kind.NECRON ? 0xFFFFFF : th.kind == Kind.HEART ? 0xFFE2B0 : th.kind == Kind.JUDGEMENT ? 0xE7B8FF : th.light;
            g.fill(0, 0, width, height, alpha(flash, (th.kind == Kind.NECRON ? .8f : .6f) * k * k));
        }
    }

    // ---------------------------------------------------------------- the item

    private static void itemLanding(GuiGraphicsExtractor g, Theme th, ItemStack stack, float t, int hit, float cx, float cy, float r) {
        // Sized to sit inside the scene's rings the way the flat items did. The real models drew
        // larger than the flat ones at the same size, and the handle overran its box.
        float size = r * switch (th.kind) { case NECRON -> .36f; case PHOENIX -> .3f; case EGG -> .38f; case VOID -> .34f; case HEART -> .36f; case JUDGEMENT -> .36f; case FROZEN, WARDEN -> .36f; };
        float dx = 0;
        float k = (t - hit) / 420f, scale, rot = 0, y = cy, tilt = 0;
        switch (th.kind) {
            case NECRON -> { scale = .3f + .7f * outBack(k); rot = -.1f + Mth.sin(t / 700f) * .03f; }
            case PHOENIX, VOID -> {
                // The totem's landing: the item flies in from far off and comes at the camera,
                // overshooting a little before it settles. Both spin on the way in and land flat,
                // facing the camera; the pet lands face first.
                float in = seg(t, hit, hit + 700);
                scale = .08f + .92f * outBack(in);
                tilt = -.22f;
                y = cy - r * .18f * (1 - outCubic(in));
                if (th.kind == Kind.PHOENIX) y += Mth.sin(t / 380f) * 2f;
                else scale *= 1f + Mth.sin(t / 240f) * .03f;
            }
            case EGG -> {
                // Drops in, wobbles harder and harder, then cracks open (the gold burst) at 1.5 s.
                float drop = outBack((t - 250) / 600f), wob = seg(t, 900, 1_500);
                y = cy - r * 1.1f * (1 - drop);
                rot = Mth.sin(t / 45f) * .14f * wob * wob;
                scale = 1f + (t > 1_500 ? .14f * (1 - outCubic((t - 1_500) / 400f)) : 0);
            }
            case HEART -> {
                // Lands with the big beat, then keeps beating: a quick swell on every beat.
                scale = (.3f + .7f * outBack(k)) * (1f + .1f * heartBeat(t, hit));
                rot = Mth.sin(t / 900f) * .04f;
            }
            case JUDGEMENT -> {
                // Teleports in like an enderman: it blinks from spot to spot, closer each time, then holds still.
                float in = seg(t, hit, hit + 620);
                scale = .1f + .9f * outBack(in);
                int hop = (int) ((t - hit) / 110f);
                float wander = (1 - outCubic(in)) * r * .22f;
                if (in < 1) {
                    dx = (rnd(hop, 61) - .5f) * 2 * wander;
                    y = cy + (rnd(hop, 62) - .5f) * 2 * wander;
                }
                y += Mth.sin(t / 520f) * 1.5f;
                tilt = -.12f;
            }
            default -> throw new IllegalStateException();
        }
        if (scale <= 0) return;
        // The totem's pop-out spin: two turns about the upright axis that slow to a stop, on the
        // real 3D model (SceneItem), then a slow sway so it still reads as an object, not a
        // sticker. The egg spins once, when it cracks.
        float spinFrom = th.kind == Kind.EGG ? 1_500 : hit;
        float turns = th.kind == Kind.EGG ? 1 : 2;
        float spin = (1 - outCubic(seg(t, spinFrom, spinFrom + 950))) * turns * Mth.TWO_PI;
        float yaw = spin + Mth.sin(t / 1_400f) * (th.kind == Kind.VOID || th.kind == Kind.PHOENIX || th.kind == Kind.JUDGEMENT ? .1f : .45f), pitch = .22f + tilt + Mth.sin(t / 1_900f) * .05f;
        g.nextStratum();
        if (th.kind == Kind.JUDGEMENT && dx != 0) {
            // A faint afterimage where it just was, as an enderman leaves behind when it teleports.
            sprite(g, GLOW, 64, 64, cx, cy, size * 1.4f, size * 1.4f, 0, alpha(th.main, .35f * (1 - seg(t, hit, hit + 620))));
        }
        SceneItem.draw(g, stack, cx + dx, y, size * scale, yaw, pitch, rot);
    }

    // ---------------------------------------------------------------- Necron: the seal

    private static void necronBack(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out) {
        // Three rune rings spin in, lock, then snap shut onto the item at the hit.
        float arrive = outQuint(seg(t, 150, 1_000)), pull = (float) Math.pow(seg(t, 1_000, hit), 3);
        if (t < hit + 60) {
            for (int i = 0; i < 3; i++) {
                float rad = r * (.34f + i * .13f) * (1.6f - .6f * arrive) * (1f - .55f * pull);
                float spin = (i % 2 == 0 ? 1 : -1) * (t / 900f + i);
                int c = i == 1 ? th.main : th.light;
                float a = arrive * (1f - seg(t, hit, hit + 60)) * out;
                sprite(g, RUNE, 512, 512, cx, cy, rad * 2.27f, rad * 2.27f, spin, alpha(c, a));
            }
        } else {
            // Afterwards one ring keeps turning slowly behind the handle, faint: the seal, holding.
            float a = .3f * seg(t, hit + 200, hit + 800) * out;
            sprite(g, RUNE, 512, 512, cx, cy, r * 1.3f, r * 1.3f, t / 2_400f, alpha(th.main, a));
            sprite(g, GLOW, 64, 64, cx, cy, r * 1.1f, r * 1.1f, 0, alpha(th.main, .22f * seg(t, hit, hit + 300) * out));
        }
        float s = seg(t, hit, hit + 700);
        if (s > 0 && s < 1) {
            float d = r * (.3f + 1.9f * outCubic(s));
            sprite(g, RING, 512, 512, cx, cy, d, d, 0, alpha(th.light, (1 - s) * .9f * out));
        }
    }

    private static void necronFront(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out) {
        if (t < hit) return;
        // Wither smoke rolling outward and up, and crimson sparks.
        for (int i = 0; i < 40; i++) {
            if (i % 20 == 0) g.nextStratum();
            float life = seg(t, hit + rnd(i, 1) * 200, hit + 1_400 + rnd(i, 2) * 900);
            if (life <= 0 || life >= 1) continue;
            float a = rnd(i, 3) * Mth.TWO_PI, sp = r * (.3f + rnd(i, 4) * .75f), o = outCubic(life);
            float x = cx + Mth.cos(a) * sp * o, y = cy + Mth.sin(a) * sp * o - life * r * .3f;
            boolean spark = i % 4 == 0;
            float size = spark ? r * .05f : r * (.12f + life * .18f);
            int c = spark ? th.main : th.deep;
            sprite(g, GLOW, 64, 64, x, y, size, size, 0, alpha(c, (1 - life) * (spark ? 1f : .75f) * out));
        }
    }

    // ---------------------------------------------------------------- Phoenix: rebirth

    /*
     * Phoenix: rebirth. Ash spirals in and catches fire, a ring of fire draws itself round and
     * burns away when the bird lands with a fire shockwave, and then a double helix of embers
     * spirals up round the head for the rest of the scene. The helix is its signature, as the
     * seal is Necron's and the orbiting ring is Void Core's. Before it the ring alone stayed on
     * screen, which Fear found bland; wings, flame spikes and a flame border were tried and cut.
     */
    private static void phoenixBack(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out) {
        // Ash drifts in from below in a spiral, greying to fire as it nears the middle.
        for (int i = 0; i < 56; i++) {
            if (i % 24 == 0) g.nextStratum();
            float st = rnd(i, 31) * 700, k = seg(t, st, hit);
            if (k <= 0 || k >= 1) continue;
            float pull = outCubic(k), a = rnd(i, 32) * Mth.TWO_PI + pull * 3.2f;
            float d = r * (1.0f + rnd(i, 33) * .5f) * (1 - pull);
            float x = cx + Mth.cos(a) * d, y = cy + Mth.sin(a) * d * .6f + r * .45f * (1 - pull);
            int c = lerp(0x6A5A52, k > .6f ? th.light : th.main, k);
            float size = 3f + rnd(i, 34) * 3f;
            sprite(g, GLOW, 64, 64, x, y, size, size, 0, alpha(c, (.4f + .6f * k) * out));
        }
        // The ring of fire draws itself round, then burns away at the landing.
        float sweep = outCubic(seg(t, 500, 1_250)), burn = 1f - seg(t, hit, hit + 280);
        float rad = r * (.48f + .25f * outCubic(seg(t, hit, hit + 280)));
        int n = 60;
        for (int i = 0; i < n && burn > 0; i++) {
            if (i % 24 == 0) g.nextStratum();
            if (i / (float) n > sweep) break;
            float a = -Mth.HALF_PI + i / (float) n * Mth.TWO_PI;
            float flick = .75f + .25f * Mth.sin(t / 70f + i * 1.7f);
            float x = cx + Mth.cos(a) * rad, y = cy + Mth.sin(a) * rad;
            sprite(g, GLOW, 64, 64, x, y, r * .16f * flick, r * .16f * flick, 0, alpha(th.main, .55f * burn * out));
            if (i % 2 == 0) sprite(g, GLOW, 64, 64, x, y, r * .06f, r * .06f, 0, alpha(th.light, .8f * burn * out));
        }
        if (t > hit) {
            // The fire shockwave, and the glow it leaves behind the bird.
            float s = seg(t, hit, hit + 750);
            if (s < 1) {
                float d = r * (.4f + 2.1f * outCubic(s));
                sprite(g, RING, 512, 512, cx, cy, d, d, 0, alpha(th.main, (1 - s) * out));
                sprite(g, RING, 512, 512, cx, cy, d * .85f, d * .85f, 0, alpha(th.light, (1 - s) * .7f * out));
            }
            sprite(g, GLOW, 64, 64, cx, cy, r * 1.2f, r * 1.2f, 0, alpha(th.main, .3f * seg(t, hit, hit + 300) * out));
            helix(g, th, t, hit, cx, cy, r, out, false);
        }
    }

    private static void phoenixFront(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out, int w, int h) {
        if (t > hit) helix(g, th, t, hit, cx, cy, r, out, true);
        // A few embers drift up the whole screen too.
        for (int i = 0; i < 20; i++) {
            if (i % 24 == 0) g.nextStratum();
            float st = rnd(i, 1) * 2_400, life = seg(t, st, st + 1_500 + rnd(i, 2) * 700);
            if (life <= 0 || life >= 1) continue;
            float x = rnd(i, 3) * w + Mth.sin(t / 300f + i) * 6f, y = h - 8 - life * h * .8f;
            float size = 2.5f + rnd(i, 4) * 3f;
            sprite(g, GLOW, 64, 64, x, y, size, size, 0, alpha(i % 4 == 0 ? th.light : th.main, .8f * Mth.sin(life * Mth.PI) * out));
        }
    }

    /**
     * Two strands of embers spiralling up round the head, narrowing as they rise. Like Void
     * Core's ring it is drawn in halves, the far side before the item and the near side after,
     * with the near embers larger and brighter, so the spiral wraps round the head in depth.
     */
    private static void helix(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out, boolean near) {
        float appear = outCubic(seg(t, hit, hit + 450));
        int n = 26;
        g.nextStratum();
        for (int strand = 0; strand < 2; strand++) {
            for (int j = 0; j < n; j++) {
                float u = ((t - hit) / 1_700f + j / (float) n) % 1f;
                float phase = u * Mth.TWO_PI * 1.6f + t / 500f + strand * Mth.PI;
                float depth = Mth.sin(phase);
                if ((depth > 0) != near) continue;
                float front = (depth + 1) / 2, fade = Mth.sin(u * Mth.PI) * appear * out;
                float rad = r * (.36f - .14f * u) * appear;
                float x = cx + Mth.cos(phase) * rad, y = cy + r * .55f - u * r * 1.25f;
                float size = r * (.04f + .035f * front);
                sprite(g, GLOW, 64, 64, x, y, size * 2.4f, size * 2.4f, 0, alpha(th.main, .5f * (.4f + .6f * front) * fade));
                sprite(g, GLOW, 64, 64, x, y, size, size, 0, alpha(th.light, (.45f + .55f * front) * fade));
            }
        }
    }

    // ---------------------------------------------------------------- Golden Egg (and plain big drops): gilded

    private static void eggBack(GuiGraphicsExtractor g, Theme th, long now, float t, float cx, float cy, float r, float out) {
        float crack = 1_500;
        float rays = seg(t, 0, 700) * (1 + .7f * seg(t, crack, crack + 200) - .5f * seg(t, crack + 200, crack + 900));
        int c = th.main;
        sprite(g, RAYS, 512, 512, cx, cy, r * 2.5f, r * 2.5f, t / 4_000f, alpha(c, Math.min(1f, .75f * rays) * out));
        sprite(g, RAYS, 512, 512, cx, cy, r * 1.8f, r * 1.8f, -t / 6_000f + .3f, alpha(th.light, Math.min(1f, .45f * rays) * out));
        sprite(g, GLOW, 64, 64, cx, cy, r * 1.2f, r * 1.2f, 0, alpha(c, Math.min(1f, .3f * rays) * out));
        float s = seg(t, crack, crack + 700);
        if (s > 0 && s < 1) {
            float d = r * (.3f + 1.9f * outCubic(s));
            sprite(g, RING, 512, 512, cx, cy, d, d, 0, alpha(th.light, (1 - s) * .8f * out));
        }
    }

    private static void eggFront(GuiGraphicsExtractor g, Theme th, long now, float t, float cx, float cy, float r, float out) {
        float crack = 1_500;
        if (t < crack) return;
        // A burst of gold that arcs out and falls.
        for (int i = 0; i < 56; i++) {
            if (i % 24 == 0) g.nextStratum();
            float k = seg(t, crack, crack + 1_300 + rnd(i, 1) * 500);
            if (k <= 0 || k >= 1) continue;
            float a = rnd(i, 2) * Mth.TWO_PI, v = r * (.35f + rnd(i, 3) * .75f);
            float x = cx + Mth.cos(a) * v * outCubic(k), y = cy + Mth.sin(a) * v * outCubic(k) + r * .7f * k * k;
            float size = 3f + rnd(i, 4) * 4f;
            int c = i % 3 == 0 ? th.light : th.main;
            sprite(g, GLOW, 64, 64, x, y, size, size, 0, alpha(c, (1 - k * k) * out));
        }
        // Then a few stars keep twinkling.
        g.nextStratum();
        for (int i = 0; i < 7; i++) {
            float tw = Mth.sin(t / 300f + i * 2.1f);
            if (tw <= 0) continue;
            float x = cx + (rnd(i, 7) - .5f) * r * 1.8f, y = cy + (rnd(i, 8) - .5f) * r * 1.1f, s = r * .05f * (.6f + tw);
            int c = th.light;
            sprite(g, GLOW, 64, 64, x, y, s * 2, s * 2, 0, alpha(c, tw * tw * .7f * out));
            int ix = Math.round(x), iy = Math.round(y), is = Math.round(s);
            g.fill(ix, iy - is, ix + 1, iy + is, alpha(0xFFFFFF, tw * tw * out));
            g.fill(ix - is, iy, ix + is, iy + 1, alpha(0xFFFFFF, tw * tw * out));
        }
    }

    // ---------------------------------------------------------------- Void Core: implosion

    private static void voidBack(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out) {
        // Specks spiral in to a point while the light drains.
        for (int i = 0; i < 80; i++) {
            if (i % 24 == 0) g.nextStratum();
            float st = rnd(i, 1) * 600, k = (float) Math.pow(seg(t, st, hit), 3);
            if (k <= 0 || k >= 1) continue;
            float a = rnd(i, 2) * Mth.TWO_PI + k * 2.2f, d = r * (1.1f + rnd(i, 3) * 1.1f) * (1 - k);
            float size = 3f + rnd(i, 4) * 3f;
            sprite(g, GLOW, 64, 64, cx + Mth.cos(a) * d, cy + Mth.sin(a) * d * .8f, size, size, 0, alpha(i % 4 == 0 ? th.light : th.main, .9f * out));
        }
        if (t >= hit) {
            sprite(g, GLOW, 64, 64, cx, cy, r * 1.2f, r * 1.2f, 0, alpha(th.main, .35f * seg(t, hit, hit + 200) * out));
            accretion(g, th, t, hit, cx, cy, r, out, false);
            float p = seg(t, hit + 80, hit + 900);
            if (p > 0 && p < 1) {
                float d = r * (.2f + 2.2f * outCubic(p));
                sprite(g, RING, 512, 512, cx, cy, d, d, 0, alpha(th.light, (1 - p) * .85f * out));
            }
        }
    }

    private static void voidFront(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out, int w, int h) {
        if (t >= hit) accretion(g, th, t, hit, cx, cy, r, out, true);
        // Specks keep peeling off the screen edge and falling in, the whole time.
        g.nextStratum();
        float perimeter = 2f * (w + h);
        for (int i = 0; i < 30; i++) {
            float st = rnd(i, 21) * 2_600, k = seg(t, st, st + 700 + rnd(i, 22) * 500);
            if (k <= 0 || k >= 1) continue;
            float[] from = onEdge(rnd(i, 23) * perimeter, w, h);
            float pull = k * k * k, swirl = (1f - pull) * .9f, dx = from[0] - cx, dy = from[1] - cy;
            float x = cx + (dx * Mth.cos(swirl) - dy * Mth.sin(swirl)) * (1f - pull);
            float y = cy + (dx * Mth.sin(swirl) + dy * Mth.cos(swirl)) * (1f - pull);
            sprite(g, GLOW, 64, 64, x, y, 4, 4, 0, alpha(i % 3 == 0 ? th.light : th.main, Mth.sin(k * Mth.PI) * out));
        }
    }

    /**
     * The tilted ring orbiting the core, in two halves: the far half before the item and the
     * near half after it, so the ring passes behind the core and in front of it.
     */
    private static void accretion(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out, boolean near) {
        float open = outBack(seg(t, hit, hit + 500)), spin = t / 500f;
        int n = 56;
        for (int i = 0; i < n; i++) {
            if (i % 24 == 0) g.nextStratum();
            float a = i / (float) n * Mth.TWO_PI + spin;
            if ((Mth.sin(a) > 0) != near) continue;
            float bright = .35f + .65f * (Mth.cos(a - spin * .3f) + 1) / 2;
            float x = cx + Mth.cos(a) * r * .55f * open, y = cy + Mth.sin(a) * r * .55f * .3f * open;
            sprite(g, GLOW, 64, 64, x, y, r * .09f, r * .09f, 0, alpha(th.main, .7f * bright * out));
            if (i % 2 == 0) sprite(g, GLOW, 64, 64, x, y, r * .03f, r * .03f, 0, alpha(th.light, bright * out));
        }
    }

    // ---------------------------------------------------------------- Warden Heart: the heartbeat

    /*
     * Warden Heart: the Atoned Horror's heart. A rotten green fog rolls in along the ground and blood-red cracks
     * split toward the middle, glowing on every beat: lub-dub, lub-dub, and a fuse hisses. On the third beat the heart
     * lands with a TNT blast (the Atoned Horror's own weapon), fire and smoke thrown out. From then on it keeps
     * beating: each beat swells it, brightens the cracks (now turning gold, its rarity) and sends a faint ring out.
     * Rotten spores drift up past it the whole time.
     */

    /** How hard the heart is beating right now, 0 to 1: lub-dub pairs before the landing, then one every 900 ms. */
    private static float heartBeat(float t, int hit) {
        float[] pre = {320, 520, 820, 990};
        float b = 0;
        for (int i = 0; i < pre.length; i++) b = Math.max(b, pulse(t - pre[i], i % 2 == 0 ? 1f : .7f));
        if (t >= hit) {
            float since = t - hit, p = since % 900f;
            b = Math.max(b, Math.max(pulse(p, since < 900 ? 1.3f : 1f), pulse(p - 200, .7f)));
        }
        return Math.min(1f, b);
    }

    /** One thump: up fast, down slower. */
    private static float pulse(float dt, float strength) {
        if (dt < 0 || dt > 380) return 0;
        return strength * (dt < 60 ? dt / 60f : (float) Math.exp(-(dt - 60) / 110f));
    }

    private static void heartBack(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out, int w, int h) {
        float beat = heartBeat(t, hit), gold = seg(t, hit, hit + 900);
        int veinColour = lerp(th.main, th.light, gold * .85f);
        // Rotten fog rolling along the bottom of the screen.
        g.nextStratum();
        for (int i = 0; i < 12; i++) {
            float drift = ((t / 6_000f + rnd(i, 91)) % 1f) * (w + r * 2) - r;
            float fy = h * (.82f + rnd(i, 92) * .16f), size = r * (1.1f + rnd(i, 93) * .8f);
            sprite(g, GLOW, 64, 64, drift, fy, size * 1.6f, size, 0, alpha(i % 3 == 0 ? 0x3F5E22 : 0x24361A, .45f * seg(t, 0, 700) * out));
        }
        // The veins: crooked lines of light crawling in from the screen's edges, each a chain of dots.
        int veins = 9;
        float reach = Math.max(w, h) * .62f;
        for (int v = 0; v < veins; v++) {
            g.nextStratum();
            float base = v / (float) veins * Mth.TWO_PI + rnd(v, 41) * .4f;
            float grow = outCubic(seg(t, 80 + v * 55, hit - 80));
            int n = 30;
            for (int j = 0; j < n; j++) {
                float u = j / (float) n;
                if (1 - u > grow) continue;
                float d = r * .34f + (reach - r * .34f) * (1 - u);
                float wob = Mth.sin(u * 9f + v * 2.3f) * .16f + Mth.sin(u * 23f + v) * .05f;
                float a = base + wob * (1 - u * .6f);
                float x = cx + Mth.cos(a) * d, y = cy + Mth.sin(a) * d * .85f;
                float size = r * (.035f + .03f * u) * (1 + beat * .5f);
                float glow = (.35f + .65f * beat) * (.4f + .6f * u) * out * (t > hit ? .55f + .45f * (1 - gold) : 1f);
                sprite(g, GLOW, 64, 64, x, y, size * 2.6f, size * 2.6f, 0, alpha(veinColour, .45f * glow));
                if (j % 2 == 0) sprite(g, GLOW, 64, 64, x, y, size, size, 0, alpha(lerp(0xFF8E6E, th.light, gold), glow));
            }
            // A branch off each vein near its tip.
            for (int j = 0; j < 10; j++) {
                float u = .45f + j / 10f * .35f;
                if (1 - u > grow) continue;
                float d = r * .34f + (reach - r * .34f) * (1 - u);
                float a = base + Mth.sin(u * 9f + v * 2.3f) * .16f + (j / 10f) * .5f * (v % 2 == 0 ? 1 : -1);
                float x = cx + Mth.cos(a) * d * (1 + j * .012f), y = cy + Mth.sin(a) * d * .85f;
                sprite(g, GLOW, 64, 64, x, y, r * .03f, r * .03f, 0, alpha(veinColour, (.3f + .5f * beat) * out));
            }
        }
        // The heart's glow, swelling with each beat.
        g.nextStratum();
        float swell = .9f + .35f * beat;
        sprite(g, GLOW, 64, 64, cx, cy, r * 1.25f * swell, r * 1.25f * swell, 0, alpha(th.main, (.18f + .3f * beat) * out));
        if (t >= hit) sprite(g, GLOW, 64, 64, cx, cy, r * .8f * swell, r * .8f * swell, 0, alpha(th.light, (.1f + .25f * beat) * gold * out));
        // The TNT blast: a white-hot ring, then an orange one, rolling out.
        for (int i = 0; i < 2; i++) {
            float s = seg(t, hit + i * 90, hit + i * 90 + 750);
            if (s <= 0 || s >= 1) continue;
            float d = r * (.3f + 2.3f * outCubic(s));
            sprite(g, RING, 512, 512, cx, cy, d, d, 0, alpha(i == 0 ? 0xFFF1D0 : 0xFF8A2A, (1 - s) * .9f * out));
        }
        float blast = seg(t, hit, hit + 140) * (1 - seg(t, hit + 140, hit + 600));
        if (blast > 0) sprite(g, GLOW, 64, 64, cx, cy, r * 2.2f, r * 2.2f, 0, alpha(0xFFB040, .6f * blast * out));
        // Afterwards each beat sends out a faint gold ring.
        if (t > hit + 900) {
            float p = ((t - hit) % 900f) / 700f;
            if (p < 1) {
                float d = r * (.45f + 1.1f * outCubic(p));
                sprite(g, RING, 512, 512, cx, cy, d, d, 0, alpha(th.light, (1 - p) * .35f * out));
            }
        }
    }

    private static void heartFront(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out, int w, int h) {
        // Rotten spores drifting up the screen the whole time, swaying as they go.
        for (int i = 0; i < 26; i++) {
            if (i % 24 == 0) g.nextStratum();
            float st = rnd(i, 51) * 2_800, life = seg(t, st, st + 1_600 + rnd(i, 52) * 800);
            if (life <= 0 || life >= 1) continue;
            float x = cx + (rnd(i, 53) - .5f) * w * .9f + Mth.sin(t / 380f + i) * 8f;
            float y = h * (.95f - life * .75f);
            float a = Mth.sin(life * Mth.PI) * out;
            float size = 3f + rnd(i, 54) * 3.5f;
            sprite(g, GLOW, 64, 64, x, y, size * 2.2f, size * 2.2f, 0, alpha(0x4E7A28, .4f * a));
            sprite(g, GLOW, 64, 64, x, y, size, size, 0, alpha(0xB6E07A, .85f * a));
        }
        if (t < hit) return;
        // The blast: fire puffs thrown out that cool into smoke and rise, with gold sparks among them.
        g.nextStratum();
        for (int i = 0; i < 48; i++) {
            if (i % 24 == 0) g.nextStratum();
            float life = seg(t, hit + rnd(i, 55) * 100, hit + 1_000 + rnd(i, 56) * 900);
            if (life <= 0 || life >= 1) continue;
            float a = rnd(i, 57) * Mth.TWO_PI, sp = r * (.3f + rnd(i, 58) * .95f), o = outCubic(life);
            float x = cx + Mth.cos(a) * sp * o, y = cy + Mth.sin(a) * sp * o * .8f - life * r * .35f;
            boolean spark = i % 4 == 0;
            if (spark) {
                float sz = 2.5f + rnd(i, 59) * 3f;
                sprite(g, GLOW, 64, 64, x, y, sz, sz, 0, alpha(i % 8 == 0 ? 0xFFFFFF : th.light, (1 - life) * out));
            } else {
                float sz = r * (.1f + life * .22f);
                int c = lerp(lerp(0xFFE08A, 0xFF6A1A, Math.min(1f, life * 3f)), 0x3A3A36, Math.min(1f, life * 2.2f));
                sprite(g, GLOW, 64, 64, x, y, sz, sz, 0, alpha(c, (1 - life) * .8f * out));
            }
        }
    }

    // ---------------------------------------------------------------- Judgement Core: the end's verdict

    /*
     * Judgement Core: the end's verdict. Enderman eyes open one by one in the dark around the middle, watching, while
     * portal specks stream in. Just before it lands the eyes vanish (they've teleported), a pillar of purple light
     * drops where the core will be, and the core teleports in, blinking from spot to spot until it holds. Behind it a
     * gold seal turns, its rarity, with a purple one turning the other way; portal specks keep rising off it and gold
     * glints catch around it.
     */
    private static void judgementBack(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out) {
        // Eyes in the dark: pairs of magenta slits that open, glance, and vanish just before the landing.
        g.nextStratum();
        for (int i = 0; i < 10; i++) {
            float open = seg(t, 120 + i * 70, 320 + i * 70), gone = seg(t, hit - 220 + rnd(i, 71) * 120, hit - 60 + rnd(i, 71) * 120);
            float a = open * (1 - gone) * out;
            if (a <= 0) continue;
            float ang = rnd(i, 72) * Mth.TWO_PI, d = r * (.95f + rnd(i, 73) * .7f);
            float x = cx + Mth.cos(ang) * d, y = cy + Mth.sin(ang) * d * .7f;
            float blink = Mth.sin(t / 260f + i * 1.9f) > .93f ? .15f : 1f;
            float look = Mth.sin(t / 700f + i) * r * .006f;
            float gap = r * .055f, ew = r * .05f, eh = r * .016f * blink;
            for (int s = -1; s <= 1; s += 2) {
                float ex = x + s * gap / 2 + look;
                sprite(g, GLOW, 64, 64, ex, y, ew * 3f, ew * 2f, 0, alpha(th.main, .45f * a));
                g.fill(Math.round(ex - ew / 2), Math.round(y - eh / 2), Math.round(ex + ew / 2), Math.round(y + eh / 2) + 1, alpha(0xF2C4FF, a));
            }
        }
        // Portal specks streaming in, purple with a few gold.
        for (int i = 0; i < 70; i++) {
            if (i % 24 == 0) g.nextStratum();
            float st = rnd(i, 74) * 700, k = (float) Math.pow(seg(t, st, hit), 2.2);
            if (k <= 0 || k >= 1) continue;
            float a = rnd(i, 75) * Mth.TWO_PI - k * 1.6f, d = r * (1.2f + rnd(i, 76) * .9f) * (1 - k);
            float size = 2.5f + rnd(i, 77) * 3f;
            sprite(g, GLOW, 64, 64, cx + Mth.cos(a) * d, cy + Mth.sin(a) * d * .75f, size, size, 0, alpha(i % 6 == 0 ? th.light : th.main, .85f * out));
        }
        // The pillar of light the core teleports down: in fast just before the landing, then gone.
        float pillar = seg(t, hit - 260, hit) * (1 - seg(t, hit, hit + 380));
        if (pillar > 0) {
            g.nextStratum();
            sprite(g, GLOW, 64, 64, cx, cy - r * .2f, r * .5f, r * 3.2f, 0, alpha(th.main, .55f * pillar * out));
            sprite(g, GLOW, 64, 64, cx, cy - r * .2f, r * .16f, r * 3f, 0, alpha(0xF2D8FF, .8f * pillar * out));
        }
        if (t < hit) return;
        // The seal: a gold rune ring turning slowly, a purple one inside it turning the other way.
        float seal = outCubic(seg(t, hit, hit + 700));
        g.nextStratum();
        sprite(g, GLOW, 64, 64, cx, cy, r * 1.3f, r * 1.3f, 0, alpha(th.main, .3f * seal * out));
        sprite(g, RUNE, 512, 512, cx, cy, r * 1.45f * (1.3f - .3f * seal), r * 1.45f * (1.3f - .3f * seal), t / 2_600f, alpha(th.light, .55f * seal * out));
        sprite(g, RUNE, 512, 512, cx, cy, r * 1.05f, r * 1.05f, -t / 1_800f + 1f, alpha(th.main, .5f * seal * out));
        float s = seg(t, hit, hit + 750);
        if (s > 0 && s < 1) {
            float d = r * (.3f + 2.2f * outCubic(s));
            sprite(g, RING, 512, 512, cx, cy, d, d, 0, alpha(th.main, (1 - s) * out));
            sprite(g, RING, 512, 512, cx, cy, d * .82f, d * .82f, 0, alpha(th.light, (1 - s) * .7f * out));
        }
    }

    private static void judgementFront(GuiGraphicsExtractor g, Theme th, float t, int hit, float cx, float cy, float r, float out, int w, int h) {
        if (t < hit) return;
        // Portal specks rising and drifting off the core, the way they come off an enderman.
        for (int i = 0; i < 46; i++) {
            if (i % 24 == 0) g.nextStratum();
            float st = hit + rnd(i, 81) * 2_200, life = seg(t, st, st + 900 + rnd(i, 82) * 600);
            if (life <= 0 || life >= 1) continue;
            float a = rnd(i, 83) * Mth.TWO_PI, d = r * (.12f + rnd(i, 84) * .3f) + life * r * .35f;
            float x = cx + Mth.cos(a) * d, y = cy + Mth.sin(a) * d * .6f - life * r * .55f;
            float size = 2f + rnd(i, 85) * 2.5f;
            sprite(g, GLOW, 64, 64, x, y, size * 2f, size * 2f, 0, alpha(th.main, .4f * (1 - life) * out));
            g.fill(Math.round(x), Math.round(y), Math.round(x) + 1, Math.round(y) + 1, alpha(0xF0C8FF, (1 - life) * out));
        }
        // Gold glints catching around the seal.
        g.nextStratum();
        for (int i = 0; i < 8; i++) {
            float tw = Mth.sin(t / 260f + i * 2.4f);
            if (tw <= 0) continue;
            float ang = i / 8f * Mth.TWO_PI + t / 2_600f, x = cx + Mth.cos(ang) * r * .7f, y = cy + Mth.sin(ang) * r * .7f, sz = r * .045f * (.6f + tw);
            sprite(g, GLOW, 64, 64, x, y, sz * 2, sz * 2, 0, alpha(th.light, tw * tw * .7f * out));
            int ix = Math.round(x), iy = Math.round(y), is = Math.round(sz);
            g.fill(ix, iy - is, ix + 1, iy + is, alpha(0xFFFFFF, tw * tw * out));
            g.fill(ix - is, iy, ix + is, iy + 1, alpha(0xFFFFFF, tw * tw * out));
        }
    }

    // ---------------------------------------------------------------- the border

    /**
     * One clean, unbroken line just inside the screen edge, with a soft glow fading inward,
     * in the scene's colours: a light core over a glow in the main colour that breathes. It
     * draws out from the middle of each side and meets itself at the corners.
     *
     * Three borders came before this one. The first was hundreds of three-pixel strips a
     * frame, which cost FPS and looked like noise. Then a notched double rule with ornamented
     * corners, then a band of scrolling flame tongues on it for Phoenix. Fear called both
     * busy and low quality, and asked for one sleek line. Each side here is one textured quad
     * per layer.
     */
    private static void frame(GuiGraphicsExtractor g, Theme th, float t, int w, int h, float out) {
        float q = outQuint(seg(t, 100, 900)) * out;
        if (q <= 0) return;
        int inset = 2, depth = 24;
        float breathe = .6f + .2f * Mth.sin(t / 420f);
        g.nextStratum();
        var pose = g.pose();
        for (int side = 0; side < 4; side++) {
            int len = side % 2 == 0 ? w : h;
            pose.pushMatrix();
            switch (side) {
                case 1 -> { pose.translate(w, 0); pose.rotate(Mth.HALF_PI); }
                case 2 -> { pose.translate(w, h); pose.rotate(Mth.PI); }
                case 3 -> { pose.translate(0, h); pose.rotate(Mth.PI * 1.5f); }
                default -> { }
            }
            // Every side stops where the line it meets runs, so the four make one clean rectangle
            // with square corners. The first version ran the top and bottom to the screen edge,
            // past the sides, which read as lines crossing at each corner.
            int from = inset + Math.round(depth * 10 / 64f), span = len - 2 * from;
            int shown = Math.round(span * q), x = from + (span - shown) / 2;
            if (shown > 0) {
                blit(g, LINE, x, inset, shown, depth, 16, 64, alpha(th.main, breathe * q));
                blit(g, LINE, x, inset, shown, depth, 16, 64, alpha(th.light, .85f * q));
            }
            pose.popMatrix();
        }
    }

    // ---------------------------------------------------------------- the title

    /**
     * The item name, large and letter-spaced, rising in letter by letter, with the tier on a
     * small line under it between two hairlines. Void Core's letters arrive split into red and
     * cyan and pull together; the gold scenes have a shine passing over them.
     */
    private static void title(GuiGraphicsExtractor g, Font font, Theme th, String heading, String item, long now,
                              float t, int hit, float cx, float y, int w, float out) {
        float start = hit + (th.kind == Kind.EGG ? 1_400 : 250);
        float tt = seg(t, start, start + 1_000);
        if (tt <= 0) return;
        String name = item.toUpperCase(Locale.ROOT);
        int spacing = 1, total = -spacing;
        for (int i = 0; i < name.length(); i++) total += font.width(String.valueOf(name.charAt(i))) + spacing;
        float scale = Math.min(3f, (w * .8f) / Math.max(1, total));
        g.nextStratum();
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, y);
        pose.scale(scale, scale);
        float x = -total / 2f, shine = -total / 2f - 20 + ((t - start) % 1_800) / 1_800f * (total + 40);
        for (int i = 0; i < name.length(); i++) {
            String ch = String.valueOf(name.charAt(i));
            int cw = font.width(ch);
            float k = outCubic(seg(tt, i * .04f, i * .04f + .35f));
            if (k > 0) {
                int ix = Math.round(x), iy = Math.round((1 - k) * 6);
                int base = th.light;
                float d = Math.abs(x + cw / 2f - shine);
                if (th.kind == Kind.EGG && d < 12) base = lerp(base, 0xFFFFFF, .8f * (1 - d / 12f));
                if (th.kind == Kind.VOID) {
                    int off = Math.round((1 - outQuint(seg(tt, .1f, .7f))) * 4);
                    if (off > 0) {
                        SceneFx.text(g, font, ch, ix - off, iy, alpha(0xFF2E6E, .7f * k * out));
                        SceneFx.text(g, font, ch, ix + off, iy, alpha(0x2EE6FF, .7f * k * out));
                    }
                }
                int glow = alpha(th.main, .28f * k * out);
                SceneFx.text(g, font, ch, ix - 1, iy, glow); SceneFx.text(g, font, ch, ix + 1, iy, glow);
                SceneFx.text(g, font, ch, ix, iy - 1, glow); SceneFx.text(g, font, ch, ix, iy + 1, glow);
                SceneFx.text(g, font, ch, ix, iy, alpha(base, k * out));
            }
            x += cw + spacing;
        }
        pose.popMatrix();

        // The tier line, between hairlines.
        float s = outCubic(seg(tt, .35f, .9f));
        if (s <= 0) return;
        int sub = th.main;
        pose.pushMatrix();
        pose.translate(cx, y + 12 * scale);
        pose.scale(1.25f, 1.25f);
        g.text(font, heading, -font.width(heading) / 2, 0, alpha(sub, s * out));
        int gap = font.width(heading) / 2 + 6, reach = Math.round(48 * s);
        for (int i = 0; i < 12; i++) {
            float f = 1f - i / 12f;
            int a = gap + reach * i / 12, b = gap + reach * (i + 1) / 12;
            if (b <= a) continue;
            g.fill(-b, 3, -a, 4, alpha(sub, .9f * f * f * s * out));
            g.fill(a, 3, b, 4, alpha(sub, .9f * f * f * s * out));
        }
        pose.popMatrix();
    }

    // ---------------------------------------------------------------- small pieces

    /** A texture centred on (x, y), w by h, turned by rot, tinted. */
    private static void sprite(GuiGraphicsExtractor g, Identifier tex, int tw, int th, float x, float y, float w, float h, float rot, int colour) {
        if (colour >>> 24 == 0 || w <= 0 || h <= 0) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        if (rot != 0) pose.rotate(rot);
        pose.scale(w / tw, h / th);
        blit(g, tex, -tw / 2, -th / 2, tw, th, tw, th, colour);
        pose.popMatrix();
    }

    private static void blit(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int tw, int th, int colour) {
        if (colour >>> 24 == 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, w, h, tw, th, tw, th, colour);
    }

    private static float seg(float t, float a, float b) { return Mth.clamp((t - a) / (b - a), 0f, 1f); }

    /** A stable pseudo-random number per particle and purpose, so nothing is stored. */
    private static float rnd(int i, int salt) {
        int h = i * 0x9E3779B1 + salt * 0x85EBCA6B;
        h ^= h >>> 15; h *= 0x2C1B3C6D; h ^= h >>> 12; h *= 0x297A2D39; h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    /** A point p pixels clockwise round the screen edge from the top-left corner. */
    private static float[] onEdge(float p, float w, float h) {
        if (p < w) return new float[]{p, 0};
        if ((p -= w) < h) return new float[]{w, p};
        if ((p -= h) < w) return new float[]{w - p, h};
        return new float[]{0, h - (p - w)};
    }
}
