package dev.zenith.storage;

/** Short messages for the storage views, shown as Zenith toasts. */
final class Toast {
	private Toast() {
	}

	static void info(String title, String detail) {
		dev.zenith.ui.Toasts.show("§d" + title + " §7" + detail, false);
	}

	static void warn(String title, String detail) {
		dev.zenith.ui.Toasts.show("§e" + title + " §7" + detail, false);
	}
}
