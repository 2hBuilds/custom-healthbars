package com.customhealthbars;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

/**
 * The damage that MAY be on its way to one monster, from attacks on several monsters whose total the tracker could not
 * split: an entry per attack, oldest first. Only the health bar reads it; it never calls a kill shot.
 */
final class Unsure
{
	private static final class Entry
	{
		int high;
		int hits;
		final int firedTick;

		Entry(int high, int hits, int firedTick)
		{
			this.high = high;
			this.hits = hits;
			this.firedTick = firedTick;
		}
	}

	private final Deque<Entry> entries = new ArrayDeque<>();

	/** An attack whose {@code hits} hits on this monster may take up to {@code high}; only when both are above 0. */
	void add(int high, int hits, int tick)
	{
		if (high > 0 && hits > 0)
		{
			entries.addLast(new Entry(high, hits, tick));
		}
	}

	/**
	 * One of the player's own hitsplats landed on the monster: the oldest entry loses one hit and the amount of its
	 * high, and is gone when either reaches 0.
	 */
	void land(int amount)
	{
		final Entry first = entries.peekFirst();
		if (first == null)
		{
			return;
		}
		first.hits--;
		first.high -= Math.max(0, amount);
		if (first.hits <= 0 || first.high <= 0)
		{
			entries.removeFirst();
		}
	}

	/** Drops every entry fired {@link InFlight#DROP_AFTER} or more ticks before {@code now}; true if any went. */
	boolean expire(int now)
	{
		boolean dropped = false;
		final Iterator<Entry> it = entries.iterator();
		while (it.hasNext())
		{
			if (now - it.next().firedTick >= InFlight.DROP_AFTER)
			{
				it.remove();
				dropped = true;
			}
		}
		return dropped;
	}

	int sum()
	{
		int sum = 0;
		for (Entry entry : entries)
		{
			sum += entry.high;
		}
		return sum;
	}

	void clear()
	{
		entries.clear();
	}
}
