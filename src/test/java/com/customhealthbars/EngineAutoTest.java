package com.customhealthbars;

import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Lot D1 tests 34 to 36 (spec-java-v1 E.1): the auto monster route (B.9). */
public class EngineAutoTest
{
	static final String[] THEMES = {"inferno", "starry", "glass"};
	static final int DMG = 0x2F6BFF;

	static EngineFrame bar(String id, int w, int ih, boolean stretch)
	{
		return new EngineFrame(EngineAuto.derive(EngineThemeTest.ok(id), w, ih, stretch), stretch);
	}

	static BufferedImage still(EngineFrame f, int h, int chip, boolean kill, int light)
	{
		return f.frame(0, h, chip, 0, kill, DMG, light, true, EngineMath.NEVER, EngineMath.NEVER);
	}

	@Test
	public void everyMonsterSizeDraws()
	{
		for (String id : THEMES)
		{
			final EngineTheme base = EngineThemeTest.ok(id);
			for (int ih = 5; ih <= 9; ih += 2)
			{
				for (int w = 30; w <= 176; w++)
				{
					for (int s = 0; s < 2; s++)
					{
						final EngineTheme t = EngineAuto.derive(base, w, ih, s == 1);
						assertEquals(w + 2, t.w);
						assertEquals(ih + 2, t.h);
						final EngineFrame f = new EngineFrame(t, s == 1);
						final BufferedImage im = still(f, EngineMath.rdiv(62L * w, 100), 0, false, 100);
						assertEquals(id + " " + w + "x" + ih, w + 2, im.getWidth());
						assertEquals(ih + 2, im.getHeight());
						f.frame(1234, w / 3, w / 5, 0, false, DMG, 100, false, 1000, EngineMath.NEVER);
					}
				}
			}
		}
	}

	/** The column that turns live from health h to h + 1 is inner column h (X = h); nothing far from it changes. */
	@Test
	public void monsterEdgeIsExact()
	{
		final int[][] sizes = {{30, 5}, {100, 7}, {176, 9}};
		for (String id : THEMES)
		{
			for (int[] sz : sizes)
			{
				final int w = sz[0], ih = sz[1];
				final EngineFrame f = bar(id, w, ih, false);
				for (int h : new int[]{0, 1, w / 2, w - 1})
				{
					still(f, h, 0, false, 0);
					final int[] a = f.pixels().clone();
					still(f, h + 1, 0, false, 0);
					final int[] b = f.pixels();
					boolean edge = false;
					for (int r = 0; r < ih + 2; r++)
					{
						for (int c = 0; c < w + 2; c++)
						{
							final boolean diff = a[r * (w + 2) + c] != b[r * (w + 2) + c];
							edge |= diff && c == 1 + h;
							// from 0 the whole bar leaves the dead look; else only the window around the new column moves
							assertTrue(id + " " + w + "x" + ih + " h " + h + ": column " + c + " changed", !diff || h == 0 || Math.abs(c - 1 - h) <= 8);
						}
					}
					assertTrue(id + " " + w + "x" + ih + " h " + h + ": inner column " + h + " did not turn live", edge);
				}
			}
		}
	}

	static int pack(int[] v)
	{
		final int r = EngineMath.clip(v[0], 0, 4080), g = EngineMath.clip(v[1], 0, 4080), b = EngineMath.clip(v[2], 0, 4080);
		final int a = Math.max(Math.max(EngineMath.clip(v[3], 0, 4080), r), Math.max(g, b));
		return (a + 8) >> 4 << 24 | (r + 8) >> 4 << 16 | (g + 8) >> 4 << 8 | (b + 8) >> 4;
	}

	/** The ring: the boss's still full-health frame at Light 0, its row above, its row below and its two side columns. */
	@Test
	public void theRingIsTheBossFrame()
	{
		for (String id : THEMES)
		{
			for (int s = 0; s < 2; s++)
			{
				final EngineTheme base = EngineThemeTest.ok(id);
				final EngineFrame boss = new EngineFrame(base, s == 1);
				still(boss, base.fieldWidth, 0, false, 0);
				final int[] dst = boss.g.dst;
				final int ft = base.fieldTop, fr = base.fieldRows, c0 = base.fieldLeft, n = base.fieldWidth, bw = base.w;
				final int[] top = new int[4], bot = new int[4], side = new int[4];
				for (int k = 0; k < 4; k++)
				{
					long t = 0, b = 0, sd = 0;
					for (int c = c0; c < c0 + n; c++)
					{
						t += dst[4 * ((ft - 1) * bw + c) + k];
						b += dst[4 * ((ft + fr) * bw + c) + k];
					}
					for (int r = ft; r < ft + fr; r++)
					{
						sd += dst[4 * (r * bw + c0 - 1) + k] + dst[4 * (r * bw + c0 + n) + k];
					}
					top[k] = EngineMath.rdiv(t, n);
					bot[k] = EngineMath.rdiv(b, n);
					side[k] = EngineMath.rdiv(sd, 2 * fr);
				}
				final int w = 100, ih = 7;
				final EngineFrame f = bar(id, w, ih, s == 1);
				still(f, w, 0, false, 0);
				final int[] px = f.pixels();
				for (int c = 0; c < w + 2; c++)
				{
					assertEquals(id + " top " + c, pack(top), px[c]);
					assertEquals(id + " bottom " + c, pack(bot), px[(ih + 1) * (w + 2) + c]);
				}
				for (int r = 1; r <= ih; r++)
				{
					assertEquals(id + " left " + r, pack(side), px[r * (w + 2)]);
					assertEquals(id + " right " + r, pack(side), px[r * (w + 2) + w + 1]);
				}
			}
		}
	}
}
