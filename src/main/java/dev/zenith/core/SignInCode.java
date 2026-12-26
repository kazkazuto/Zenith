package dev.zenith.core;

import java.util.regex.Pattern;

/**
 * The sign-in codes Zenith's Worker hands out: "zenith-" and 32 hex characters. Signing in means telling Mojang
 * "I'm joining server <code>", so a code that could be a real game server's is never used, whoever sent it.
 */
public final class SignInCode {
	private static final Pattern OURS = Pattern.compile("zenith-[0-9a-f]{32}");

	private SignInCode() {
	}

	/** The code back if it's one of Zenith's; otherwise it's refused before Mojang hears of it. */
	public static String check(String code) {
		if (code == null || !OURS.matcher(code).matches()) throw new IllegalStateException("the Zenith server sent a sign-in code Zenith won't use");
		return code;
	}
}
