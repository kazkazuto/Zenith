package dev.zenith.ui;

import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.TemporalAccessor;
import java.util.Locale;

/** Times the way your computer's region writes them: 9:30 PM in the US, 21:30 where that's usual. */
public final class Clock {
	private Clock() {
	}

	public static String time(TemporalAccessor when) {
		return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault(Locale.Category.FORMAT)).format(when)
				// The game's font has no narrow space.
				.replace('\u202f', ' ').replace('\u00a0', ' ');
	}
}
