package com.customhealthbars;

import java.awt.image.BufferedImage;

/**
 * Lot G3b: one monster's picture painter, kept on its {@link BarSpot}: its kept picture, its key, its fades. Made by
 * {@link SmallArt#bar}; {@link EngineSmall}'s painter implements it. One per monster, never
 * shared between threads. Package-private.
 */
interface SmallBar
{
	/** The art it was made from (a different one on the spot's skin = make a new painter). */
	SmallArt art();

	/**
	 * The picture of the state at art time {@code t} (still: the state's still, no fade, no breathing, nothing
	 * recorded); the SAME kept image, with no compose, when nothing that shows changed.
	 *
	 * @param health the health pixels of the inner width ({@code BarFrame.health})
	 * @param light  the thrown light, 0..150
	 * @param chipT0 the art time the chip appeared (a picture with no reveal ignores it)
	 */
	BufferedImage frame(long t, int health, int chip, int unsure, boolean kill, int light, long chipT0, boolean still);

	/** A landed hit at art time {@code tHit}: health {@code h0 -> h1}, the state before. */
	void landed(long tHit, int h0, int h1, boolean killBefore, int chipBefore, int unsureBefore);

	/** Drops every fade (a new motion object, a new skin). */
	void forget();

	/** The kept image's ints ({@code TYPE_INT_ARGB_PRE}), for the tests and the bench. */
	int[] pixels();

	/** How many state pictures and moving frames it has composed (test and bench counters). */
	int composes();
}
