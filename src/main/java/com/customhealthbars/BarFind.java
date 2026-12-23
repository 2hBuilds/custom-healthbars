package com.customhealthbars;

/**
 * Finds the game's standard health bar in a drawn frame: rows of pure green then pure red, {@link #HEIGHT} rows tall,
 * near where the bar is expected. Reads the pixels only; allocates nothing.
 */
final class BarFind
{
	/** The game's standard bar's height. */
	static final int HEIGHT = 5;

	/** How far from the estimate a bar is looked for, across and down. */
	static final int REACH_X = 8;
	static final int REACH_Y = 20;

	/** The widths a health bar over a monster can have, and the most rows between it and a second bar. */
	private static final int NARROWEST = 20;
	private static final int WIDEST = 200;
	private static final int GAP = 3;

	private static final int GREEN = 0x00FF00;
	private static final int RED = 0xFF0000;
	private static final int RGB = 0xFFFFFF;

	private BarFind()
	{
	}

	/**
	 * Looks for a bar {@code width} pixels wide near the estimate {@code (ex, ey)}; the nearest one found (a tie: the
	 * smaller y, then the smaller x) is written to {@code out} as {x, y, greens}.
	 *
	 * @return whether a bar was found; {@code out} is left alone when not
	 */
	static boolean near(int[] pixels, int frameWidth, int frameHeight, int ex, int ey, int width, int[] out)
	{
		if (pixels == null || width < 1 || frameWidth < 1 || frameHeight < 1 || out == null || out.length < 3
			|| pixels.length < frameWidth * frameHeight)
		{
			return false;
		}
		final int x0 = Math.max(0, ex - REACH_X);
		final int x1 = Math.min(frameWidth - width, ex + REACH_X);
		final int y0 = Math.max(0, ey - REACH_Y);
		final int y1 = Math.min(frameHeight - HEIGHT, ey + REACH_Y);
		boolean found = false;
		int best = Integer.MAX_VALUE;
		int bestX = 0;
		int bestY = 0;
		int bestG = 0;
		for (int y = y0; y <= y1; y++)
		{
			for (int x = x0; x <= x1; x++)
			{
				final int distance = Math.abs(x - ex) + Math.abs(y - ey);
				if (distance >= best)
				{
					continue;
				}
				final int g = barAt(pixels, frameWidth, frameHeight, x, y, width);
				if (g >= 0)
				{
					found = true;
					best = distance;
					bestX = x;
					bestY = y;
					bestG = g;
				}
			}
		}
		if (found)
		{
			out[0] = bestX;
			out[1] = bestY;
			out[2] = bestG;
		}
		return found;
	}

	/**
	 * Looks for a health bar of any width that stands on a second bar (Yama's Void Flares: a yellow one filling up), its
	 * middle near column {@code cx} and its top row near {@code ey}; the nearest is written to {@code out} as {x, y, width,
	 * greens}.
	 *
	 * <p>Why: while a monster shows two bars, the game's ratio and scale are not its health bar's, so {@link #near} looks
	 * for the wrong width. The second bar under it is asked for because a lone bar may be another monster's.
	 *
	 * @return whether one was found; {@code out} is left alone when not
	 */
	static boolean stacked(int[] pixels, int frameWidth, int frameHeight, int cx, int ey, int[] out)
	{
		if (pixels == null || frameWidth < 1 || frameHeight < 1 || cx < 0 || cx >= frameWidth || out == null
			|| out.length < 4 || pixels.length < frameWidth * frameHeight)
		{
			return false;
		}
		int best = Integer.MAX_VALUE;
		final int y1 = Math.min(frameHeight - HEIGHT, ey + REACH_Y);
		for (int y = Math.max(0, ey - REACH_Y); y <= y1; y++)
		{
			final int at = y * frameWidth;
			if (!barColour(pixels[at + cx]) || Math.abs(y - ey) >= best)
			{
				continue;
			}
			int x = cx;
			while (x > 0 && cx - x < WIDEST && barColour(pixels[at + x - 1]))
			{
				x--;
			}
			int end = cx + 1;
			while (end < frameWidth && end - cx < WIDEST && barColour(pixels[at + end]))
			{
				end++;
			}
			final int width = end - x;
			if (width < NARROWEST || width > WIDEST || Math.abs(x + width / 2 - cx) > REACH_X)
			{
				continue;
			}
			final int g = barAt(pixels, frameWidth, frameHeight, x, y, width);
			if (g >= 0 && secondBar(pixels, frameWidth, frameHeight, x, y + HEIGHT, width))
			{
				best = Math.abs(y - ey);
				out[0] = x;
				out[1] = y;
				out[2] = width;
				out[3] = g;
			}
		}
		return best != Integer.MAX_VALUE;
	}

