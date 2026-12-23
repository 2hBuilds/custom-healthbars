package com.customhealthbars;

/**
 * The hidden tenths of the player's Hitpoints XP. The game keeps XP in tenths and the client sees whole XP, so the same
 * hit can show as two different whole numbers depending on the tenths left over from earlier hits. This follows the
 * leftover from drop to drop - as a set of possible states, one for each leftover of 0-9 tenths - and every landed hit
 * of known damage removes the states it rules out. Once one state is left, the XP gives the damage exactly. The same
 * idea as Raids Death Indicator's prediction tree. A state set is an int: bit {@code leftover}.
 */
final class XpCarry
{
	/** Every state: nothing known. */
	static final int ALL = (1 << 10) - 1;

	private XpCarry()
	{
	}

	/**
	 * The damages a visible change of {@code xpDelta} can stand for from these states and bonus steps, or null. With
	 * {@code combatDelta} above 0 (the tick's Attack + Strength + Defence + Ranged XP) a damage must fit that too, and
	 * with {@code staffDelta} above 0 (a powered staff's Magic XP) that.
	 */
	static DamageRange range(int xpDelta, long ks, int states, int combatDelta, int staffDelta)
	{
		int low = -1;
		int high = -1;
		for (int d = 0; d <= XpToDamage.MAX_DAMAGE; d++)
		{
			if (second(combatDelta, staffDelta, d, ks) && fits(xpDelta, d, ks, states))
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

	private static boolean fits(int xpDelta, int damage, long ks, int states)
	{
		for (int state = 0; state < 10; state++)
		{
			if ((states & (1 << state)) == 0)
			{
				continue;
			}
			for (int k = 0; k <= XpToDamage.MAX_K; k++)
			{
				if ((ks & (1L << k)) != 0 && (state + XpToDamage.hitpointsTenths40(damage, k)) / 10 == xpDelta)
				{
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * The states after a drop whose damage is not known exactly: every damage and k that fits it (and the combat XP,
	 * when given); 0 if none fits.
	 */
	static int advance(int states, int xpDelta, long ks, int combatDelta, int staffDelta)
	{
		int next = 0;
		for (int d = 0; d <= XpToDamage.MAX_DAMAGE; d++)
		{
			if (second(combatDelta, staffDelta, d, ks))
			{
				next |= settle(states, xpDelta, ks, d);
			}
		}
		return next;
	}

	/** Whether a damage fits the second readings given (each one used only above 0). */
	private static boolean second(int combatDelta, int staffDelta, int damage, long ks)
	{
		return (combatDelta <= 0 || CombatXp.fits(combatDelta, damage, ks))
			&& (staffDelta <= 0 || CombatXp.fitsPoweredStaff(staffDelta, damage, ks));
	}

	/** The states after a drop of known damage; 0 if the pair fits none of them (the model was off). */
	static int settle(int states, int xpDelta, long ks, int damage)
	{
		int next = 0;
		for (int state = 0; state < 10; state++)
		{
			if ((states & (1 << state)) == 0)
			{
				continue;
			}
			for (int k = 0; k <= XpToDamage.MAX_K; k++)
			{
				if ((ks & (1L << k)) == 0)
				{
					continue;
				}
				final int total = state + XpToDamage.hitpointsTenths40(damage, k);
				if (total / 10 == xpDelta)
				{
					next |= 1 << (total % 10);
				}
			}
		}
		return next;
	}
}
