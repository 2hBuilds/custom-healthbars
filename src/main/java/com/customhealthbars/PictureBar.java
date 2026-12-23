package com.customhealthbars;

import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * A picture theme's bar (lot S1): what the boss bar's overlay and the panel's previews need of it, whatever the picture.
 * {@link EngineBar} implements it for the shipped themes ("dawn1", "starry1", "inferno1").
 *
 * <p>Places are in pixels of the picture's native frame ({@link #width} x {@link #height}); the game's box lies in it
 * at ({@link #boxLeft}, {@link #boxTop}). The field is the {@link #fieldWidth} columns from {@link #fieldLeft}: the
 * health, the chip and the unsure part are in pixels of it.
 */
interface PictureBar
{
	/** A fresh bar for a picture ("dawn1", "starry1", "inferno1"); null when its theme is refused or the name unknown. */
	static PictureBar of(String picture)
	{
		return EngineBar.of(picture);
	}

	/** The table's composite for an alpha: BarPaint's 64 steps. */
	static Composite composite(float alpha)
	{
		return BarPaint.composite(alpha);
	}

	/** Draws an image with its corner at (x, y) under the bar's alpha; nothing at 0 or for no image. */
	static void drawAt(Graphics2D g, BufferedImage image, int x, int y, float alpha)
	{
		if (BarPaint.step(alpha) == 0 || image == null)
		{
			return;
		}
		final Composite before = g.getComposite();
		g.setComposite(BarPaint.composite(alpha));
		g.drawImage(image, x, y, null);
		g.setComposite(before);
	}

	/**
	 * A premultiplied picture made {@code k} times smaller: each output pixel the rounded mean of a {@code k x k}
	 * block, per channel (the panel's preview of a bar).
	 */
	static BufferedImage reduced(int[] px, int width, int height, int k)
	{
		final int ow = width / k;
		final int oh = height / k;
		final BufferedImage img = new BufferedImage(ow, oh, BufferedImage.TYPE_INT_ARGB_PRE);
		final int[] to = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
		final int kk = k * k;
		for (int y = 0; y < oh; y++)
		{
			for (int x = 0; x < ow; x++)
			{
				int sa = 0;
				int sr = 0;
				int sg = 0;
				int sb = 0;
				for (int dy = 0; dy < k; dy++)
				{
					for (int dx = 0; dx < k; dx++)
					{
						final int v = px[(y * k + dy) * width + x * k + dx];
						sa += v >>> 24;
						sr += (v >> 16) & 255;
						sg += (v >> 8) & 255;
						sb += v & 255;
					}
				}
				to[y * ow + x] = (sa + kk / 2) / kk << 24 | (sr + kk / 2) / kk << 16 | (sg + kk / 2) / kk << 8
					| (sb + kk / 2) / kk;
			}
		}
		return img;
	}

	/** The resource folder's name: "dawn1", "starry1". */
	String picture();

	/** The native frame's width W0 and height H0. */
	int width();

	int height();

	/** The game box's left column and top row in the frame (the top row is the rise above the box). */
	int boxLeft();

	int boxTop();

	/** The only box height drawn. */
	int boxHeight();

	/** The field's first column (c0) and width (N). */
	int fieldLeft();

	int fieldWidth();

	/** The width the values are taken in for a box this wide (the fitted field's width D). */
	int fitWidth(int boxW);

	/** From the picture's theme: a column mark's first frame row and its height. */
	int lineTop();

	int lineRows();

	/** The frame row of a column mark's marker. */
	int markerRow();

	/** A mark's label's top on the screen for a box whose top is at {@code boxY}. */
	int labelTop(int boxY);

	/** The name's left, px right of the box's left; the number's end (exclusive), px left of the box's right end. */
	int nameX();

	int numberEnd();

	/** The name's and the number's top, px below the box's top. */
	int textY();

	/** Whether the bar has a moving frame (the overlay takes the still route otherwise). */
	boolean moves();

	/**
	 * How long after a landing a hit's fade is drawn, in ms (lot S2): the glass 300, the Starry sky 350. The overlay
	 * keeps a hit and its old health's breakpoint for as long.
	 */
	int fadeMs();

	BufferedImage frame(int health, int chip, int unsure, boolean kill, int damage, int light);

	BufferedImage moving(long t, int health, int chip, int unsure, boolean kill, int damage, int light, long chipT0);

	void landed(long tHit, int h0, int h1, boolean killBefore, int chipBefore, int unsureBefore, int damage);

	void forget();

	/** The ints behind the image last returned. */
	int[] pixels();

	/** A value that changes whenever those ints were composed again. */
	long stamp();

	void draw(Graphics2D g, int x, int y, float alpha);

	void marks(int rgb);

	BufferedImage mark();

	BufferedImage marker();

	/** Lot I1: the fitted field width d of the next frames (d = fieldWidth() is native). */
	void widthFor(int d);

	/** Lot I1: the rows of the frame that must lie on screen above the box (the rise rule); boxTop() (the rise rule). */
	int rise();

}
