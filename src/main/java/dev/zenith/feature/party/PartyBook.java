package dev.zenith.feature.party;

import com.google.gson.*;
import dev.zenith.Zenith;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Saved setups, your own tags and the players you've hidden, in config/zenith/parties.json. */
public final class PartyBook {
	private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
	private static final ExecutorService DISK = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Zenith parties").factory());
	static Path file = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("parties.json");
	private static PartyBook book;

	public List<Listing> presets = new ArrayList<>();
	public List<String> tags = new ArrayList<>();
	public Set<String> hidden = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
	/** What the host page was last filled in with. */
	public Listing draft;
	/** Set once the Orion setup has been offered, so it comes to older saves once and stays gone if deleted. */
	public boolean orionAdded;

	public static PartyBook get() {
		if (book == null) book = read(file);
		return book;
	}

	static PartyBook read(Path from) {
		PartyBook b = null;
		boolean there = Files.exists(from);
		try {
			if (there) b = JSON.fromJson(Files.readString(from), PartyBook.class);
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the saved parties, so they start over; the old file is kept beside it", e);
			try {
				Files.copy(from, from.resolveSibling("parties.json.bad"), StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception ignored) {
			}
		}
		if (b == null) {
			b = new PartyBook();
			b.presets.addAll(starters());
		}
		if (b.presets == null) b.presets = new ArrayList<>();
		b.presets.removeIf(Objects::isNull);
		if (!b.orionAdded) {
			if (b.presets.stream().noneMatch(p -> p != null && p.type == PartyType.ORION))
				b.presets.addAll(starters().stream().filter(p -> p.type == PartyType.ORION).toList());
			b.orionAdded = true;
		}
		b.presets.forEach(Listing::clean);
		if (b.tags == null) b.tags = new ArrayList<>();
		b.tags.removeIf(t -> !PartyTags.valid(t));
		var hidden = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		if (b.hidden != null) for (String h : b.hidden) if (h != null) hidden.add(h);
		b.hidden = hidden;
		b.draft = b.draft == null ? Listing.of(PartyType.GOLDEN) : b.draft.clean();
		return b;
	}

	/** One ready setup per type, so hosting takes a single click from the start. */
	static List<Listing> starters() {
		List<Listing> out = new ArrayList<>();
		Object[][] made = {
			{PartyType.GOLDEN, "Golden Dragons", "Everyone places, everyone loots.", 45, "dps,eyes_split,ready_now,golden_droplet"},
			{PartyType.DRAGONS, "Dragon Grind", "Back to back dragons.", 40, "eyes_split,dragon_armor,back_to_back"},
			{PartyType.ANCIENT, "Ancient Dragons", "", 50, "dps,experienced,own_drops"},
			{PartyType.WARDEN, "Rift Wardens", "Killing wardens in the Rift.", 50, "dps,defender_killer,warden_heart,own_drops"},
			{PartyType.DISTURBED, "Disturbed", "", 45, "dps,mob_clearer,handle_hunt"},
			{PartyType.WORMHOLE, "Wormhole Mining", "Mining until it closes.", 30, "miner,mining,stay_together,chill"},
			{PartyType.CORE, "Core Rush", "We mine for the wormhole, warp in, break the core and leave.", 30, "pleader,miner,core_rush,everyone_leaves_after"},
			{PartyType.ORION, "Ophion", "Legendary Ladon or better to hit Ophion.", 50, "need_legendary_ladon,ophion,ophion_hunter"}};
		for (Object[] m : made) {
			Listing l = Listing.of((PartyType) m[0]);
			l.title = (String) m[1];
			l.note = (String) m[2];
			l.need = l.type.need;
			l.level = (int) m[3];
			l.tags = new ArrayList<>(List.of(((String) m[4]).split(",")));
			out.add(l.clean());
		}
		return out;
	}

	/** Deletes one of your own tags, everywhere it was used. */
	void forget(String tag) {
		tags.remove(tag);
		for (Listing l : presets) l.tags.remove(tag);
		if (draft != null) draft.tags.remove(tag);
	}

	/** Saves a setup under its name, over an older one with the same name and type. */
	public boolean keep(Listing l) {
		Listing made = l.copy().clean();
		for (int i = 0; i < presets.size(); i++) {
			Listing p = presets.get(i);
			if (p.type != made.type || !p.name().equalsIgnoreCase(made.name())) continue;
			presets.set(i, made);
			save();
			return false;
		}
		presets.addFirst(made);
		save();
		return true;
	}

	public static void save() {
		if (book == null) return;
		String text = JSON.toJson(book);
		Path to = file;
		DISK.execute(() -> write(to, text));
	}

	static void write(Path to, String text) {
		try {
			Files.createDirectories(to.getParent());
			Path part = to.resolveSibling(to.getFileName() + ".tmp");
			Files.writeString(part, text);
			Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save your parties", e);
		}
	}
}
