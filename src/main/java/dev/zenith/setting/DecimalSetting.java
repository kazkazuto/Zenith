package dev.zenith.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Decimal input retains partial typing while keeping the last valid number. */
public final class DecimalSetting extends Setting<Double> {
	private String text;
	public final double min, max;
	public DecimalSetting(String key, String name, String description, double fallback, double min, double max) {
		super(key, name, description, fallback);
		this.min = min;
		this.max = max;
		text = Double.toString(fallback);
	}
	public String text() { return text; }
	public void type(String input) {
		text = input;
		try {
			double number = Double.parseDouble(input);
			if (Double.isFinite(number) && number >= min && number <= max) value = number;
		} catch (NumberFormatException ignored) {}
	}
	@Override public void set(Double number) {
		if (!Double.isFinite(number)) return;
		super.set(Math.clamp(number, min, max));
		text = Double.toString(value);
	}
	@Override public void reset() { super.reset(); text = Double.toString(value); }
	@Override public JsonElement save() { return new JsonPrimitive(value); }
	@Override public void load(JsonElement json) {
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) set(json.getAsDouble());
	}
}
