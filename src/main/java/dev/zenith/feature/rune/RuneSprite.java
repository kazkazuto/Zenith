package dev.zenith.feature.rune;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.function.UnaryOperator;

/** One particle of a rune in the world. It moves by its look and not by the game's rules, so a shape keeps its shape. Adapted from Eclipse, with its developer's permission. */
final class RuneSprite extends SingleQuadParticle {
	private final RuneLook look;
	private final TextureAtlas atlas;
	private final Layer layer;
	private final int number;
	private final UnaryOperator<Vec3> place;
	private final boolean spellbound, moves;
	private final Vec3 from, velocity;
	private Identifier shown;

	private RuneSprite(ClientLevel level, UnaryOperator<Vec3> place, Vec3 from, Vec3 velocity, RuneLook look, TextureAtlas atlas, Layer layer, Identifier texture, TextureAtlasSprite first, int number, int life, float size, boolean spellbound) {
		super(level, 0, 0, 0, first);
		this.place = place;
		this.from = from;
		this.velocity = velocity;
		this.look = look;
		this.atlas = atlas;
		this.layer = layer;
		this.number = number;
		this.spellbound = spellbound;
		shown = texture;
		moves = velocity.lengthSqr() != 0 || look.falls(spellbound);
		lifetime = Math.max(1, life);
		quadSize = look.width() * size / 2;
		setColor((look.rgb() >> 16 & 255) / 255f, (look.rgb() >> 8 & 255) / 255f, (look.rgb() & 255) / 255f);
		move(0);
		xo = x;
		yo = y;
		zo = z;
	}

	/** Puts one in the world, or returns null when its picture is missing. {@code place} turns where it is in its shape into where that is in the world. */
	static RuneSprite spawn(Minecraft mc, UnaryOperator<Vec3> place, Vec3 from, Vec3 velocity, RuneLook look, int number, int life, float size, boolean spellbound) {
		Identifier texture = look.texture(0, number);
		String path = texture.getPath();
		boolean block = path.startsWith("textures/block/"), item = path.startsWith("textures/item/");
		TextureAtlas atlas = mc.getAtlasManager().getAtlasOrThrow(Identifier.withDefaultNamespace(block ? "blocks" : item ? "items" : "particles"));
		TextureAtlasSprite first = atlas.getSprite(sprite(texture));
		if (first == atlas.missingSprite()) return null;
		RuneSprite s = new RuneSprite(mc.level, place, from, velocity, look, atlas, block ? Layer.TRANSLUCENT_TERRAIN : item ? Layer.TRANSLUCENT_ITEMS : Layer.TRANSLUCENT, texture, first, number, life, size, spellbound);
		mc.particleEngine.add(s);
		return s;
	}

	private static Identifier sprite(Identifier texture) {
		String path = texture.getPath(), folder = path.startsWith("textures/particle/") ? "textures/particle/" : "textures/";
		return texture.withPath(path.substring(folder.length(), path.length() - ".png".length()));
	}

	@Override
	protected float getU0() {
		return look.chip() ? sprite.getU(RuneLook.chipX(number) / 16f) : super.getU0();
	}

	@Override
	protected float getU1() {
		return look.chip() ? sprite.getU((RuneLook.chipX(number) + RuneLook.CHIP) / 16f) : super.getU1();
	}

	@Override
	protected float getV0() {
		return look.chip() ? sprite.getV(RuneLook.chipY(number) / 16f) : super.getV0();
	}

	@Override
	protected float getV1() {
		return look.chip() ? sprite.getV((RuneLook.chipY(number) + RuneLook.CHIP) / 16f) : super.getV1();
	}

	@Override
	protected Layer getLayer() {
		return layer;
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return 0xF000F0;
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		if (++age >= lifetime) {
			remove();
			return;
		}
		double progress = age / (double) lifetime;
		if (moves) move(progress);
		Identifier texture = look.texture(progress, number);
		if (texture != shown) {
			setSprite(atlas.getSprite(sprite(texture)));
			shown = texture;
		}
		setAlpha(RuneLook.alpha(progress));
	}

	private void move(double progress) {
		Vec3 p = place.apply(from.add(look.moved(velocity, age, progress, spellbound)));
		setPos(p.x, p.y, p.z);
	}
}
