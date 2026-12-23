package com.customhealthbars;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * The sidebar button's icon, 16 x 16 px: a heart over a health bar with a hit on its way in amber, and, unless the
 * player chose "Heart and bar only", the 2hBuilds coin top-left ({@link CoinGlyph}) laid on top as the LAST layer, so
 * the coin is always whole. The heart stands beside the coin, not under it. Drawn in code, so it needs no image file.
 */
public final class NavIcon
{
	/** The sidebar icon size. */
	public static final int SIZE = 16;

	/** The heart's rows, from {@link #HEART_X}, {@link #HEART_Y}: R red, L its light, a space nothing. */
	private static final String[] HEART = {
		"RR   RR",
		"RLR RRR",
		"RLRRRRR",
		"RRRRRRR",
		" RRRRR ",
		"  RRR  ",
		"   R   ",
	};
	private static final int HEART_X = 9;
	private static final int HEART_Y = 1;

	/** The bar: the full width, its frame 1 px, five rows inside, the first of them lit. */
	private static final int BAR_Y = 9;
	private static final int HEALTH = 8;
	private static final int HIT = 3;

	private static final int EDGE = 0xFF08080C;
	private static final int EMPTY = 0xFF4A4252;
	private static final int RED = 0xFFE0303A;
	private static final int RED_LIGHT = 0xFFFF9A94;
	private static final int AMBER = 0xFFFFA020;
	private static final int AMBER_LIGHT = 0xFFFFE080;

	private NavIcon()
	{
	}

	/** A new 16 x 16 ARGB image of the icon the choice asks for. */
	public static BufferedImage create(CustomHealthbarsConfig.SidebarIcon choice)
	{
		final BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < HEART.length; y++)
		{
			for (int x = 0; x < HEART[y].length(); x++)
			{
				final char c = HEART[y].charAt(x);
				if (c != ' ')
				{
					img.setRGB(HEART_X + x, HEART_Y + y, c == 'L' ? RED_LIGHT : RED);
				}
			}
		}
		for (int y = BAR_Y; y < SIZE; y++)
		{
			for (int x = 0; x < SIZE; x++)
			{
				img.setRGB(x, y, bar(x, y));
			}
		}
		if (choice.coin())
		{
			final Graphics2D g = img.createGraphics();
			try
			{
				CoinGlyph.paint(g);
			}
			finally
			{
				g.dispose();
			}
		}
		return img;
	}

	private static int bar(int x, int y)
	{
		if (x == 0 || x == SIZE - 1 || y == BAR_Y || y == SIZE - 1)
		{
			return EDGE;
		}
		final boolean lit = y == BAR_Y + 1;
		if (x <= HEALTH)
		{
			return lit ? RED_LIGHT : RED;
		}
		if (x <= HEALTH + HIT)
		{
			return lit ? AMBER_LIGHT : AMBER;
		}
		return EMPTY;
	}
}