	/**
	 * Whether a bar of the same width, in two colours that are not a health bar's, starts one to {@link #GAP} rows below
	 * row {@code y}.
	 */
	private static boolean secondBar(int[] pixels, int frameWidth, int frameHeight, int x, int y, int width)
	{
		for (int top = y + 1; top <= y + GAP && top + HEIGHT <= frameHeight; top++)
		{
			final int split = twoColours(pixels, frameWidth, x, top, width);
			int r = 1;
			while (split >= 0 && r < HEIGHT && twoColours(pixels, frameWidth, x, top + r, width) == split)
			{
				r++;
			}
			if (split >= 0 && r == HEIGHT)
			{
				return true;
			}
		}
		return false;
	}

	/** Where row {@code y} changes from its first colour to its second, both ends standing out; -1 when it is no bar's. */
	private static int twoColours(int[] pixels, int frameWidth, int x, int y, int width)
	{
		final int start = y * frameWidth + x;
		final int first = pixels[start] & RGB;
		final int last = pixels[start + width - 1] & RGB;
		if (barColour(first) || barColour(last) || x > 0 && (pixels[start - 1] & RGB) == first
			|| x + width < frameWidth && (pixels[start + width] & RGB) == last)
		{
			return -1;
		}
		int split = 0;
		while (split < width && (pixels[start + split] & RGB) == first)
		{
			split++;
		}
		for (int i = split; i < width; i++)
		{
			if ((pixels[start + i] & RGB) != last)
			{
				return -1;
			}
		}
		return split;
	}

	/** The greens of a bar whose top left is {@code (x, y)}, or -1 when there is none exactly there. */
	private static int barAt(int[] pixels, int frameWidth, int frameHeight, int x, int y, int width)
	{
		final int g = row(pixels, frameWidth, x, y, width);
		if (g < 0)
		{
			return -1;
		}
		for (int r = 1; r < HEIGHT; r++)
		{
			if (row(pixels, frameWidth, x, y + r, width) != g)
			{
				return -1;
			}
		}
		if (y > 0 && row(pixels, frameWidth, x, y - 1, width) >= 0)
		{
			return -1;
		}
		if (y + HEIGHT < frameHeight && row(pixels, frameWidth, x, y + HEIGHT, width) >= 0)
		{
			return -1;
		}
		return g;
	}

	/**
	 * The greens of row {@code y} read as a bar from column {@code x}: {@code g} greens then reds to {@code width},
	 * with neither colour just before or just after it; -1 when the row does not hold one.
	 */
	private static int row(int[] pixels, int frameWidth, int x, int y, int width)
	{
		final int start = y * frameWidth + x;
		if (x > 0 && barColour(pixels[start - 1]))
		{
			return -1;
		}
		if (x + width < frameWidth && barColour(pixels[start + width]))
		{
			return -1;
		}
		int g = 0;
		while (g < width && (pixels[start + g] & RGB) == GREEN)
		{
			g++;
		}
		for (int i = g; i < width; i++)
		{
			if ((pixels[start + i] & RGB) != RED)
			{
				return -1;
			}
		}
		return g;
	}

	private static boolean barColour(int pixel)
	{
		final int rgb = pixel & RGB;
		return rgb == GREEN || rgb == RED;
	}
}
