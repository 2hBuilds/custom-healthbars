package com.customhealthbars;

import com.google.gson.Gson;
import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Lot D3 (spec-java-v1 M1): the fused pass draws exactly what the layer-by-layer path draws, for every shipped theme at
 * three widths, Light 0 / 100 / 150, 300 ticks of six states (full, 62 %, 10 %, a chip, a kill, a hit landing while
 * the ticks run, so young columns come and go).
 */
public class EngineFastTest
{
	static final String[] SHIPPED = {"inferno", "starry", "glass"};

	static EngineTheme load(String id)
	{
		return EngineTheme.load(id, Engine.RESOURCES, new Gson());
	}

	/** The state s (0..5) of a bar at tick i of 300: health, chip, kill; s 5 lands a hit at tick 100. */
	static void frame(EngineFrame f, int s, int i, int light)
	{
		final int d = f.d, h62 = d * 62 / 100;
		final long t = 100000 + 40L * i;
		if (s == 5 && i == 100)
		{
			f.landed(t, d, h62, false, 0, 0);
		}
		final int h = s == 0 ? d : s == 2 ? d / 10 : s == 5 ? (i < 100 ? d : h62) : h62;
		f.frame(t, h, s == 3 ? d / 10 : 0, 0, s == 4, EngineReel.DAMAGE, light, false, s == 3 ? 100000 : EngineMath.NEVER,
			s == 4 ? 100000 : EngineMath.NEVER);
	}

	@Test
	public void theFusedPassIsExact()
	{
		final StringBuilder bad = new StringBuilder();
		for (String id : SHIPPED)
		{
			final EngineTheme th = load(id);
			for (int box : new int[]{0, 200, 600})
			{
				final EngineFrame a = new EngineFrame(th, false), b = new EngineFrame(th, false);
				a.fast = 1;
				b.fast = 0;
				if (box > 0)
				{
					a.width(th.fitWidth(box));
					b.width(th.fitWidth(box));
				}
				for (int light : new int[]{0, 100, 150})
				{
					for (int s = 0; s < 6; s++)
					{
						a.forget();
						b.forget();
						long diff = 0;
						for (int i = 0; i < 300; i++)
						{
							frame(a, s, i, light);
							frame(b, s, i, light);
							final int[] x = a.pixels(), y = b.pixels();
							for (int p = 0; p < x.length; p++)
							{
								diff += x[p] != y[p] ? 1 : 0;
							}
						}
						if (diff > 0)
						{
							bad.append(String.format("%s box %d light %d state %d: %d px; ", id, box, light, s, diff));
						}
					}
				}
				assertTrue(id + " fuses some layers", a.fused > 0);
			}
		}
		assertEquals("", bad.toString());
	}

