package com.customhealthbars;

import java.util.Arrays;

/**
 * One monster's hitpoints, tracked from the player's own side: its max, less the damage seen landing, plus heals, and
 * the one thing nobody sees, its own regeneration. A monster heals 1 HP on a steady clock of its own: every tick x
 * with {@code x mod P == phase}, for a period P nobody knows (here 10 to 200) and a phase nobody knows. Every
 * reading of the health bar rules clock positions out (a clock that would put the monster outside the bar's range is
 * not its clock), so the HP is never a single number but a spread, and {@link #high} answers with the highest HP that
 * is likely enough: the one only a chance of at most {@link #UNSEEN_HEAL_BOUND} of the clock weight lies above.
 *
 * <p>Choice: {@code high} asked for a tick before the first damage counts from the first damage (nothing heals
 * before it). Choice: a heal or damage while no clock is possible changes only {@code base}; the monster stays
 * unreadable until it is forgotten.
 */
final class NpcHp
{
	/** Ticks with no damage, heal or reading after which the tracking goes back to a new monster. */
	static final int FORGET_AFTER = 50;

	/** The fastest healing clock allowed: one HP per this many ticks. */
	static final int MIN_PERIOD = 10;

	/** The slowest healing clock allowed. */
	static final int MAX_PERIOD = 200;

	/** An attack's damage lands within this many ticks of its XP. */
	static final int LANDS_WITHIN = 4;

	/** The chance of an unseen heal above the answer of {@link #high} is at most this. */
	static final double UNSEEN_HEAL_BOUND = 0.15;

	private static final int PERIODS = MAX_PERIOD - MIN_PERIOD + 1;

	/** The first bit of each period's phases in {@link #possible}, indexed by period - MIN_PERIOD. */
	private static final int[] OFFSET = new int[PERIODS + 1];

	static
	{
		for (int p = 0; p < PERIODS; p++)
		{
			OFFSET[p + 1] = OFFSET[p] + MIN_PERIOD + p;
		}
	}

	private final int max;
	/** The HP if the monster had never healed; it may go below 0. */
	private int base;
	private boolean damaged;
	private int first;
	/** One bit for each (period, phase): the clock is still possible. */
	private final long[] possible = new long[(OFFSET[PERIODS] + 63) / 64];
	/** The possible clocks of each period. */
	private final int[] left = new int[PERIODS];
	private boolean never;
	private boolean unreadable;
	private int last;
	private boolean read;
	/** The periods its type may have, by index (0, 10 to 200); null: every period. Never changed here. */
	private boolean[] allowed;
	/** Nothing but what the bar showed has happened to it, from a full-HP start. */
	private boolean clean = true;
	/** The allowed clocks could not hold it: from then on every clock weighs. */
	private boolean contradicted;

	private int cachedUntil;
	private int cachedHigh;
	private boolean cached;
	private double[] mass = new double[8];

	NpcHp(int max, int now)
	{
		this.max = max;
		restart(now);
	}

	/** A new monster: full HP, never damaged, every clock possible. */
	private void restart(int now)
	{
		base = max;
		damaged = false;
		first = 0;
		unreadable = false;
		read = false;
		last = now;
		everythingPossible();
	}

	private void everythingPossible()
	{
		never = true;
		Arrays.fill(possible, -1L);
		for (int p = 0; p < PERIODS; p++)
		{
			left[p] = MIN_PERIOD + p;
		}
		cached = false;
	}

	private boolean isPossible(int p, int phase)
	{
		final int bit = OFFSET[p] + phase;
		return (possible[bit >> 6] & (1L << (bit & 63))) != 0;
	}

	private void rule(int p, int phase)
	{
		final int bit = OFFSET[p] + phase;
		possible[bit >> 6] &= ~(1L << (bit & 63));
		left[p]--;
	}

	/** The periods the monster's type may have (null: every period), kept by reference. */
	void allow(boolean[] allowed)
	{
		this.allowed = allowed;
		cached = false;
	}

	/** Whether the monster did not fit what was learnt about its type. */
	boolean contradicted()
	{
		return contradicted;
	}

	/** The heals of a clock in the ticks after the first damage up to {@code t}. */
	private int count(int t, int period, int phase)
	{
		return Math.floorDiv(t - phase, period) - Math.floorDiv(first - phase, period);
	}

	/**
	 * A heal on a tick at full HP is lost in the game while the clock still counts it: when the fastest clock could
	 * have ticked more often than the monster had HP missing, the life teaches nothing.
	 */
	private void loseCleanIfAHealMayBeLost(int now)
	{
		if (damaged && base + (now - first + MIN_PERIOD - 1) / MIN_PERIOD > max)
		{
			clean = false;
		}
	}

	/** Damage seen landing, the player's or not. */
	void damage(int amount, int now)
	{
		loseCleanIfAHealMayBeLost(now);
		base -= Math.max(0, amount);
		last = now;
		if (!damaged && base < max)
		{
			damaged = true;
			first = now;
		}
		cached = false;
	}

	void heal(int amount, int now)
	{
		loseCleanIfAHealMayBeLost(now);
		base = Math.min(max, base + Math.max(0, amount));
		if (base >= max)
		{
			clean = false;
		}
		last = now;
		cached = false;
	}

