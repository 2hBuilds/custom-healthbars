package com.customhealthbars;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

/**
 * One monster's damage still on its way: an entry per attack, oldest first. The player's own hitsplats on the monster
 * use the oldest entry up (one attack can land as several hitsplats); an entry is gone once its low end has landed.
 * An entry nothing landed on within {@link #DROP_AFTER} ticks is dropped.
 */
final class InFlight
{
	static final int DROP_AFTER = 8;

	/** One attack: the damage it can be, and the XP reading it came from (to learn from when it lands). */
	static final class Entry
	{
		int low;
		int high;
		/** The damage as read, before anything landed. */
		final int readLow;
		final int readHigh;
		final int firedTick;
		final int xpDelta;
		/** The bonus steps the reading used. */
		final long ks;
		/** The hidden-tenths states before the reading. */
		final int statesBefore;
		/** Which Hitpoints XP drop of the session it was. */
		final int dropSeq;
		boolean touched;
		/** Damage surely on its way from a split total: it never teaches and is never odd. */
		boolean quiet;

		Entry(DamageRange range, int firedTick, int xpDelta, long ks, int statesBefore, int dropSeq, boolean touched)
		{
			this.low = range.low;
			this.high = range.high;
			this.readLow = range.low;
			this.readHigh = range.high;
			this.firedTick = firedTick;
			this.xpDelta = xpDelta;
			this.ks = ks;
			this.statesBefore = statesBefore;
			this.dropSeq = dropSeq;
			this.touched = touched;
		}
	}

	/** What one hitsplat did to the ledger. */
	static final class Landing
	{
		/** The attack this one hitsplat settled whole, when it can teach (the only entry, nothing landed before). */
		final Entry settled;
		/** The landing did not fit the reading: a second hitsplat on one attack, or more than its high end. */
		final boolean odd;
		/** The only attack on its way, when this is the first hitsplat on it, whatever its number; null otherwise. */
		final Entry only;

		Landing(Entry settled, boolean odd, Entry only)
		{
			this.settled = settled;
			this.odd = odd;
			this.only = only;
		}
	}

	private static final Landing NOTHING = new Landing(null, false, null);

	private final Deque<Entry> entries = new ArrayDeque<>();

	/** A new attack; {@code learnable} is false when part of it has already been taken off. */
	void add(DamageRange range, int tick, int xpDelta, long ks, int statesBefore, int dropSeq, boolean learnable)
	{
		if (range.low > 0)
		{
			entries.addLast(new Entry(range, tick, xpDelta, ks, statesBefore, dropSeq, !learnable));
		}
	}

	/** A quiet entry: damage surely on its way from a total shared with other monsters; only when {@code low > 0}. */
	void addSure(DamageRange range, int tick)
	{
		if (range.low > 0)
		{
			final Entry entry = new Entry(range, tick, 0, 0L, XpCarry.ALL, 0, false);
			entry.quiet = true;
			entries.addLast(entry);
		}
	}

	/** One of the player's own hitsplats landed: it uses the oldest entry up. */
	Landing land(int amount)
	{
		if (entries.isEmpty())
		{
			return NOTHING;
		}
		final Entry first = entries.peekFirst();
		final boolean odd = !first.quiet && (first.touched || amount > first.high);
		final Entry only = !first.quiet && entries.size() == 1 && !first.touched ? first : null;
		final Entry settled = only != null && amount >= first.low ? first : null;
		int rest = Math.max(0, amount);
		while (!entries.isEmpty())
		{
			final Entry entry = entries.peekFirst();
			entry.touched = true;
			final int take = rest;
			final int oldHigh = entry.high;
			entry.low -= take;
			entry.high -= take;
			if (entry.low > 0)
			{
				break;
			}
			entries.removeFirst();
			rest = Math.max(0, take - oldHigh);
			if (rest == 0)
			{
				break;
			}
		}
		return only == null && !odd ? NOTHING : new Landing(settled, odd, only);
	}

	/** Drops every entry fired {@link #DROP_AFTER} or more ticks before {@code now}; true if any went. */
	boolean expire(int now)
	{
		boolean dropped = false;
		final Iterator<Entry> it = entries.iterator();
		while (it.hasNext())
		{
			if (now - it.next().firedTick >= DROP_AFTER)
			{
				it.remove();
				dropped = true;
			}
		}
		return dropped;
	}

	int lowSum()
	{
		int sum = 0;
		for (Entry entry : entries)
		{
			sum += Math.max(0, entry.low);
		}
		return sum;
	}

	/** The high ends of the entries, added up: the most the attacks in flight can take. */
	int highSum()
	{
		int sum = 0;
		for (Entry entry : entries)
		{
			sum += Math.max(0, entry.high);
		}
		return sum;
	}

	boolean isEmpty()
	{
		return entries.isEmpty();
	}

	/** The tick the newest attack was fired; only asked when not empty. */
	int lastFiredTick()
	{
		return entries.peekLast().firedTick;
	}

	void clear()
	{
		entries.clear();
	}
}
