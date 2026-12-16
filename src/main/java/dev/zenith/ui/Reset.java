package dev.zenith.ui;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.zenith.Config;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.setting.Setting;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Puts one setting back to its default. A row only knows how to write its value, so it is written twice with two
 * different values: whatever differs between the two is the setting, and that is what gets the default back.
 */
public final class Reset {
	private record Store(Supplier<Object> live, Supplier<Object> fresh) {
	}

	private static final Gson GSON = new Gson();
	private static final List<Store> STORES = new ArrayList<>();

	static {
		store(Config::get, Config::new);
	}

	private Reset() {
	}

	/** A settings object of its own (an add-on's, say): {@code fresh} makes one holding the defaults. */
	public static void store(Supplier<Object> live, Supplier<Object> fresh) {
		STORES.add(new Store(live, fresh));
	}

	/**
	 * Writes {@code first} then {@code second} and resets whatever changed between them. False, after {@code undo},
	 * when nothing did.
	 */
	static boolean run(Runnable first, Runnable second, Runnable undo) {
		first.run();
		Map<Setting<?>, String> settings = settings();
		List<JsonObject> a = new ArrayList<>();
		for (Store s : STORES) a.add(GSON.toJsonTree(s.live().get()).getAsJsonObject());
		second.run();
		boolean found = false;
		for (Map.Entry<Setting<?>, String> e : settings().entrySet()) {
			if (e.getValue().equals(settings.get(e.getKey()))) continue;
			e.getKey().reset();
			found = true;
		}
		for (int i = 0; i < STORES.size(); i++) {
			Object live = STORES.get(i).live().get();
			JsonObject b = GSON.toJsonTree(live).getAsJsonObject();
			if (b.equals(a.get(i))) continue;
			Object fresh = STORES.get(i).fresh().get();
			JsonObject patched = b.deepCopy();
			patch(a.get(i), b, GSON.toJsonTree(fresh).getAsJsonObject(), patched);
			for (String name : b.keySet()) if (!b.get(name).equals(a.get(i).get(name))) assign(live, fresh, name, patched.get(name));
			found = true;
		}
		if (!found) undo.run();
		return found;
	}

	/** Puts the default back wherever {@code a} and {@code b} differ; a key the defaults don't have is taken out. */
	private static void patch(JsonObject a, JsonObject b, JsonObject defaults, JsonObject out) {
		for (String key : b.keySet()) {
			JsonElement was = a.get(key), now = b.get(key);
			if (now.equals(was)) continue;
			JsonElement d = defaults == null ? null : defaults.get(key);
			if (now.isJsonObject() && was != null && was.isJsonObject())
				patch(was.getAsJsonObject(), now.getAsJsonObject(), d != null && d.isJsonObject() ? d.getAsJsonObject() : null, out.getAsJsonObject(key));
			else if (d != null) out.add(key, d.deepCopy());
			else out.remove(key);
		}
	}

	private static void assign(Object live, Object fresh, String name, JsonElement value) {
		for (Class<?> type = live.getClass(); type != Object.class; type = type.getSuperclass()) {
			try {
				Field f = type.getDeclaredField(name);
				f.setAccessible(true);
				f.set(live, value == null ? f.get(fresh) : GSON.fromJson(value, f.getGenericType()));
				return;
			} catch (NoSuchFieldException e) {
				// declared higher up
			} catch (Exception e) {
				throw new IllegalStateException("Couldn't reset " + name, e);
			}
		}
	}

	private static Map<Setting<?>, String> settings() {
		Map<Setting<?>, String> out = new IdentityHashMap<>();
		for (Feature feature : Features.all()) {
			out.put(feature.enabledSetting(), String.valueOf(feature.enabledSetting().save()));
			for (Setting<?> s : feature.settings()) out.put(s, String.valueOf(s.save()));
		}
		return out;
	}
}
