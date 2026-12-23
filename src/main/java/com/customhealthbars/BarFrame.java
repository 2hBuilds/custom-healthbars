package com.customhealthbars;

/** The per-frame numbers of one bar, in pixels and alphas; one instance is reused by the overlay for every bar. */
final class BarFrame
{
	int health;
	int chip;
	/** The unsure part's pixels, left of the chip. */
	int unsure;
	/** The trail's pixels right of the health. */
	int trail;
	/** The white shine over the chip, 0 to 1. */
	float shine;
	/** The white flash over the trail, 0 to 1. */
	float flash;
	/** The kill shot's beat, 0 to 1; -1 with no kill shot. */
	float beat;
	/** A kill shot: the kill frame and glow; false for a bar from the game's ratio alone. */
	boolean kill;
	/** The whole bar's alpha; 0 draws nothing. */
	float alpha;
	/** How many column marks are drawn, and their columns on the inside: set by the theme reference pictures only. */
	int lines;
	final int[] lineAt = new int[8];
}
