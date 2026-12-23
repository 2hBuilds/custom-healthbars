package com.customhealthbars;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Every monster the player has attacked: its tracked HP, its damage in flight and whether it is slated. Keyed by NPC
 * index and world view, so the same index on a boat and on land are two monsters. No client here: the plugin feeds it
 * plain numbers on the client thread.
 */
final class DamageTracker
{
	/** Ticks a monster stays slated after its last in-flight attack is gone (lag protection). */
	static final int GRACE = 5;

	static final class State
	{
		final long key;
		int npcId;
		Integer max;
		NpcHp hp;
		final InFlight flight = new InFlight();
		/** Damage that MAY be on its way from attacks whose split is not known; only the bar reads it. */
		final Unsure unsure = new Unsure();
		/** What the bar says this tick; null when the max is unknown. */
		BarValues bar;
		int emptiedTick = Integer.MIN_VALUE / 2;
		boolean dying;
		int unmatchedTick = Integer.MIN_VALUE / 2;
		int unmatched;
		boolean slated;
		/** Whether the debug log last said "mark on" (and not yet "mark off"). */
		boolean marked;
		int hpHigh = -1;
		int lowSum;
		/** The tick of the last hitsplat of any kind on the monster. */
		int hitTick = Integer.MIN_VALUE / 2;
		/** What the monster's life taught about its type's healing speed has been taken (once in a life). */
		boolean judged;

		State(long key, int npcId, Integer max, int now, HealPeriods healing)
		{
			this.key = key;
			reset(npcId, max, now, healing);
		}

		private void reset(int npcId, Integer max, int now, HealPeriods healing)
		{
			this.npcId = npcId;
			this.max = max;
			this.hp = hpOf(npcId, max, now, healing);
			judged = false;
			flight.clear();
			unsure.clear();
			bar = null;
			dying = false;
			unmatched = 0;
			slated = false;
			marked = false;
			hpHigh = -1;
			lowSum = 0;
			hitTick = Integer.MIN_VALUE / 2;
		}
	}

	private final Map<Long, State> states = new HashMap<>();
	private boolean expired;
	private HealPeriods healing = new HealPeriods();
	private boolean healingChanged;

	/** A monster's HP tracking, told which healing periods its type may have; null when its max is unknown. */
	private static NpcHp hpOf(int npcId, Integer max, int now, HealPeriods healing)
	{
		if (max == null || max <= 0)
		{
			return null;
		}
		final NpcHp hp = new NpcHp(max, now);
		hp.allow(healing.allowed(npcId));
		return hp;
	}

	/** What is learnt about the healing speed of each monster type. */
	HealPeriods healing()
	{
		return healing;
	}

	void healing(HealPeriods healing)
	{
		this.healing = healing;
	}

	/** Whether anything learnt about healing changed since the last call. */
	boolean takeHealingChanged()
	{
		final boolean was = healingChanged;
		healingChanged = false;
		return was;
	}

	/** The key of an NPC: its world view id in the high half, its index in the low half. */
	static long key(int worldViewId, int index)
	{
		return ((long) worldViewId << 32) | (index & 0xFFFFFFFFL);
	}

	State get(long key)
	{
		return states.get(key);
	}

	Collection<State> states()
	{
		return states.values();
	}

	/** The state of a monster, made or reset when its id changed (a new phase is a new monster). */
	State state(long key, int npcId, Integer max, int now)
	{
		State state = states.get(key);
		if (state == null)
		{
			state = new State(key, npcId, max, now, healing);
			states.put(key, state);
		}
		else if (state.npcId != npcId)
		{
			state.reset(npcId, max, now, healing);
		}
		else if (state.max == null && max != null && max > 0)
		{
			// RuneLite's NPC data arrived after the first sighting
			state.max = max;
			state.hp = hpOf(npcId, max, now, healing);
		}
		return state;
	}