	/**
	 * M1's conditions, for themes to come (no shipped theme has these): the glass with one live layer changed in one thing
	 * a fused pass cannot draw (a mask, a cut gain, a fold, a lift, another gain than its neighbours, a damage colour, an
	 * event) draws the same with the fused pass on and off, and not as the unchanged glass; so does a multiply with a gain,
	 * which does fuse.
	 */
	@Test
	public void aLayerThatCannotFuseIsDrawnAlone()
	{
		final StringBuilder bad = new StringBuilder();
		final String[] what = {"mask", "cut gain", "fold", "lift", "gain", "colour", "event", "gained mul"};
		for (int w = 0; w < what.length; w++)
		{
			final EngineTheme th = load("glass");
			EngineTheme.Layer l = null, shine = null, panes = null, masked = null;
			for (EngineTheme.Layer x : th.layers)
			{
				l = "leads".equals(x.id) ? x : l;
				shine = "shine".equals(x.id) ? x : shine;
				panes = "panes".equals(x.id) ? x : panes;
				masked = x.mask != null ? x : masked;
			}
			l.mask = w == 0 ? masked.mask : l.mask;
			l.cutGain = w == 1 ? 1024 : l.cutGain;
			l.fold = w == 2 ? 6 : l.fold;
			l.blend = w == 3 ? EngineTheme.LIFT : l.blend;
			shine.value = w == 4 ? 1024 : shine.value;
			l.colour = w == 5 ? 2 : l.colour;
			l.event = w == 6 ? 3 : l.event;
			panes.value = w == 7 ? 2048 : panes.value;
			final EngineFrame a = new EngineFrame(th, false), b = new EngineFrame(th, false), g = new EngineFrame(load("glass"), false);
			a.fast = 1;
			b.fast = 0;
			g.fast = 0;
			int diff = 0, same = 0;
			for (int s = 0; s < 6; s++)
			{
				for (EngineFrame f : new EngineFrame[]{a, b, g})
				{
					f.forget();
				}
				for (int i = 80; i < 120; i++)
				{
					for (EngineFrame f : new EngineFrame[]{a, b, g})
					{
						frame(f, s, i, 100);
					}
					diff += java.util.Arrays.equals(a.pixels(), b.pixels()) ? 0 : 1;
					same += java.util.Arrays.equals(b.pixels(), g.pixels()) ? 1 : 0;
				}
			}
			assertTrue(what[w] + " changes the picture", same < 240);
			bad.append(diff > 0 ? what[w] + ": " + diff + " of 240 frames; " : "");
		}
		assertEquals("", bad.toString());
	}

	/** Steady frames of a bar from t0 at health h, n ticks; with b, both bars and the error histogram and strip check. */
	static long steady(EngineFrame a, EngineFrame b, long t0, int h, int n, long[] hist, long[] strip)
	{
		long t = t0;
		for (int i = 0; i < n; i++, t += 40)
		{
			a.frame(t, h, 0, 0, false, EngineReel.DAMAGE, 100, false, EngineMath.NEVER, EngineMath.NEVER);
			if (b == null)
			{
				continue;
			}
			b.frame(t, h, 0, 0, false, EngineReel.DAMAGE, 100, false, EngineMath.NEVER, EngineMath.NEVER);
			final int[] x = a.pixels(), y = b.pixels();
			for (int p = 0; p < x.length; p++)
			{
				int e = 0;
				for (int s = 0; s < 32; s += 8)
				{
					e = Math.max(e, Math.abs(((x[p] >>> s) & 255) - ((y[p] >>> s) & 255)));
				}
				hist[e]++;
				final int c = p % a.wd;
				// the strip and the cut column (B.7: the cut is c0 + h - 1) are drawn exactly
				strip[0] += e > 0 && (c >= a.strip || h < a.d && c == a.c0 + h - 1) ? 1 : 0;
			}
			strip[1] += a.strip >= 0 ? 1 : 0;
		}
		return t;
	}

	/**
	 * M2's tolerance (spec-java-v1 M2): every shipped theme that qualifies, at the native width and box 600, 125 ticks
	 * (the whole loop) at full health and five cuts, against the exact path: mean at most 1.0, 99th percentile at most 4,
	 * max at most 96 of 255; the strip and the cut column without a difference.
	 */
	@Test
	public void theBakedGlowStaysInItsTolerance()
	{
		final StringBuilder bad = new StringBuilder();
		int baked = 0;
		for (String id : SHIPPED)
		{
			final EngineTheme th = load(id);
			for (int box : new int[]{0, 600})
			{
				final EngineFrame a = new EngineFrame(th, false), b = new EngineFrame(th, false);
				b.fast = 1;
				if (box > 0)
				{
					a.width(th.fitWidth(box));
					b.width(th.fitWidth(box));
				}
				final int d = a.d;
				// the store fills over the first loop
				long t = steady(a, null, 100000, d, 125, null, null);
				if (a.strip < 0)
				{
					continue;
				}
				baked++;
				for (int cut : new int[]{100, 10, 30, 62, 85, 97})
				{
					final long[] hist = new long[256], strip = new long[2];
					t = steady(a, b, t, d * cut / 100, 125, hist, strip);
					long n = 0, sum = 0, max = 0, p99 = -1, acc = 0;
					for (int e = 0; e < 256; e++)
					{
						n += hist[e];
						sum += e * hist[e];
						max = hist[e] > 0 ? e : max;
					}
					for (int e = 0; e < 256 && p99 < 0; e++)
					{
						acc += hist[e];
						p99 = acc * 100 >= n * 99 ? e : -1;
					}
					final String r = String.format("%s box %d health %d %%: mean %.3f p99 %d max %d; strip and cut differences %d; baked frames %d",
						id, box, cut, (double) sum / n, p99, max, strip[0], strip[1]);
					if (sum > n || p99 > 4 || max > 96 || strip[0] > 0 || strip[1] < 125)
					{
						bad.append(r).append("; ");
					}
				}
				Engine.free(a.st);
			}
		}
		assertTrue("inferno bakes its glow", baked >= 2);
		assertEquals("", bad.toString());
	}

