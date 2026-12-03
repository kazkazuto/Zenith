package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Field;
import java.util.EnumMap;
import java.util.Map;

/** The menu's font: the game's own, or one of the bundled ones, by pointing a Font at a different font set. */
public final class MenuFonts {
	private static final Map<Config.MenuFont, Font> CACHE = new EnumMap<>(Config.MenuFont.class);
	private static Font lastBase;
	private static Font.Provider baseProvider;
	private static boolean failed;

	private MenuFonts() {
	}

	public static String label(Config.MenuFont f) {
		return switch (f) {
			case DEFAULT -> "Minecraft";
			case POPPINS -> "Poppins";
			case VARELA -> "Varela Round";
			case UBUNTU -> "Ubuntu";
			case FIRA -> "Fira Sans";
			case AUDIOWIDE -> "Audiowide";
		};
	}

	/** The font for the menu: {@code base} (the game's) for the default, otherwise one that draws in the chosen typeface. */
	public static Font get(Font base) {
		Config.MenuFont f = Config.get().menuFont;
		if (f == Config.MenuFont.DEFAULT || failed) return base;
		if (base != lastBase) {
			CACHE.clear();
			lastBase = base;
			baseProvider = provider(base);
			if (baseProvider == null) {
				failed = true;
				return base;
			}
		}
		return CACHE.computeIfAbsent(f, k -> make(k));
	}

	private static Font.Provider provider(Font base) {
		try {
			for (Field field : Font.class.getDeclaredFields()) {
				if (field.getType() == Font.Provider.class) {
					field.setAccessible(true);
					return (Font.Provider) field.get(base);
				}
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	private static Font make(Config.MenuFont f) {
		Identifier id = Identifier.fromNamespaceAndPath("zenith", f.name().toLowerCase(java.util.Locale.ROOT));
		FontDescription chosen = new FontDescription.Resource(id);
		Font.Provider base = baseProvider;
		return new Font(new Font.Provider() {
			@Override
			public GlyphSource glyphs(FontDescription d) {
				return base.glyphs(d == FontDescription.DEFAULT ? chosen : d);
			}

			@Override
			public EffectGlyph effect() {
				return base.effect();
			}
		});
	}
}
