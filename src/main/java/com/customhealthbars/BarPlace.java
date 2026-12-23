package com.customhealthbars;

/**
 * Where a bar goes: the estimate from the monster's anchor (the projected point {@link #LIFT} above its logical
 * height), and the remembered snap - the offset from the estimate at which the game's own bar was last found, kept on
 * the monster's {@link BarSpot} and, for monsters never snapped, the latest of any monster's in one {@link Latest}.
 */
final class BarPlace
{
	/** The anchor's height above the monster's logical height. */
	static final int LIFT = 16;

	/** How far above the anchor the bar's top row is. */
	static final int TOP = 2;

	/** The latest snap of any monster. */
	static final class Latest
	{
		int dx;
		int dy;
	}

	private BarPlace()
	{
	}

	/** The estimated left edge of a bar {@code width} wide. */
	static int left(int anchorX, int width)
	{
		return anchorX - width / 2;
	}

	/** The estimated top row. */
	static int top(int anchorY)
	{
		return anchorY - TOP;
	}

	/** The game's bar was found at this offset from the estimate; true when the spot's place changed. */
	static boolean found(BarSpot spot, Latest latest, int dx, int dy)
	{
		final boolean changed = !spot.snapped || !spot.found || spot.dx != dx || spot.dy != dy;
		spot.dx = dx;
		spot.dy = dy;
		spot.snapped = true;
		spot.found = true;
		latest.dx = dx;
		latest.dy = dy;
		return changed;
	}

	/** The game's bar was not found; true when it was the last time. */
	static boolean lost(BarSpot spot)
	{
		final boolean was = spot.found;
		spot.found = false;
		return was;
	}

	/** The offset across: the spot's own once it has snapped, else the latest of all. */
	static int dx(BarSpot spot, Latest latest)
	{
		return spot.snapped ? spot.dx : latest.dx;
	}

	/** The offset down: the spot's own once it has snapped, else the latest of all. */
	static int dy(BarSpot spot, Latest latest)
	{
		return spot.snapped ? spot.dy : latest.dy;
	}
}