	/** The monster changed id (a phase): everything known about it is reset. */
	void changed(long key, int npcId, Integer max, int now)
	{
		final State state = states.get(key);
		if (state != null && state.npcId != npcId)
		{
			state.reset(npcId, max, now, healing);
		}
	}

	/**
	 * A single-target attack of the player's, read from this tick's XP. Own damage that landed on the monster this
	 * tick with nothing in flight (a melee hit lands on the tick of its XP) is taken off it first.
	 */
	void attack(long key, int npcId, Integer max, int xpDelta, DamageRange range, int now, long ks, int statesBefore,
		int dropSeq)
	{
		final State state = state(key, npcId, max, now);
		int low = range.low;
		int high = range.high;
		boolean learnable = true;
		if (state.unmatchedTick == now && state.unmatched > 0)
		{
			low -= state.unmatched;
			high -= state.unmatched;
			state.unmatched = 0;
			learnable = false;
		}
		if (low > 0)
		{
			state.flight.add(new DamageRange(low, high), now, xpDelta, ks, statesBefore, dropSeq, learnable);
		}
	}

	/**
	 * Damage surely on its way to a monster, from a total split over several monsters: {@link #attack} without a
	 * reading (the same state, the same same-tick subtraction), as a quiet entry that teaches nothing.
	 */
	void attackSure(long key, int npcId, Integer max, DamageRange range, int now)
	{
		final State state = state(key, npcId, max, now);
		int low = range.low;
		int high = range.high;
		if (state.unmatchedTick == now && state.unmatched > 0)
		{
			low -= state.unmatched;
			high -= state.unmatched;
			state.unmatched = 0;
		}
		state.flight.addSure(new DamageRange(low, high), now);
	}

	/**
	 * Damage that MAY reach a monster, from a total shared with other monsters that could not be split: kept for the
	 * bar only, never in flight, so it slates nothing.
	 */
	void attackUnsure(long key, int npcId, Integer max, int high, int hits, int now)
	{
		final State state = state(key, npcId, max, now);
		state.unsure.add(high, hits, now);
	}

	/** What one of the player's own hitsplats did. */
	static final class Hit
	{
		/** The ledger's side: an attack settled whole by it, and whether it fitted the reading. */
		final InFlight.Landing landing;
		/** It took the monster's last HP (or more): its number may be cut to the HP left, so it teaches nothing. */
		final boolean killing;

		Hit(InFlight.Landing landing, boolean killing)
		{
			this.landing = landing;
			this.killing = killing;
		}
	}

	/** One of the player's own hitsplats landed. */
	Hit ownHit(long key, int npcId, Integer max, int amount, int now)
	{
		final State state = state(key, npcId, max, now);
		boolean killing = false;
		if (state.hp != null)
		{
			// the lowest HP it can have: a hit reaching it surely took the last HP
			killing = amount >= state.hp.low(now);
			state.hp.damage(amount, now);
		}
		state.hitTick = now;
		state.unsure.land(amount);
		if (state.flight.isEmpty())
		{
			if (state.unmatchedTick != now)
			{
				state.unmatchedTick = now;
				state.unmatched = 0;
			}
			state.unmatched += Math.max(0, amount);
			return new Hit(state.flight.land(amount), killing);
		}
		final InFlight.Landing landing = state.flight.land(amount);
		if (state.flight.isEmpty())
		{
			state.emptiedTick = now;
		}
		return new Hit(landing, killing);
	}

	/** Whether any attack was dropped unlanded since the last call (the XP reading may have been off). */
	boolean takeExpired()
	{
		final boolean was = expired;
		expired = false;
		return was;
	}

	/**
	 * Damage on a monster that was not the player's own attack (poison, another player's hit): taken off the HP of a
	 * monster already tracked, and nothing else - no state is made, no entry touched, nothing learnt.
	 */
	void otherDamage(long key, int amount, int now)
	{
		final State state = states.get(key);
		if (state != null)
		{
			state.hitTick = now;
			if (state.hp != null)
			{
				state.hp.damage(amount, now);
			}
		}
	}

