package dev.zenith.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class BoolSetting extends Setting<Boolean> {
	private Runnable preview;

	public BoolSetting(String key, String name, String description, boolean fallback) {
		super(key, name, description, fallback);
	}

	public boolean on() {
		return value;
	}

	/** Runs when it's switched on in the menu: plays the sound it's for. */
	public BoolSetting preview(Runnable preview) {
		this.preview = preview;
		return this;
	}

	public void toggle() {
		value = !value;
		if (value && preview != null) preview.run();
	}

	@Override
	public JsonElement save() {
		return new JsonPrimitive(value);
	}

	@Override
	public void load(JsonElement json) {
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isBoolean()) value = json.getAsBoolean();
	}
}
