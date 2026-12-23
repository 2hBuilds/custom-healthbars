package com.customhealthbars;

/**
 * Where a bar's sections end, in pixels: the game's own ratio rule with the bar's width in place of the scale. The
 * health ends at {@link #health}; the chip (the damage surely on its way) is the {@link #chip} pixels left of it, and
 * the part more that MAY be lost the {@link #unsure} pixels left of the chip.
 */
final class BarPixels
{
	private BarPixels()
	{
	}

	/** The x where {@code hp} hitpoints of {@code max} end on a bar {@code width} pixels wide. */
	static int edge(int hp, int max, int width)
	{
		if (hp <= 0)
		{
			return 0;
		}
		if (hp >= max)
		{
			return width;
		}
		return 1 + (int) ((long) (width - 1) * hp / max);
	}

	/** The pixels of health from the game's ratio alone (a monster whose max HP is unknown); at least 1 above 0. */
	static int fromRatio(int ratio, int scale, int width)
	{
		if (ratio <= 0 || scale <= 0)
		{
			return 0;
		}
		if (ratio >= scale)
		{
			return width;
		}
		return Math.max(1, ratio * width / scale);
	}

	/** The pixels of health. */
	static int health(BarValues v, int width)
	{
		return edge(v.hp, v.max, width);
	}

	/** The pixels of the chip, left of the health's end; damage on its way always shows at least one pixel. */
	static int chip(BarValues v, int width)
	{
		final int health = health(v, width);
		int after = edge(v.hp - v.sure, v.max, width);
		if (v.sure > 0 && after == health && health > 0)
		{
			after = health - 1;
		}
		return health - after;
	}

	/**
	 * The pixels of the unsure part, left of the chip: from where the sure and the unsure damage together would leave
	 * the health to the chip's left end; damage that MAY land always shows at least one pixel while there is room.
	 */
	static int unsure(BarValues v, int width)
	{
		final int after = health(v, width) - chip(v, width);
		int all = Math.min(after, edge(v.hp - v.sure - v.unsure, v.max, width));
		if (v.unsure > 0 && all == after && after > 0)
		{
			all = after - 1;
		}
		return after - all;
	}

	/** The pixels of the trail right of the health: from the health's end to the end of hp plus the trail, cut at max. */
	static int trail(BarValues v, float trailHp, int width)
	{
		if (trailHp <= 0)
		{
			return 0;
		}
		final int top = (int) Math.min((long) v.max, v.hp + (long) Math.ceil(trailHp));
		return edge(top, v.max, width) - edge(v.hp, v.max, width);
	}
}