	/**
	 * M2's strip bound: left of the strip an exact frame at a cut is the exact uncut frame, so nothing the cut changes is
	 * left to the baked glow. Native and box 600, Light 100 and 150, every fifth cut (each at another tick of the loop).
	 */
	@Test
	public void theStripHoldsEverythingTheCutChanges()
	{
		final StringBuilder bad = new StringBuilder();
		int baked = 0;
		for (String id : SHIPPED)
		{
			final EngineTheme th = load(id);
			for (int box : new int[]{0, 600})
			{
				final EngineFrame a = new EngineFrame(th, false), b = new EngineFrame(th, false), u = new EngineFrame(th, false);
				b.fast = 1;
				u.fast = 1;
				for (EngineFrame f : new EngineFrame[]{a, b, u})
				{
					f.width(box > 0 ? th.fitWidth(box) : f.d);
				}
				for (int light : new int[]{100, 150})
				{
					for (int h = 5; h < a.d; h += 5)
					{
						for (EngineFrame f : new EngineFrame[]{a, b, u})
						{
							f.forget();
							f.frame(100000 + 40L * (h * 7 % 125), f == u ? f.d : h, 0, 0, false, EngineReel.DAMAGE, light, false,
								EngineMath.NEVER, EngineMath.NEVER);
						}
						baked += a.strip >= 0 ? 1 : 0;
						final int[] x = b.pixels(), y = u.pixels();
						for (int p = 0; p < x.length; p++)
						{
							if (p % b.wd < a.strip && x[p] != y[p])
							{
								bad.append(String.format("%s box %d light %d health %d: column %d; ", id, box, light, h, p % b.wd));
								break;
							}
						}
					}
				}
				Engine.free(a.st);
			}
		}
		assertTrue("inferno bakes at the cuts", baked > 300);
		assertEquals("", bad.toString());
	}

	/**
	 * The monster route (M3, M6 step 4): the auto sizes of every shipped theme fuse exactly (300 ticks, six states,
	 * Light 0 / 100 / 150, the fast paths on against off) and never make a glow store.
	 */
	@Test
	public void monsterBarsFuseExactlyAndKeepNoStore()
	{
		final StringBuilder bad = new StringBuilder();
		int fused = 0;
		for (String id : SHIPPED)
		{
			for (int[] sz : EngineReel.SMALL3)
			{
				final EngineTheme th = EngineAuto.derive(load(id), sz[0], sz[1], false);
				final EngineFrame a = new EngineFrame(th, false), b = new EngineFrame(th, false);
				b.fast = 0;
				for (int light : new int[]{0, 100, 150})
				{
					for (int s = 0; s < 6; s++)
					{
						a.forget();
						b.forget();
						for (int i = 0; i < 300; i++)
						{
							frame(a, s, i, light);
							frame(b, s, i, light);
							if (!java.util.Arrays.equals(a.pixels(), b.pixels()) || a.strip >= 0 || a.st != null)
							{
								bad.append(String.format("%s %dx%d light %d state %d tick %d; ", id, sz[0], sz[1], light, s, i));
								break;
							}
						}
					}
				}
				fused += a.fused;
			}
		}
		assertEquals("", bad.toString());
		assertTrue("monster bars fuse some layers", fused > 0);
		// a monster theme whose glow would qualify as a boss bar's still keeps no store
		final EngineTheme th = load("inferno");
		th.small = true;
		final EngineFrame a = new EngineFrame(th, false);
		steady(a, null, 100000, a.d, 5, null, null);
		assertTrue("a monster bar is not baked", a.strip < 0 && a.st == null);
	}