	/** A fresh reading of the health bar. */
	void read(HpRange bar, int now)
	{
		last = now;
		read = true;
		cached = false;
		if (unreadable)
		{
			return;
		}
		if (base > bar.high)
		{
			// damage nobody saw: start again from what the bar shows
			clean = false;
			base = bar.high;
			everythingPossible();
			damaged = base < max;
			first = now;
			return;
		}
		if (!damaged)
		{
			return;
		}
		boolean any = false;
		if (never)
		{
			final int hp = Math.min(max, base);
			if (hp < bar.low || hp > bar.high)
			{
				never = false;
			}
			else
			{
				any = true;
			}
		}
		for (int p = 0; p < PERIODS; p++)
		{
			if (left[p] == 0)
			{
				continue;
			}
			final int period = MIN_PERIOD + p;
			for (int phase = 0; phase < period; phase++)
			{
				if (!isPossible(p, phase))
				{
					continue;
				}
				final int hp = Math.min(max, base + count(now, period, phase));
				if (hp < bar.low || hp > bar.high)
				{
					rule(p, phase);
				}
				else
				{
					any = true;
				}
			}
		}
		if (!any)
		{
			unreadable = true;
			clean = false;
		}
	}

	/**
	 * The game itself says the HP to the point (its boss bar): whatever was counted, this is the start from here on. The
	 * life then teaches nothing about the type's healing.
	 */
	void exact(int hp, int now)
	{
		last = now;
		read = true;
		clean = false;
		unreadable = false;
		base = Math.max(0, Math.min(max, hp));
		damaged = base < max;
		first = now;
		everythingPossible();
	}

	/** Once a tick: a monster not touched for a while is a new one. */
	void quiet(int now)
	{
		if (now - last > FORGET_AFTER)
		{
			restart(now);
			clean = false;
		}
	}

	boolean hasReading()
	{
		return read;
	}

	/** Whether the count can still be trusted: false once healing no clock allows was seen. */
	boolean readable()
	{
		return !unreadable;
	}

	/**
	 * The highest HP the monster can have up to tick {@code until}, within the bound: every possible clock weighs
	 * 1 / P and "never heals" weighs 1; the answer is the base plus the largest heal count that no more than
	 * {@link #UNSEEN_HEAL_BOUND} of the weight reaches above.
	 */
	int high(int until)
	{
		if (unreadable)
		{
			return max;
		}
		if (!damaged)
		{
			return Math.max(0, Math.min(max, base));
		}
		final int at = Math.max(until, first);
		if (cached && cachedUntil == at)
		{
			return cachedHigh;
		}
		final int size = (at - first) / MIN_PERIOD + 2;
		if (mass.length < size)
		{
			mass = new double[Math.max(size, mass.length * 2)];
		}
		boolean use = allowed != null && !contradicted;
		weigh(at, size, use);
		if (use && total == 0.0)
		{
			// what was learnt about the type does not fit this monster: every clock weighs, as before
			contradicted = true;
			weigh(at, size, false);
		}
		int n = top;
		double above = 0.0;
		while (n >= 1 && above + mass[n] <= UNSEEN_HEAL_BOUND * total)
		{
			above += mass[n];
			n--;
		}
		cachedUntil = at;
		cachedHigh = Math.max(0, Math.min(max, base + n));
		cached = true;
		return cachedHigh;
	}

	private double total;
	private int top;

	/** Fills {@link #mass}, {@link #total} and {@link #top}: the weight of each heal count at tick {@code at}. */
	private void weigh(int at, int size, boolean onlyAllowed)
	{
		Arrays.fill(mass, 0, size, 0.0);
		total = 0.0;
		top = 0;
		if (never && (!onlyAllowed || allowed[0]))
		{
			mass[0] += 1.0;
			total += 1.0;
		}
		for (int p = 0; p < PERIODS; p++)
		{
			if (left[p] == 0 || onlyAllowed && !allowed[MIN_PERIOD + p])
			{
				continue;
			}
			final int period = MIN_PERIOD + p;
			final double weight = 1.0 / period;
			for (int phase = 0; phase < period; phase++)
			{
				if (isPossible(p, phase))
				{
					final int n = count(at, period, phase);
					mass[n] += weight;
					total += weight;
					if (n > top)
					{
						top = n;
					}
				}
			}
		}
	}

	/**
	 * At the death: the periods this life rules out (201 flags), or null when the life teaches nothing - it is not
	 * clean, unreadable, never damaged, still above 0 on its own tally, or no period explains it. A period fits when
	 * one of its clocks is still possible and gives exactly the heals the tally needs to reach 0.
	 */
	boolean[] verdict(int now)
	{
		loseCleanIfAHealMayBeLost(now);
		if (!clean || unreadable || !damaged || base > 0)
		{
			return null;
		}
		final int heals = -base;
		final boolean[] ruledOut = new boolean[MAX_PERIOD + 1];
		boolean any = false;
		if (never && heals == 0)
		{
			any = true;
		}
		else
		{
			ruledOut[0] = true;
		}
		for (int p = 0; p < PERIODS; p++)
		{
			final int period = MIN_PERIOD + p;
			boolean fits = false;
			if (left[p] > 0)
			{
				for (int phase = 0; phase < period && !fits; phase++)
				{
					fits = isPossible(p, phase) && count(now, period, phase) == heals;
				}
			}
			ruledOut[period] = !fits;
			any |= fits;
		}
		return any ? ruledOut : null;
	}

	/** The lowest HP the monster can have at tick {@code now}: the least heal any possible clock gives. */
	int low(int now)
	{
		if (unreadable)
		{
			return 0;
		}
		if (!damaged)
		{
			return Math.max(0, Math.min(max, base));
		}
		int least = never ? 0 : Integer.MAX_VALUE;
		for (int p = 0; p < PERIODS && least > 0; p++)
		{
			if (left[p] == 0)
			{
				continue;
			}
			final int period = MIN_PERIOD + p;
			for (int phase = 0; phase < period; phase++)
			{
				if (isPossible(p, phase))
				{
					least = Math.min(least, count(Math.max(now, first), period, phase));
				}
			}
		}
		return Math.max(0, Math.min(max, base + least));
	}
}
