package dev.zenith.core;

import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.Setting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A feature with its own settings, drawn by the menu from those settings. Listeners are registered once in
 * {@link #init()} and check {@link #enabled()} themselves, so switching it off never unregisters anything.
 */
public abstract class Feature {
	public final String id;
	public final String name;
	public final String description;
	public final Category category;
	private final BoolSetting enabled;
	private final List<Setting<?>> settings = new ArrayList<>();

	protected Feature(String id, String name, String description, Category category, boolean enabledByDefault) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.category = category;
		this.enabled = new BoolSetting("enabled", "Enabled", "", enabledByDefault);
	}

	/** Called once at startup, after the saved settings are loaded. */
	public abstract void init();

	public boolean enabled() {
		return enabled.on() && !Gate.locked();
	}

	/** Kept so ported features that mark themselves as members-only still compile; nothing is locked in Zenith. */
	public boolean plus() {
		return false;
	}

	public void setEnabled(boolean on) {
		enabled.set(on);
	}

	/** A setting an add-on gives this feature; it gets its saved value straight away. */
	public <S extends Setting<?>> S extend(S setting) {
		add(setting);
		Features.restore(this, setting);
		return setting;
	}

	protected <S extends Setting<?>> S add(S setting) {
		settings.add(setting);
		return setting;
	}

	public List<Setting<?>> settings() {
		return Collections.unmodifiableList(settings);
	}

	public BoolSetting enabledSetting() {
		return enabled;
	}
}
