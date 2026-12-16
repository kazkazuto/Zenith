package dev.zenith.api;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Where an add-on plugs into Zenith. Everything has a harmless default, so Zenith works the same with nothing
 * plugged in. The add-on fills these in once, when it starts.
 */
public final class Ext {
	private Ext() {
	}

	private static BooleanSupplier freecam = () -> false, nicked = () -> false;
	private static BooleanSupplier freecamHand = () -> false;
	private static Predicate<String> quiet = feature -> false;
	private static Runnable freecamOff = () -> {
	};
	private static Supplier<Component> nickTag = () -> null;
	private static UnaryOperator<Component> decorate = c -> c;

	/** A pill on the status HUD: shown while {@code label} gives text, unless the array list already lists {@code id}. */
	public record Pill(String id, Supplier<String> label, IntSupplier color) {
	}

	private static final List<Pill> PILLS = new ArrayList<>();

	private static BooleanSupplier staff = () -> false;
	private static final List<BiPredicate<String, String>> TEXT = new ArrayList<>();
	private static final List<String[]> HELP = new ArrayList<>();

	/** Whether this account may use the add-on's tools. */
	public static void staff(BooleanSupplier s) {
		staff = s;
	}

	public static boolean staff() {
		return staff.getAsBoolean();
	}

	/** A "/z <words>" the add-on understands when it's typed with capitals the command tree doesn't match. Gets the lower-cased and the raw text; true when it took it. */
	public static void text(BiPredicate<String, String> h) {
		TEXT.add(h);
	}

	public static boolean text(String lower, String raw) {
		for (BiPredicate<String, String> h : TEXT) if (h.test(lower, raw)) return true;
		return false;
	}

	/** A line for /z help, shown only to those the add-on says may see it. */
	public static void help(String command, String what) {
		HELP.add(new String[]{command, what});
	}

	public static List<String[]> help() {
		return HELP;
	}

	/** The pages an add-on adds to the settings menu, and the title of the sidebar section that holds them. */
	public static final int MAX_PAGES = 6;
	private static final List<ExtPage> PAGES = new ArrayList<>();
	private static String pageGroup = "";

	public static void pageGroup(String title) {
		pageGroup = title;
	}

	public static String pageGroup() {
		return pageGroup;
	}

	public static void page(ExtPage p) {
		if (PAGES.size() < MAX_PAGES) PAGES.add(p);
	}

	public static List<ExtPage> pages() {
		return PAGES;
	}

	private static BiFunction<String, JsonObject, Screen> profileScreen = (name, root) -> null;
	private static UnaryOperator<String> realName = typed -> null;

	/** A profile screen of the add-on's own, for a player's profile data; null to show the usual one. */
	public static void profileScreen(BiFunction<String, JsonObject, Screen> f) {
		profileScreen = f;
	}

	public static Screen profileScreen(String name, JsonObject root) {
		return profileScreen.apply(name, root);
	}

	/** The real name behind a nick, or null. */
	public static void realName(UnaryOperator<String> f) {
		realName = f;
	}

	public static String realName(String typed) {
		return realName.apply(typed);
	}

	public static void freecam(BooleanSupplier active, Runnable off) {
		freecam = active;
		freecamOff = off;
	}

	/** Whether freecam wants your hand and held item drawn. */
	public static void freecamHand(BooleanSupplier s) {
		freecamHand = s;
	}

	public static boolean freecamHand() {
		return freecamHand.getAsBoolean();
	}

	public static void nicked(BooleanSupplier s) {
		nicked = s;
	}

	public static void nickTag(Supplier<Component> s) {
		nickTag = s;
	}

	public static void decorate(UnaryOperator<Component> f) {
		decorate = f;
	}

	public static void pill(Pill p) {
		PILLS.add(p);
	}

	public static boolean freecam() {
		return freecam.getAsBoolean();
	}

	/** Leaves freecam when it's on. */
	public static void freecamOff() {
		freecamOff.run();
	}

	/** Whether this automatic feature ("clicker", "autogg", "autow" or "chat") should hold back right now. */
	public static boolean quiet(String feature) {
		return quiet.test(feature);
	}

	public static void quiet(Predicate<String> p) {
		quiet = p;
	}

	private static final List<Runnable> WAITING = new ArrayList<>();
	private static boolean ready;

	/** Runs once Zenith's features exist and their settings are loaded; at once if they already are. */
	public static void onReady(Runnable r) {
		if (ready) r.run();
		else WAITING.add(r);
	}

	public static void ready() {
		ready = true;
		WAITING.forEach(Runnable::run);
		WAITING.clear();
	}

	private static final List<Runnable> SAVES = new ArrayList<>();

	/** Runs whenever Zenith saves its settings, so an add-on can save its own with them. */
	public static void onSave(Runnable r) {
		SAVES.add(r);
	}

	public static void saved() {
		SAVES.forEach(Runnable::run);
	}

	public static boolean nicked() {
		return nicked.getAsBoolean();
	}

	public static Component nickTag() {
		return nickTag.get();
	}

	public static Component decorate(Component name) {
		return decorate.apply(name);
	}

	public static List<Pill> pills() {
		return PILLS;
	}
}
