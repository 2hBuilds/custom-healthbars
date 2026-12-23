package com.customhealthbars;

import net.runelite.api.NPC;

/**
 * What is kept for one tracked monster's bar, made by the plugin at tick time so that a frame looks nothing up: the
 * monster, its state, the bar's width, its remembered snap, its skin and its motion.
 */
final class BarSpot
{
	final NPC npc;
	final DamageTracker.State state;
	/** The monster's NPC id when the spot was made. */
	final int npcId;
	/** The bar's width: the game's health scale once seen, 30 before. */
	int width = 30;
	/** The width was measured on the screen ({@link BarFind#stacked}): the game's scale is a second bar's just now. */
	boolean measured;
	/** The green columns last seen of a measured bar: its health, since the game's ratio is the second bar's. */
	int greens;
	int dx;
	int dy;
	/** The game's bar has been found for this monster at least once. */
	boolean snapped;
	/** The game's bar was found the last time it was looked for. */
	boolean found;
	BarSkin skin;
	/** This frame's numbers of the bar. */
	final BarFrame frame = new BarFrame();
	/** The game rectangle's corner, found or estimated, this frame. */
	int x;
	int y;
	/** Whether the bar is to be painted this frame. */
	boolean draw;
	/** The bar's motion: it lives and dies with the spot. */
	final BarMotion motion = new BarMotion();
	/** The hitpoints, max and mode the number's {@code text} was built for, and the text (null for none). */
	int textHp = -1;
	int textMax;
	BarNumber textMode;
	String text;
	/** Lot G3b: the monster picture's painter (null until the spot's first picture frame, and on a drawn skin). */
	SmallBar small;
	/**
	 * Lot G3b, the landed-hit record (as the boss bar's): the motion and its landing last seen, and the health, kill,
	 * chip and unsure part of the last picture frame ({@code lastHealth} -1 before one).
	 */
	BarMotion seenMotion;
	long seenLanded = EngineMath.NEVER;
	int lastHealth = -1;
	boolean lastKill;
	int lastChip;
	int lastUnsure;

	BarSpot(NPC npc, DamageTracker.State state)
	{
		this.npc = npc;
		this.state = state;
		this.npcId = state.npcId;
	}
}
