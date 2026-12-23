package com.customhealthbars;

/**
 * What one monster's health bar says this tick, in hitpoints: its health, the part a hit on its way surely takes, the
 * part more it MAY take, and whether it is a kill shot or held. Made once a tick from the tracker's numbers; the bar
 * only reads it.
 */
final class BarValues
{
	final int max;
	final int hp;
	final int sure;
	final int unsure;
	/** The tracker slated the monster: everything left is on its way. */
	final boolean kill;
	/** Not slated, yet the sure damage covers the HP: probably dead, unless it healed unseen. */
	final boolean hold;

	private BarValues(int max, int hp, int sure, int unsure, boolean kill, boolean hold)
	{
		this.max = max;
		this.hp = hp;
		this.sure = sure;
		this.unsure = unsure;
		this.kill = kill;
		this.hold = hold;
	}

	/**
	 * @param hp        the tracked HP now
	 * @param lowSum    the low ends of the attacks in flight, added up
	 * @param highSum   their high ends, added up
	 * @param unsureSum the tops of the unread multi-target attacks that may reach the monster
	 * @param slated    the tracker's own kill-shot decision
	 */
	static BarValues of(int max, int hp, int lowSum, int highSum, int unsureSum, boolean slated)
	{
		final int health = Math.max(0, Math.min(max, hp));
		final int sure = Math.min(health, Math.max(0, lowSum));
		final int could = Math.min(health, Math.max(0, highSum) + Math.max(0, unsureSum));
		final int unsure = Math.max(0, could - sure);
		final boolean kill = slated;
		final boolean hold = !kill && health > 0 && sure >= health;
		return new BarValues(max, health, sure, unsure, kill, hold);
	}

	@Override
	public String toString()
	{
		return "max " + max + " hp " + hp + " sure " + sure + " unsure " + unsure + " kill " + kill + " hold " + hold;
	}
}
