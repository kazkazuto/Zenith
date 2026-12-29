package dev.zenith.core;

/** Whether this account may use the staff tools. The add-on that has them says who, so with no add-on it's no one. */
public final class Staff {
	private Staff() {
	}

	/** For the tests: counts as staff whatever the account. */
	public static boolean force;

	public static boolean is() {
		return !Gate.locked() && (force || dev.zenith.api.Ext.staff());
	}
}