	/**
	 * M2 covers steady frames only: with the store full, a chip, unsure damage, a kill, a hit that just landed, Reduce
	 * motion and Light 0 are drawn by the exact path, pixel for pixel.
	 */
	@Test
	public void theBakeStandsBackForEvents()
	{
		final EngineTheme th = load("inferno");
		final EngineFrame a = new EngineFrame(th, false), b = new EngineFrame(th, false);
		b.fast = 1;
		final int d = a.d, h = d * 62 / 100, n = d / 10;
		long t = steady(a, null, 100000, d, 125, null, null);
		steady(b, null, t - 40, d, 1, null, null);
		assertTrue("steady frames are baked", a.strip >= 0);
		final String[] what = {"a landed hit", "a chip", "unsure damage", "a kill", "Reduce motion", "Light 0"};
		for (int e = 0; e < what.length; e++)
		{
			final long t0 = t;
			for (int i = 0; i < 20; i++, t += 40)
			{
				for (EngineFrame f : new EngineFrame[]{a, b})
				{
					if (e == 0 && i == 0)
					{
						f.landed(t, d, h, false, 0, 0);
					}
					f.frame(t, h, e == 1 ? n : 0, e == 2 ? n : 0, e == 3, EngineReel.DAMAGE, e == 5 ? 0 : 100, e == 4,
						e == 1 ? t0 : EngineMath.NEVER, e == 3 ? t0 : EngineMath.NEVER);
				}
				assertTrue(what[e] + " is not baked, tick " + i, a.strip < 0 || e == 0 && i > 0);
				if (a.strip < 0)
				{
					assertArrayEquals(what[e] + ", tick " + i, b.pixels(), a.pixels());
				}
			}
		}
		Engine.free(a.st);
	}

	/**
	 * M2: a sample does not depend on the frame it was made in: a store filled at a cut draws a full bar as a store filled
	 * at full health does, and while it fills the strip and the cut stay exact (a sample neither uses nor keeps the plate).
	 */
	@Test
	public void aSampleIsTheSameAtEveryHealth()
	{
		final EngineTheme th = load("inferno");
		final EngineFrame a = new EngineFrame(th, false), c = new EngineFrame(th, false), b = new EngineFrame(th, false);
		b.fast = 1;
		final long[] strip = new long[2];
		steady(c, b, 100000, c.d * 62 / 100, 125, new long[256], strip);
		assertEquals("strip and cut differences while the store fills", 0, strip[0]);
		assertEquals(125, strip[1]);
		long t = steady(a, null, 100000, a.d, 125, null, null);
		for (int i = 0; i < 125; i++, t += 40)
		{
			steady(a, null, t, a.d, 1, null, null);
			steady(c, null, t, c.d, 1, null, null);
			assertArrayEquals("tick " + i, a.pixels(), c.pixels());
		}
		Engine.free(a.st);
		Engine.free(c.st);
	}

