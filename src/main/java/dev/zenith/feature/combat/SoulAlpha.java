package dev.zenith.feature.combat;

/** Carried on a creature's render state: how solid to draw it, -1 for as usual. */
public interface SoulAlpha {
	float zenith$soulAlpha();

	void zenith$soulAlpha(float alpha);
}
