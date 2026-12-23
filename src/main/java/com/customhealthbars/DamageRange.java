package com.customhealthbars;

/** The damages an XP drop could stand for: every whole damage from {@code low} to {@code high}, both included. */
final class DamageRange
{
	final int low;
	final int high;

	DamageRange(int low, int high)
	{
		this.low = low;
		this.high = high;
	}

	@Override
	public boolean equals(Object other)
	{
		if (!(other instanceof DamageRange))
		{
			return false;
		}
		final DamageRange range = (DamageRange) other;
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
