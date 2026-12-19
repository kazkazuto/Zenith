package dev.zenith.feature.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * The in-world part of the drop: an 11-second timeline that mirrors the video.
 *
 *  0.0 - 2.0  lava cracks spread on the ground, embers rise          (build-up)
 *  2.0        explosion of fire and ash
 *  2.15- 4.2  a voxel phoenix made of particles ignites and rises, wings wrapped
 *  4.3        wings snap open  (bass impact in the sound)
 *  5.0 - 8.5  golden ring behind it, fire rain, burst at 6.3, wings flapping
 *  8.55-11.0  bird is gone; the HUD shows the spinning head + "PHOENIX" (see PhoenixHud)
 *
 * The bundled Phoenix soundtrack is
 * already timed to these moments.
 */
final class PhoenixDropEffect {

    public static final float DURATION = 11.0f;
    public static final float ITEM_REVEAL = 8.55f;
    public static final float TEXT_TIME = 9.0f;

    private static final float VOXEL = 0.11f;              // blocks per phoenix voxel (wingspan ~4.6 blocks)
    private static final Random RNG = new Random();

    private static ClientLevel sceneLevel;
    private static float lastT;
    private static Vec3 origin = Vec3.ZERO;
    private static Vec3 fwd = new Vec3(0, 0, 1), right = new Vec3(1, 0, 0);
    private static double[][] cracks;                      // [crack][x0,z0,x1,z1,revealTime]

    // ------------------------------------------------------------------ control
    private static void start(Vec3 pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        origin = pos;
        Vec3 toViewer = mc.player.getEyePosition().subtract(pos);
        Vec3 flat = new Vec3(toViewer.x, 0, toViewer.z);
        fwd = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
        right = new Vec3(0, 1, 0).cross(fwd).normalize();   // viewer's right
        buildCracks();
        sceneLevel = mc.level;
        lastT = 0;
    }

    static void stop() {
        sceneLevel = null;
    }

