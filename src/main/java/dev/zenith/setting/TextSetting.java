package dev.zenith.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A short line of text, edited in place in the menu. */
public final class TextSetting extends Setting<String> {
	public final int maxLength;

	public TextSetting(String key, String name, String description, String fallback, int maxLength) {
		super(key, name, description, fallback);
		this.maxLength = maxLength;
	}

	@Override
	public JsonElement save() {
		return new JsonPrimitive(value = dev.zenith.core.Manners.tidy(value));
	}

	@Override
	public void load(JsonElement json) {
		if (json.isJsonPrimitive()) value = dev.zenith.core.Manners.tidy(json.getAsString());
	}
}
