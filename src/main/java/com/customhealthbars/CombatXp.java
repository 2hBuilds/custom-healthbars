package com.customhealthbars;

/**
 * The combat skills' XP as a second reading of a hit. Ranged and melee give 4 XP per damage (times the monster's bonus)
 * in one skill, or 2 + 2 on longrange, or 1.33 in each of three on controlled - so the Attack, Strength, Defence and
 * Ranged XP of the tick together are about 4 per damage, steps far wider than the tenths that blur the Hitpoints XP.
 * A damage fits when some style and some bonus step can give the visible total, each skill rounded either way.
 * A powered staff (trident and the like) is read the same way: 2 Magic XP per damage and no base XP.
 */
final class CombatXp
{
	private CombatXp()
	{
	}

	/** Whether a hit of {@code damage} can show as {@code combatDelta} Attack + Strength + Defence + Ranged XP. */
	static boolean fits(int combatDelta, int damage, long ks)
	{
		for (int k = 0; k <= XpToDamage.MAX_K; k++)
		{
			if ((ks & (1L << k)) == 0)
			{
				continue;
			}
			// one skill: 40 tenths per damage
			if (within(combatDelta, 1, (int) ((long) damage * (40 + k))))
			{
				return true;
			}
			// two skills (longrange): 20 tenths each
			if (within(combatDelta, 2, (int) (20L * damage * (40 + k) / 40)))
			{
				return true;
			}
			// three skills (controlled): 13.3 or 40/3 tenths each
			if (within(combatDelta, 3, XpToDamage.hitpointsTenths133(damage, k))
				|| within(combatDelta, 3, XpToDamage.hitpointsTenths40(damage, k)))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether a hit of {@code damage} can show as {@code magicDelta} Magic XP from a powered staff: 20 tenths per damage
	 * times the bonus, no base. A spell's base XP (5.5 or more) puts a spell's XP at least 2 damage above any hit the
	 * Hitpoints XP allows, as long as the bonus is known and at most k 20 - the plugin reads it only then.
	 */
	static boolean fitsPoweredStaff(int magicDelta, int damage, long ks)
	{
		for (int k = 0; k <= XpToDamage.MAX_K; k++)
		{
			if ((ks & (1L << k)) != 0 && within(magicDelta, 1, (int) (20L * damage * (40 + k) / 40)))
			{
				return true;
			}
		}
		return false;
	}

	/** Whether {@code skills} skills earning {@code tenthsEach} can show {@code visible} in all, each rounded down or up. */
	private static boolean within(int visible, int skills, int tenthsEach)
	{
		final int low = skills * (tenthsEach / 10);
		final int high = skills * ((tenthsEach + 9) / 10);
		return visible >= low && visible <= high;
	}
}