	void heal(long key, int amount, int now)
	{
		final State state = states.get(key);
		if (state != null)
		{
			state.hitTick = now;
			if (state.hp != null)
			{
				state.hp.heal(amount, now);
			}
		}
	}

	/** A hitsplat of any kind landed on the monster: for one already tracked, the bar is read on this tick. */
	void touched(long key, int now)
	{
		final State state = states.get(key);
		if (state != null)
		{
			state.hitTick = now;
		}
	}

	/** The game says the monster died; its life is judged in {@link #refresh}, after the tick's last hitsplat. */
	void died(long key)
	{
		final State state = states.get(key);
		if (state != null)
		{
			state.dying = true;
		}
	}

	void forget(long key)
	{
		states.remove(key);
	}

	void clear()
	{
		states.clear();
	}

	/** The game's boss bar says this monster's HP to the point; told after the tick's hitsplats, before {@link #refresh}. */
	void exact(long key, int hp, int now)
	{
		final State state = states.get(key);
		if (state != null && state.hp != null)
		{
			state.hp.exact(hp, now);
		}
	}

	/**
	 * Once a tick, after its hitsplats, and again when the bar is read: drops stale attacks and decides whether the
	 * monster is slated; then takes what its bar says ({@link State#bar}).
	 *
	 * @param bar      the bar's HP range (null when the max is unknown)
	 * @param barShown the game shows a bar (ratio 0 or more)
	 * @param barZero  the bar is at 0: the monster is dying
	 * @param blocked  a guard rail or a setting keeps the plugin off
	 */
	boolean refresh(long key, HpRange bar, boolean barShown, boolean barZero, boolean blocked, int now)
	{
		final State state = states.get(key);
		if (state == null)
		{
			return false;
		}
		final boolean hadEntries = !state.flight.isEmpty();
		if (state.flight.expire(now))
		{
			expired = true;
		}
		state.unsure.expire(now);
		if (hadEntries && state.flight.isEmpty())
		{
			state.emptiedTick = now;
		}
		if (barZero)
		{
			state.dying = true;
		}
		if (state.hp != null)
		{
			// a bar is a reading on the tick of a hitsplat, and once at first sight
			if (bar != null && barShown && !barZero && (state.hitTick == now || !state.hp.hasReading()))
			{
				state.hp.read(bar, now);
			}
			state.hp.quiet(now);
		}
		state.lowSum = state.flight.lowSum();
		final int until = state.flight.isEmpty() ? now
			: Math.max(now, state.flight.lastFiredTick() + NpcHp.LANDS_WITHIN);
		state.hpHigh = state.hp == null ? -1 : barZero ? 0 : state.hp.high(until);
		if (state.hp != null && !state.judged && (state.dying || state.hp.contradicted()))
		{
			// once in a life: what was learnt about the type did not hold for this monster, so it is learnt again
			// from nothing; or, at its death, what its life teaches about the type's healing speed
			state.judged = true;
			if (state.hp.contradicted())
			{
				healingChanged |= healing.forget(state.npcId);
			}
			else if (state.dying)
			{
				final boolean[] verdict = state.hp.verdict(now);
				if (verdict != null)
				{
					healingChanged |= healing.add(state.npcId, verdict);
				}
			}
		}
		final boolean live = !state.flight.isEmpty() || state.dying || now - state.emptiedTick <= GRACE;
		state.slated = live && SlateRule.isSlated(state.max, state.lowSum, state.hpHigh, blocked);
		if (state.hp == null)
		{
			state.bar = null;
		}
		else
		{
			// an unreadable count: the game's bar read the way Opponent Information shows it
			final int shown = barZero ? 0 : state.hp.readable() ? state.hp.low(now)
				: bar != null && barShown ? (bar.low + bar.high + 1) / 2 : state.max;
			state.bar = BarValues.of(state.max, shown, state.lowSum, state.flight.highSum(), state.unsure.sum(),
				state.slated);
		}
		return state.slated;
	}
}
