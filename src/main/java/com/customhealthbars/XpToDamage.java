package com.customhealthbars;

import java.util.Set;

/**
 * Hitpoints XP to damage. Every combat style earns 4/3 Hitpoints XP per damage, times the monster's bonus
 * {@code 1 + k/40}. Measured in five recorded sessions (266 of 266 attacks): a hit earns exactly
 * {@code floor(damage x (40 + k) / 3)} tenths of Hitpoints XP, and the leftover tenths carry to the next hit. The game
 * keeps XP in tenths and the client sees whole XP, so one drop can be off by one: instead of one number this gives the
 * RANGE of damages that could have produced a visible change, for every carried tenth (0-9) and every bonus k still
 * possible. An unknown bonus therefore only ever widens the range downwards: the low end comes from the largest k.
 */
final class XpToDamage
{
	/** The largest bonus step considered: x2.5, beyond any monster. */
	static final int MAX_K = 60;

	/** Every k from 0 to {@link #MAX_K}, as bits. */
	static final long ALL_KS = (1L << (MAX_K + 1)) - 1;

	/** The largest damage one tick's XP is read as. */
	static final int MAX_DAMAGE = 400;

	private XpToDamage()
	{
	}

	/** The range for a visible Hitpoints XP change, or null when no damage and bonus could give it. */
	static DamageRange range(int xpDelta, Set<Integer> bonusKs)
	{
		return range(xpDelta, mask(bonusKs));
	}

	/** The same, with the bonus set as bits (bit k set: k is possible). */
	static DamageRange range(int xpDelta, long ks)
	{
		int low = -1;
		int high = -1;
		for (int d = 0; d <= MAX_DAMAGE; d++)
		{
			if (anyConsistent(xpDelta, d, ks))
			{
				if (low < 0)
				{
					low = d;
				}
				high = d;
			}
		}
		return low < 0 ? null : new DamageRange(low, high);
	}

	/** Whether some k of the set lets a hit of {@code damage} show as {@code xpDelta}. */
	static boolean anyConsistent(int xpDelta, int damage, long ks)
	{
		for (int k = 0; k <= MAX_K; k++)
		{
			if ((ks & (1L << k)) != 0 && consistent(xpDelta, damage, k))
			{
				return true;
			}
		}
		return false;
	}

	/** Whether a hit of {@code damage} at bonus {@code k} can show as a Hitpoints XP change of {@code xpDelta}. */
	static boolean consistent(int xpDelta, int damage, int k)
	{
		return shows(hitpointsTenths40(damage, k), xpDelta);
	}

	/**
	 * Hitpoints XP in tenths, 13.3 tenths per damage, times the bonus, rounded down. Not the measured formula: kept only
	 * for {@link CombatXp}'s three-skill reading and {@link MultiTarget}'s magic check (controlled and defensive casting
	 * were not measured).
	 */
	static int hitpointsTenths133(int damage, int k)
	{
		return (int) (133L * damage * (40 + k) / 400);
	}

	/** Hitpoints XP in tenths, 40/3 tenths per damage, times the bonus, rounded down: the measured formula. */
	static int hitpointsTenths40(int damage, int k)
	{
		return (int) (40L * damage * (40 + k) / 120);
	}

	/**
	 * Whether {@code tenths} earned on top of a carried 0-9 tenths can show as {@code visible} whole XP: the visible
	 * change is the tenths rounded down or up.
	 */
	static boolean shows(int tenths, int visible)
	{
		return visible == tenths / 10 || visible == (tenths + 9) / 10;
	}

	/** A set of k as bits; values outside 0..MAX_K are ignored. */
	static long mask(Set<Integer> ks)
	{
		long mask = 0;
		for (int k : ks)
		{
			if (k >= 0 && k <= MAX_K)
			{
				mask |= 1L << k;
			}
		}
		return mask;
	}
}