	/**
	 * M2 and M3: a Light change makes a new store (nothing of the old one is drawn, raw or deflated), and one store never
	 * takes more than half the cap.
	 */
	@Test
	public void aLightChangeMakesItsOwnStore()
	{
		final EngineTheme th = load("inferno");
		final long cap0 = Engine.cap, held0 = Engine.held;
		final EngineFrame a = new EngineFrame(th, false), c = new EngineFrame(th, false), z = new EngineFrame(th, false);
		try
		{
			for (int box : new int[]{0, 600})
			{
				for (EngineFrame f : new EngineFrame[]{a, c})
				{
					f.width(box > 0 ? th.fitWidth(box) : f.d);
				}
				final long t = steady(a, null, 100000, a.d, 125, null, null) - 40;
				for (EngineFrame f : new EngineFrame[]{a, c})
				{
					f.frame(t, f.d, 0, 0, false, EngineReel.DAMAGE, 150, false, EngineMath.NEVER, EngineMath.NEVER);
				}
				assertTrue("box " + box, a.strip >= 0 && a.st.light == 150 && a.st.bytes == c.st.bytes);
				assertArrayEquals("box " + box, c.pixels(), a.pixels());
				Engine.free(a.st);
				Engine.free(c.st);
			}
			// a store that would pass half the cap is given up, not kept to the whole cap
			Engine.cap = 2000000;
			for (int i = 0; i < 125; i++)
			{
				steady(z, null, 100000 + 40L * i, z.d, 1, null, null);
				assertTrue("tick " + i + ": " + z.st.bytes, z.st.bytes <= Engine.cap / 2);
			}
			assertEquals(-1, z.strip);
		}
		finally
		{
			Engine.cap = cap0;
			for (EngineFrame f : new EngineFrame[]{a, c, z})
			{
				Engine.free(f.st);
			}
		}
		assertEquals(held0, Engine.held);
	}

	/**
	 * M3: the stores of all bars hold at most Engine.cap bytes (one store at most half); the least recently used is freed
	 * first; a bar whose store was freed, or that has no room, draws by the exact path; a width change frees its store.
	 */
	@Test
	public void theStoresKeepToTheCap()
	{
		final EngineTheme th = load("inferno");
		// a bar of an earlier test may still hold a store, which the cap would rightly free first
		CustomHealthbarsPlugin.freeEngine();
		final long cap0 = Engine.cap, held0 = Engine.held;
		final EngineFrame a = new EngineFrame(th, false), b = new EngineFrame(th, false), c = new EngineFrame(th, false);
		final EngineFrame e = new EngineFrame(th, false), z = new EngineFrame(th, false);
		e.fast = 1;
		try
		{
			long t = steady(a, null, 100000, a.d, 125, null, null);
			final long one = a.st.bytes;
			assertTrue("a native store is kept raw: " + one, one > 4000000 && Engine.held == held0 + one);
			t = steady(b, null, t, b.d, 125, null, null);
			t = steady(a, null, t, a.d, 1, null, null);
			assertEquals(held0 + 2 * one, Engine.held);
			// the third store does not fit beside two: the least recently used (b) is freed
			t = steady(c, null, t, c.d, 125, null, null);
			assertTrue(a.st.v != null && b.st.v == null && c.st.bytes == one && Engine.held <= Engine.cap);
			for (int i = 0; i < 20; i++, t += 40)
			{
				for (EngineFrame f : new EngineFrame[]{b, e})
				{
					f.frame(t, f.d * 62 / 100, 0, 0, false, EngineReel.DAMAGE, 100, false, EngineMath.NEVER, EngineMath.NEVER);
				}
				assertEquals(-1, b.strip);
				assertArrayEquals(e.pixels(), b.pixels());
			}
			// a width change frees the bar's store
			final long h1 = Engine.held;
			c.width(th.fitWidth(600));
			assertEquals(h1 - one, Engine.held);
			// a cap a store cannot fit in: nothing kept, the exact frame
			Engine.cap = 1000;
			for (int i = 0; i < 20; i++, t += 40)
			{
				for (EngineFrame f : new EngineFrame[]{z, e})
				{
					f.frame(t, f.d, 0, 0, false, EngineReel.DAMAGE, 100, false, EngineMath.NEVER, EngineMath.NEVER);
				}
				assertEquals(-1, z.strip);
				assertArrayEquals(e.pixels(), z.pixels());
			}
			assertTrue(z.st.v == null && z.st.bytes == 0);
		}
		finally
		{
			Engine.cap = cap0;
			for (EngineFrame f : new EngineFrame[]{a, b, c, z})
			{
				Engine.free(f.st);
			}
		}
		assertEquals(held0, Engine.held);
	}

