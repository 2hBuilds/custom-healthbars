package com.customhealthbars;

/** The hitpoints a monster can have left: every whole value from {@code low} to {@code high}. */
final class HpRange
{
	final int low;
	final int high;

	HpRange(int low, int high)
	{
		this.low = low;
		this.high = high;
	}

	/**
	 * The range the game's health bar allows. The server sends {@code ratio = 1 + (scale - 1) * hp / max} (integer
	 * division), or 0 at 0 HP; this inverts it the way RuneLite's Opponent Information does. With no bar yet (ratio
	 * below 0) the monster can have anything from 1 to its max.
	 */
	static HpRange fromBar(int ratio, int scale, int max)
	{
		if (ratio == 0)
		{
			return new HpRange(0, 0);
		}
		if (ratio < 0 || scale <= 0)
		{
			return new HpRange(1, max);
		}
		int low = 1;
		int high = max;
		if (scale > 1)
		{
			if (ratio > 1)
			{
				// ratio 1 is special: hp 0 forces ratio 0 rather than 1
				low = (max * (ratio - 1) + scale - 2) / (scale - 1);
			}
			high = Math.min(max, (max * ratio - 1) / (scale - 1));
		}
		return new HpRange(Math.max(1, low), Math.max(1, high));
	}

	@Override
	public boolean equals(Object other)
	{
		if (!(other instanceof HpRange))
		{
			return false;
		}
		final HpRange range = (HpRange) other;
		return range.low == low && range.high == high;
	}

	@Override
	public int hashCode()
	{
		return low * 31 + high;
	}

	@Override
	public String toString()
	{
		return "[" + low + "," + high + "]";
	}
}
