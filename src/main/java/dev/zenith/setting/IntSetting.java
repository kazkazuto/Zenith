package dev.zenith.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A whole number on a slider, clamped to its range. */
public final class IntSetting extends Setting<Integer> {
	public final int min, max;
	public final String unit;

	public IntSetting(String key, String name, String description, int fallback, int min, int max, String unit) {
		super(key, name, description, fallback);
		this.min = min;
		this.max = max;
		this.unit = unit;
	}

	private int parts = 1;

	/** Counts in tenths: 5 shows and saves as 0.5, so a setting that was whole before keeps its saved value. */
	public IntSetting tenths() {
		parts = 10;
		return this;
	}

	private Runnable preview;

	/** Runs each time the value is changed from the menu: a volume plays itself so you hear what you set. */
	public IntSetting preview(Runnable preview) {
		this.preview = preview;
		return this;
	}

	@Override
	public void set(Integer v) {
		int before = value;
		super.set(Math.clamp(v, min, max));
		if (preview != null && value != before) preview.run();
	}

	public String display() {
		return display(value);
	}

	public String display(int v) {
		return (parts == 1 || v % parts == 0 ? String.valueOf(v / parts) : String.valueOf(v / (double) parts)) + unit;
	}

	@Override
	public JsonElement save() {
		return parts == 1 || value % parts == 0 ? new JsonPrimitive(value / parts) : new JsonPrimitive(value / (double) parts);
	}

	@Override
	public void load(JsonElement json) {
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) super.set(Math.clamp(parts == 1 ? json.getAsInt() : Math.round(json.getAsDouble() * parts), min, max));
	}
}