	/**
	 * The glow makes only the grid rows ya..yb - 1 a tap's light can reach: with every row made instead, no pixel changes,
	 * also after the width changes (the rows left out must not keep an older width's light). The shipped themes, and Starry
	 * with its emission and its emission tap made stronger, so that the outermost rows' light does not round to nothing.
	 */
	@Test
	public void theRowsATapLeavesOutHoldNoLight()
	{
		final StringBuilder bad = new StringBuilder();
		for (int w = 0; w < 4; w++)
		{
			final EngineTheme th = load(w == 3 ? "starry" : SHIPPED[w]);
			if (w == 3)
			{
				java.util.Arrays.fill(th.taps[2].rowGain, 16 * 4096);
				for (EngineTheme.Layer l : th.layers)
				{
					l.emit *= 8;
				}
			}
			final EngineFrame a = new EngineFrame(th, false), b = new EngineFrame(th, false);
			a.fast = 1;
			b.fast = 1;
			int out = 0, diff = 0, lit = 0;
			for (int k = 0; k < th.taps.length; k++)
			{
				out += a.glow.ya[k] > 0 && a.glow.yb[k] < (th.h + 1) / 2 ? 1 : 0;
				b.glow.ya[k] = 0;
				b.glow.yb[k] = (th.h + 1) / 2;
			}
			for (int box : new int[]{600, 330, 200, 600})
			{
				a.width(th.fitWidth(box));
				b.width(th.fitWidth(box));
				for (int i = 80; i < 110; i++)
				{
					frame(a, i % 3, i, 150);
					frame(b, i % 3, i, 150);
					diff += java.util.Arrays.equals(a.pixels(), b.pixels()) ? 0 : 1;
				}
				for (int c = 0; c < a.wd && w == 3; c++)
				{
					lit += a.pixels()[2 * a.glow.yb[2] * a.wd + c] != 0 ? 1 : 0;
				}
			}
			bad.append(diff > 0 ? th.id + (w == 3 ? " (strong): " : ": ") + diff + " of 120 frames; " : "");
			assertTrue("rows are left out", w != 3 || out > 0);
			assertTrue("the last row is lit", w != 3 || lit > 0);
		}
		assertEquals("", bad.toString());
	}

	/** Stretched wider, a pane keeps its number: the id maps take the nearest column (B.5) and never mix two panes. */
	@Test
	public void aStretchedPaneKeepsItsNumber()
	{
		for (String id : new String[]{"glass", "starry"})
		{
			final EngineTheme th = load(id);
			final EngineFrame f = new EngineFrame(th, true);
			for (int box : new int[]{400, 600})
			{
				f.width(th.fitWidth(box));
				frame(f, 0, 80, 100);
				int seen = 0;
				for (int i = 0; i < th.layers.length; i++)
				{
					final EngineTheme.Pic p = th.layers[i].ids;
					for (int o = 0; p != null && o < f.g.ids[i].length; o++)
					{
						final int r = o / f.wd;
						boolean own = false;
						for (int c = 0; c < p.w && !own; c++)
						{
							own = p.v[r * p.w + c] == f.g.ids[i][o];
						}
						assertTrue(id + " box " + box + " layer " + i + ": " + f.g.ids[i][o] + " is not a pane of row " + r, own);
						seen++;
					}
				}
				assertTrue(id, seen > 0);
			}
		}
	}
}