    static void startInFrontOfPlayer() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 look = mc.player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1);
        start(mc.player.position().add(flat.normalize().scale(7)));
    }

    static void tick(Minecraft mc, float t) {
        ClientLevel level = mc.level;
        if (level == null || level != sceneLevel || mc.player == null || t < 0 || t >= ITEM_REVEAL || t <= lastT) return;
        float prev = lastT;
        lastT = t;
        float dens = 1.0f;

        // ambient golden motes, 0 - 8.5
        if (t < 8.5f) {
            int n = (int) (Math.min(1, t / 1.8f) * 6 * dens) + 1;
            for (int i = 0; i < n; i++) {
                Vec3 p = local(RNG.nextGaussian() * 2.5, RNG.nextDouble() * (t < 2 ? 2.0 : 5.0), RNG.nextGaussian() * 2.0);
                add(level, ParticleTypes.END_ROD, p, 0, 0.02 + RNG.nextDouble() * 0.03, 0);
            }
        }

        // lava cracks + sparks, 0.45 - 4.5
        if (t > 0.45f && t < 4.5f && cracks != null) {
            for (double[] c : cracks) {
                if (t < c[4]) continue;
                if (RNG.nextFloat() > 0.6f * dens) continue;
                double f = RNG.nextDouble();
                Vec3 p = origin.add(c[0] + (c[2] - c[0]) * f, 0.06, c[1] + (c[3] - c[1]) * f);
                int col = RNG.nextFloat() < 0.5f ? PhoenixShape.ORG : (RNG.nextFloat() < 0.5f ? PhoenixShape.RED : PhoenixShape.GOLD);
                add(level, dust(col, 1.4f), p, 0, 0, 0);
                if (RNG.nextFloat() < 0.08f) add(level, ParticleTypes.LAVA, p, 0, 0, 0);
                if (RNG.nextFloat() < 0.15f + 0.25f * Math.min(1, t / 2f))
                    add(level, ParticleTypes.SMALL_FLAME, p, 0, 0.05 + RNG.nextDouble() * 0.12, 0);
            }
        }

        // explosion at 2.0
        if (crossed(prev, t, 2.0f)) {
            add(level, ParticleTypes.EXPLOSION_EMITTER, origin.add(0, 0.5, 0), 0, 0, 0);
            for (int i = 0; i < 160 * dens; i++) {
                Vec3 v = randomDir(0.35).scale(0.15 + RNG.nextDouble() * 0.45);
                add(level, ParticleTypes.FLAME, origin.add(0, 0.6, 0), v.x, v.y, v.z);
            }
            for (int i = 0; i < 40 * dens; i++) {
                Vec3 v = randomDir(0.6).scale(0.05 + RNG.nextDouble() * 0.2);
                add(level, ParticleTypes.LARGE_SMOKE, origin.add(0, 0.6, 0), v.x, v.y, v.z);
            }
            for (int i = 0; i < 25; i++) add(level, ParticleTypes.LAVA, origin.add(0, 0.4, 0), 0, 0, 0);
        }

        // the phoenix, 2.15 - 8.55
        if (t >= 2.15f && t < ITEM_REVEAL) spawnPhoenix(level, t, dens);

        // wings snap open at 4.3
        if (crossed(prev, t, 4.3f)) {
            Vec3 c = birdCenter(t);
            for (int i = 0; i < 140 * dens; i++) {
                double side = RNG.nextBoolean() ? 1 : -1;
                Vec3 v = right.scale(side * (0.3 + RNG.nextDouble() * 0.6)).add(0, RNG.nextDouble() * 0.5 - 0.1, 0)
                    .add(fwd.scale(RNG.nextGaussian() * 0.15));
                add(level, RNG.nextBoolean() ? ParticleTypes.FLAME : ParticleTypes.TOTEM_OF_UNDYING, c, v.x, v.y, v.z);
            }
        }

        // golden ring + fire rain, 5.0 - 8.5
        if (t > 4.95f && t < 8.5f) {
            float grow = (float) easeOutBack(clamp((t - 4.95f) / 0.5f), 1.3);
            Vec3 c = birdCenter(t).subtract(fwd.scale(1.2)).add(0, 0.3, 0);
            ring(level, c, 3.4 * grow, 64, 0.35 * (t - 5), PhoenixShape.GOLD, 1.6f, dens);
            ring(level, c, 3.0 * grow, 44, -0.35 * (t - 5), PhoenixShape.ORG, 1.1f, dens);
            for (int i = 0; i < 10 * dens; i++) {
                Vec3 p = local((RNG.nextDouble() - 0.5) * 12, 6 + RNG.nextDouble() * 2, (RNG.nextDouble() - 0.5) * 6);
                add(level, ParticleTypes.FLAME, p, 0, -0.12 - RNG.nextDouble() * 0.1, 0);
            }
        }

        // energy burst at 6.3
        if (crossed(prev, t, 6.3f)) {
            Vec3 c = birdCenter(t);
            for (int i = 0; i < 160 * dens; i++) {
                double a = RNG.nextDouble() * Math.PI * 2, sp = 0.3 + RNG.nextDouble() * 0.5;
                Vec3 v = right.scale(Math.cos(a) * sp).add(0, Math.sin(a) * sp, 0);
                add(level, RNG.nextFloat() < 0.6f ? ParticleTypes.END_ROD : ParticleTypes.FLAME, c, v.x, v.y, v.z);
            }
        }
    }

    // ------------------------------------------------------------------ phoenix
    private static void spawnPhoenix(ClientLevel level, float t, float dens) {
        // pose (same curves as the video)
        double pre = smooth(ramp(t, 3.4f, 4.15f)) * 0.18;
        double snap = easeOutBack(ramp(t, 4.18f, 4.46f), 1.5);
        double s = t >= 4.18f ? pre * (1 - snap) + snap : pre;
        double flap = t > 4.45f ? Math.toRadians(20) * Math.sin(2 * Math.PI * 0.6 * (t - 4.45)) * smooth(ramp(t, 4.45f, 5.1f)) : 0;
        double dih = lerp(Math.toRadians(24), Math.toRadians(12), Math.min(s, 1.2)) + flap;
        double swR = lerp(Math.toRadians(-150), Math.toRadians(6), s);
        double swL = lerp(Math.toRadians(-138), Math.toRadians(6), s);
        Vec3 center = birdCenter(t);
        float chance = (t < 4.3f ? 0.30f : 0.20f) * dens;

        for (PhoenixShape.Pt p : PhoenixShape.POINTS) {
            if (t < p.appear || RNG.nextFloat() > chance) continue;
            double x, y, z;
            if (p.wing) {
                for (int side = 0; side < 2; side++) {
                    double sw = side == 0 ? swR : swL;
                    double cx = Math.cos(sw) * p.x + Math.sin(sw) * p.z, cz = -Math.sin(sw) * p.x + Math.cos(sw) * p.z;
                    double rx = Math.cos(dih) * cx - Math.sin(dih) * p.y, ry = Math.sin(dih) * cx + Math.cos(dih) * p.y;
                    x = rx + PhoenixShape.PIVOT_X; y = ry + PhoenixShape.PIVOT_Y; z = cz + PhoenixShape.PIVOT_Z;
                    if (side == 1) x = -x;
                    emitVoxel(level, center, x, y, z, p, t);
                }
            } else {
                emitVoxel(level, center, p.x, p.y, p.z, p, t);
            }
        }
    }

    private static void emitVoxel(ClientLevel level, Vec3 center, double x, double y, double z, PhoenixShape.Pt p, float t) {
        Vec3 pos = center.add(right.scale(x * VOXEL)).add(0, y * VOXEL, 0).add(fwd.scale(z * VOXEL));
        float heat = clamp(1 - (t - p.appear) / 0.6f);
        int col = heat > 0 ? mix(p.rgb, 0xFFF6D2, heat) : p.rgb;
        add(level, dust(col, 1.25f), pos, 0, 0, 0);
        if (heat > 0.5f && RNG.nextFloat() < 0.15f) add(level, ParticleTypes.FLAME, pos, 0, 0.03, 0);
    }

    private static Vec3 birdCenter(float t) {
        double y = lerp(0.9, 3.0, easeOutCubic(ramp(t, 2.15f, 4.7f)));
        if (t > 4.5f) y += 0.1 * Math.sin(2 * Math.PI * 0.6 * (t - 4.45) + Math.PI) * smooth(ramp(t, 4.5f, 5.0f));
        return origin.add(0, y, 0);
    }

    // ------------------------------------------------------------------ helpers
    private static void ring(ClientLevel level, Vec3 c, double r, int n, double rot, int col, float size, float dens) {
        for (int k = 0; k < n; k++) {
            if (RNG.nextFloat() > 0.7f * dens) continue;
            double a = k * Math.PI * 2 / n + rot;
            Vec3 p = c.add(right.scale(Math.cos(a) * r)).add(0, Math.sin(a) * r, 0);
            add(level, dust(k % 2 == 0 ? col : PhoenixShape.YEL, size), p, 0, 0, 0);
        }
    }

    private static void buildCracks() {
        Random r = new Random();
        java.util.List<double[]> list = new java.util.ArrayList<>();
        for (int b = 0; b < 6; b++) {
            double ang = b * Math.PI * 2 / 6 + r.nextGaussian() * 0.25, x = 0, z = 0;
            for (int s = 0; s < 9; s++) {
                ang += r.nextGaussian() * 0.35;
                double nx = x + Math.cos(ang) * 0.7, nz = z + Math.sin(ang) * 0.7;
                list.add(new double[]{x, z, nx, nz, 0.5 + s * 0.15});
                x = nx; z = nz;
            }
        }
        cracks = list.toArray(new double[0][]);
    }

    private static Vec3 local(double x, double y, double z) {
        return origin.add(right.scale(x)).add(0, y, 0).add(fwd.scale(z));
    }

    private static Vec3 randomDir(double upBias) {
        double x = RNG.nextGaussian(), y = Math.abs(RNG.nextGaussian()) + upBias, z = RNG.nextGaussian();
        return new Vec3(x, y, z).normalize();
    }

    private static void add(ClientLevel level, ParticleOptions type, Vec3 p, double vx, double vy, double vz) {
        level.addParticle(type, p.x, p.y, p.z, vx, vy, vz);
    }

    private static DustParticleOptions dust(int rgb, float scale) {
        return new DustParticleOptions(rgb, scale);
    }

    private static boolean crossed(float prev, float t, float mark) { return prev < mark && t >= mark; }
    static float clamp(float x) { return Math.max(0, Math.min(1, x)); }
    static float ramp(float t, float a, float b) { return clamp((t - a) / (b - a)); }
    static double smooth(double x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }
    static double lerp(double a, double b, double u) { return a + (b - a) * u; }
    static double easeOutCubic(double x) { x = Math.max(0, Math.min(1, x)); return 1 - Math.pow(1 - x, 3); }
    static double easeOutBack(double x, double s) { x = Math.max(0, Math.min(1, x)) - 1; return 1 + (s + 1) * x * x * x + s * x * x; }
    static double kick(float t, float t0, double k) { return t >= t0 ? Math.exp(-(t - t0) * k) : 0; }

    static int mix(int a, int b, float f) {
        int r = (int) (((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f);
        int g = (int) (((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f);
        int bl = (int) ((a & 255) * (1 - f) + (b & 255) * f);
        return (r << 16) | (g << 8) | bl;
    }

    private PhoenixDropEffect() {}
}
