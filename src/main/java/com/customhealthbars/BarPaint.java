package com.customhealthbars;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Draws one bar from its skin, everything under the bar's own alpha: the light under it, when the skin has one (the
 * kill glow on a kill shot, beating between {@link #GLOW_LOW} and full); the frame (the kill frame on a kill shot); the
 * health strip's columns left of the unsure part; the hatched unsure strip's columns left of the chip; the chip
 * strip's columns up to the health's end; the trail right of the health; the chip's dark first column; the lit
 * leading edge and the three columns after it; the cells' marks; the frame's column marks (on the top bar each with its
 * small marker, its corner 4 px left of the column and 6 px above the bar; only the theme reference pictures set any); then white over the unsure part
 * and the chip (the shine), over the trail (the flash) and, for a skin with no light under it only (Game), over the
 * whole bar (the kill shot's beat). {@code (x, y)} is the frame image's corner; the strips' columns count from the
 * bar's rectangle, {@code (inX, inY)} in. Alphas come from a table of 65 composites built once; the composite the
 * graphics came with is put back. {@link #draw} sets no colour, font, clip or hint, and allocates nothing: it draws
 * the skin's cached images, whole or by columns.
 */
final class BarPaint
{
	/** The kill glow's alpha at the bottom of its beat. */
	static final float GLOW_LOW = 0.55f;
	private static final int STEPS = 64;
	private static final AlphaComposite[] ALPHA = new AlphaComposite[STEPS + 1];

	static
	{
		for (int i = 0; i <= STEPS; i++)
		{
			ALPHA[i] = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, i / (float) STEPS);
		}
	}

	private BarPaint()
	{
	}

	static void draw(Graphics2D g, BarSkin skin, int x, int y, BarFrame f)
	{
		final int bar = step(f.alpha);
		if (bar == 0)
		{
			return;
		}
		final Composite before = g.getComposite();
		if (skin.under != null)
		{
			final float swing = f.kill ? GLOW_LOW + (1f - GLOW_LOW) * Math.max(0f, f.beat) : 1f;
			final int light = step(f.alpha * swing);
			if (light > 0)
			{
				g.setComposite(ALPHA[light]);
				g.drawImage(f.kill ? skin.underKill : skin.under, x - skin.pad, y - skin.pad, null);
			}
		}
		g.setComposite(ALPHA[bar]);
		g.drawImage(f.kill ? skin.frameKill : skin.frame, x, y, null);
		final int bx = x + skin.inX;
		final int by = y + skin.inY;
		final int h = skin.innerHeight;
		final int inner = skin.inner;
		final int split = f.health - f.chip;
		final int maybe = split - f.unsure;
		final int trailEnd = Math.min(inner, f.health + f.trail);
		columns(g, skin.health, bx, by, 0, maybe, h);
		columns(g, skin.unsure, bx, by, maybe, split, h);
		columns(g, skin.chip, bx, by, split, f.health, h);
		columns(g, skin.trail, bx, by, f.health, trailEnd, h);
		if (skin.chipDark != null && f.chip > 0 && f.chip < f.health)
		{
			column(g, skin.chipDark, 0, bx + split, by, h);
		}
		if (skin.lead != null && f.health > 0)
		{
			column(g, skin.lead, 1, bx + f.health - 1, by, h);
			if (inner > 40 && f.health >= 2)
			{
				column(g, skin.lead, 0, bx + f.health - 2, by, h);
			}
			final BufferedImage tip = f.chip > 0 ? skin.tipChip : skin.tipFill;
			if (f.health < inner)
			{
				column(g, tip, 0, bx + f.health, by, h);
			}
			for (int k = 1; k <= 2; k++)
			{
				if (inner > 40 && f.health + k < inner)
				{
					column(g, tip, k, bx + f.health + k, by, h);
				}
			}
		}
		if (skin.over != null)
		{
			g.drawImage(skin.over, bx, by, null);
		}
		marks(g, skin, bx, by, f);
		layer(g, skin.white, bx, by, maybe, f.health, h, f.shine * f.alpha);
		layer(g, skin.white, bx, by, f.health, trailEnd, h, f.flash * f.alpha);
		if (f.beat >= 0 && skin.under == null)
		{
			layer(g, skin.white, bx, by, 0, inner, h, BarMotion.SHINE_PEAK * f.beat * f.alpha);
		}
		g.setComposite(before);
	}

	/** The frame's column marks over the inner area, under the bar's alpha; {@code (bx, by)} is its corner. */
	private static void marks(Graphics2D g, BarSkin skin, int bx, int by, BarFrame f)
	{
		final int bar = step(f.alpha);
		if (bar == 0 || f.lines == 0)
		{
			return;
		}
		final Composite before = g.getComposite();
		g.setComposite(ALPHA[bar]);
		final int h = skin.innerHeight;
		final int inner = skin.inner;
		final boolean wideMark = skin.mark.getWidth() > 1;
		for (int i = 0; i < f.lines; i++)
		{
			final int at = f.lineAt[i];
			column(g, skin.mark, 0, bx + at, by, h);
			if (wideMark && at + 1 < inner)
			{
				column(g, skin.mark, 1, bx + at + 1, by, h);
			}
			if (skin.marker != null)
			{
				g.drawImage(skin.marker, bx + at - 4, by - 6, null);
			}
		}
		g.setComposite(before);
	}

	/**
	 * The number beside a bar: the text in black one pixel right and down, then in white, their top-left at
	 * {@code (x, y)} (the baseline is {@code y} plus the font's ascent), under the table's composite for the alpha;
	 * nothing when its step is 0. Puts back the font, the colour and the composite the graphics came with (RuneLite's
	 * renderer restores neither font nor colour between overlays). The font's metrics come from the graphics' own cache.
	 */
	static void number(Graphics2D g, String text, Font font, int x, int y, float alpha)
	{
		final int step = step(alpha);
		if (step == 0)
		{
			return;
		}
		final Font fontBefore = g.getFont();
		final Color colourBefore = g.getColor();
		final Composite compositeBefore = g.getComposite();
		final int baseline = y + g.getFontMetrics(font).getAscent();
		g.setComposite(ALPHA[step]);
		g.setFont(font);
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, baseline + 1);
		g.setColor(Color.WHITE);
		g.drawString(text, x, baseline);
		g.setFont(fontBefore);
		g.setColor(colourBefore);
		g.setComposite(compositeBefore);
	}

	/**
	 * Lettering on the top bar: the text's top-left at {@code (x, y)} (the baseline is {@code y} plus the font's
	 * ascent); {@code back} at the eight neighbours when {@code outline}, else one pixel right and down; then
	 * {@code face}; under the table's composite for the alpha, nothing when its step is 0. Puts back the font, the
	 * colour and the composite the graphics came with.
	 */
	static void lettering(Graphics2D g, String text, Font font, int x, int y, Color face, Color back, boolean outline,
		float alpha)
	{
		final int step = step(alpha);
		if (step == 0)
		{
			return;
		}
		final Font fontBefore = g.getFont();
		final Color colourBefore = g.getColor();
		final Composite compositeBefore = g.getComposite();
		final int baseline = y + g.getFontMetrics(font).getAscent();
		g.setComposite(ALPHA[step]);
		g.setFont(font);
		g.setColor(back);
		if (outline)
		{
			for (int dx = -1; dx <= 1; dx++)
			{
				for (int dy = -1; dy <= 1; dy++)
				{
					if (dx != 0 || dy != 0)
					{
						g.drawString(text, x + dx, baseline + dy);
					}
				}
			}
		}
		else
		{
			g.drawString(text, x + 1, baseline + 1);
		}
		g.setColor(face);
		g.drawString(text, x, baseline);
		g.setFont(fontBefore);
		g.setColor(colourBefore);
		g.setComposite(compositeBefore);
	}

	/** The table's composite for an alpha; allocates nothing. */
	static AlphaComposite composite(float alpha)
	{
		return ALPHA[step(alpha)];
	}

	/** The nearest of the table's steps, 0 to 64. */
	static int step(float alpha)
	{
		return Math.max(0, Math.min(STEPS, Math.round(alpha * STEPS)));
	}

	/** The strip's columns at an alpha; nothing when its step is 0. */
	private static void layer(Graphics2D g, BufferedImage strip, int x, int y, int from, int to, int height, float alpha)
	{
		final int step = step(alpha);
		if (step == 0)
		{
			return;
		}
		g.setComposite(ALPHA[step]);
		columns(g, strip, x, y, from, to, height);
	}

	/** The strip's columns {@code [from, to)}, drawn at the same size where they sit in the bar. */
	private static void columns(Graphics2D g, BufferedImage strip, int x, int y, int from, int to, int height)
	{
		if (to > from)
		{
			g.drawImage(strip, x + from, y, x + to, y + height, from, 0, to, height, null);
		}
	}

	/** The image's column {@code from} drawn at {@code (x, y)}. */
	private static void column(Graphics2D g, BufferedImage image, int from, int x, int y, int height)
	{
		g.drawImage(image, x, y, x + 1, y + height, from, 0, from + 1, height, null);
	}
}
