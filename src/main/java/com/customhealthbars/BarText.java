package com.customhealthbars;

/**
 * The text of the number beside a bar: pure, no client. The percent is the hitpoints over the max, rounded down, but
 * at least 1 while the monster has any hitpoints and 100 only when it has its max.
 *
 * <p>Choice: a max of 0 or less (never made by the tracker) gives a percent of 0 for no hitpoints and 100 otherwise.
 */
final class BarText
{
	private BarText()
	{
	}

	/** The text for the mode; null for {@code OFF} or no values. */
	static String of(BarValues v, BarNumber mode)
	{
		if (v == null || mode == null)
		{
			return null;
		}
		switch (mode)
		{
			case HP:
				return String.valueOf(v.hp);
			case HP_AND_MAX:
				return v.hp + "/" + v.max;
			case PERCENT:
				return percent(v) + "%";
			case HP_AND_PERCENT:
				return v.hp + " (" + percent(v) + "%)";
			default:
				return null;
		}
	}

	/**
	 * The number on the top boss bar: {@code OFF} and {@code HP_AND_MAX} give the game's own form, {@code "hp / max"};
	 * the other modes as {@link #of}; null for no values.
	 */
	static String top(BarValues v, BarNumber mode)
	{
		if (v == null)
		{
			return null;
		}
		if (mode == BarNumber.OFF || mode == BarNumber.HP_AND_MAX)
		{
			return v.hp + " / " + v.max;
		}
		return of(v, mode);
	}

	private static int percent(BarValues v)
	{
		if (v.hp >= v.max)
		{
			return v.hp > 0 ? 100 : 0;
		}
		final int pct = (int) (v.hp * 100L / v.max);
		return v.hp > 0 ? Math.max(1, pct) : 0;
	}
}
