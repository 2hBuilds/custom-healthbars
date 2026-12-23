package com.customhealthbars;

/**
 * The arithmetic of one attack that hits several monsters (an ice barrage, a Venator shot): the XP is one total for all
 * hits, so only bounds of that total are known. No client here. Each hit gives {@code floor(d x (40 + k) / 3)} tenths
 * of Hitpoints XP, so a sum of hits loses under one tenth per hit.
 *
 * <p>Choice: a {@code states} set of 0 is read as every state (the plugin never passes one).
 */
final class MultiHit
{
	/** {@link #sure}'s answer when a cap it needs is unknown. */
	static final int NONE = Integer.MIN_VALUE;

	private MultiHit()
	{
	}

	/** The least total damage the Hitpoints XP allows: the largest leftover and the largest bonus step. */
	static int lowTotal(int hitpointsXp, int states, int kMax)
	{
		final int largest = 31 - Integer.numberOfLeadingZeros(all(states));
		final long top = 3L * (10L * hitpointsXp - largest);
		if (top <= 0)
		{
			return 0;
		}
		final long divisor = 40 + kMax;
		return (int) ((top + divisor - 1) / divisor);
	}

	/** The most total damage the Hitpoints XP allows: the smallest leftover, the smallest step, {@code hits} hits. */
	static int highTotal(int hitpointsXp, int states, int kMin, int hits)
	{
		final int smallest = Integer.numberOfTrailingZeros(all(states));
		final long top = 3L * (10L * hitpointsXp + 9 - smallest) + 2L * hits;
		return (int) Math.max(0, top / (40 + kMin));
	}

	/** The total when a skill's XP is {@code base} plus {@code perDamage} a damage and divides exactly, else -1. */
	static int exactTotal(int skillXp, int base, int perDamage)
	{
		if (skillXp < base || (skillXp - base) % perDamage != 0)
		{
			return -1;
		}
		return (skillXp - base) / perDamage;
	}

	/**
	 * Whether the Magic XP can be an ice barrage doing a total from {@code low} to {@code high}: 52 XP and 2 per damage,
	 * the bonus on the damage only or on the whole cast.
	 */
	static boolean fitsIceBarrage(int magicXp, int low, int high, int k)
	{
		for (int d = low; d <= high; d++)
		{
			if (XpToDamage.shows(520 + 20 * d * (40 + k) / 40, magicXp)
				|| XpToDamage.shows((520 + 20 * d) * (40 + k) / 40, magicXp))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The damage surely on {@code monster}: the total's low end less the most every hit on another monster can take
	 * ({@code hitMonster[h]} is the monster of hit h, {@code cap} each monster's highest HP, -1 unknown), or
	 * {@link #NONE} when one of those caps is unknown.
	 */
	static int sure(int totalLow, int[] hitMonster, int[] cap, int monster)
	{
		long sure = totalLow;
		for (int hit : hitMonster)
		{
			if (hit == monster)
			{
				continue;
			}
			if (cap[hit] < 0)
			{
				return NONE;
			}
			sure -= cap[hit];
		}
		return (int) Math.max(Integer.MIN_VALUE + 1L, sure);
	}

	private static int all(int states)
	{
		return states == 0 ? XpCarry.ALL : states;
	}
}
