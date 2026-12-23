package com.customhealthbars;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.junit.Test;
import static com.customhealthbars.EngineMath.NEVER;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Lot D1 tests 18 to 33 and 40 (spec-java-v1 E.1): the frame (B.4 to B.8) of the one engine. */
public class EngineFrameTest
{
	static final int DMG = 0x2F6BFF;

	static EngineTheme ok(String id)
	{
		return EngineThemeTest.ok(id);
	}

	static int[] still(EngineFrame f, int h, int chip, int unsure, boolean kill, int light)
	{
		f.frame(0, h, chip, unsure, kill, DMG, light, true, NEVER, NEVER);
		return f.pixels().clone();
	}

	/** The canvas columns where two frames differ (in the rows r0..r1-1). */
	static boolean[] diff(int[] a, int[] b, int wd, int r0, int r1)
	{
		final boolean[] d = new boolean[wd];
		for (int r = r0; r < r1; r++)
		{
			for (int c = 0; c < wd; c++)
			{
				d[c] |= a[r * wd + c] != b[r * wd + c];
			}
		}
		return d;
	}

	@Test
	public void theEdgeIsExactAtFiveWidths()
	{
		final EngineTheme t = ok("demo-still");
		final EngineFrame f = new EngineFrame(t, false);
		final int c0 = t.fieldLeft, r0 = t.fieldTop, r1 = t.fieldTop + t.fieldRows;
		for (int d : new int[]{60, t.fieldWidth, 196, 596, 1200})
		{
			f.width(d);
			final int wd = f.wd;
			final int[] full = still(f, d, 0, 0, false, 100), empty = still(f, 0, 0, 0, false, 100);
			for (int h = 1; h < d; h++)
			{
				final int[] p = still(f, h, 0, 0, false, 100);
				final int x = h - 1;
				for (int r = r0; r < r1; r++)
				{
					for (int j = 0; j < d; j++)
					{
						final int o = r * wd + c0 + j;
						// live up to X (the rim lies on X and X - 1), lost from X + 1
						if (j < x - 1)
						{
							assertEquals(d + " h " + h + " j " + j, full[o], p[o]);
						}
						else if (j > x)
						{
							assertEquals(d + " h " + h + " j " + j, empty[o], p[o]);
						}
					}
				}
				assertFalse(d + " h " + h, Arrays.equals(diff(p, empty, wd, r0, r1), new boolean[wd]));
				assertTrue(d + " h " + h + ": column X is live", diff(p, empty, wd, r0, r1)[c0 + x]);
			}
		}
	}

	@Test
	public void regionsChipUnsureKill()
	{
		final EngineTheme t = ok("glass");
		final EngineFrame f = new EngineFrame(t, false);
		final int d = t.fieldWidth, c0 = t.fieldLeft;
		final int[][] states = {{d, 0, 0, 0}, {200, 30, 0, 0}, {200, 30, 20, 0}, {200, 0, 0, 1}, {0, 0, 0, 0}, {d, 40, 25, 0}};
		for (int[] s : states)
		{
			still(f, s[0], s[1], s[2], s[3] == 1, 100);
			for (int j = 0; j < d; j++)
			{
				final boolean live = j < s[0], kill = s[3] == 1 && live;
				final boolean chip = !kill && live && j >= s[0] - s[1], unsure = !kill && j >= s[0] - s[1] - s[2] && j < s[0] - s[1];
				final int want = (live ? 1 : 0) | (chip ? 2 : 0) | (unsure ? 4 : 0) | (kill ? 8 : 0);
				assertEquals(Arrays.toString(s) + " j " + j, want, f.g.reg[c0 + j]);
			}
		}
	}

	@Test
	public void chipComesInOverChipInMs()
	{
		final EngineFrame f = new EngineFrame(ok("inferno"), false);
		final int d = f.d;
		f.frame(990, d, 30, 0, false, DMG, 100, false, 1000, NEVER);
		assertEquals(0, f.wc);
		f.frame(1075, d, 30, 0, false, DMG, 100, false, 1000, NEVER);
		assertEquals(2048, f.wc);
		f.frame(1150, d, 30, 0, false, DMG, 100, false, 1000, NEVER);
		assertEquals(4096, f.wc);
		f.frame(1150, d, 30, 0, false, DMG, 100, true, 1000, NEVER);
		assertEquals(4096, f.wc);
		// a table curve whose first value is not 0: still 0 before chipT0
		final EngineTheme t = ok("inferno").copy();
		t.chipInCurve = new int[]{40, 1000, 2000, 4096};
		final EngineFrame g = new EngineFrame(t, false);
		g.frame(990, d, 30, 0, false, DMG, 100, false, 1000, NEVER);
		assertEquals(0, g.wc);
		g.frame(1045, d, 30, 0, false, DMG, 100, false, 1000, NEVER);
		assertEquals(2000, g.wc);
	}

	@Test
	public void killComesInAndBreathes()
	{
		final EngineTheme t = ok("inferno");
		final EngineFrame f = new EngineFrame(t, false);
		final int h = 150;
		f.frame(1000, h, 0, 0, false, DMG, 100, false, NEVER, NEVER);
		assertEquals(NEVER, f.killT0);
		f.frame(2000, h, 0, 0, true, DMG, 100, false, NEVER, NEVER);
		assertEquals(2000, f.killT0);
		assertEquals(0, f.wk);
		f.frame(2200, h, 0, 0, true, DMG, 100, false, NEVER, NEVER);
		assertEquals(2000, f.killT0);
		assertEquals(EngineMath.curve(t.killInCurve, 200, t.killInMs), f.wk);
		assertEquals(2048, f.wk);
		f.frame(2400, h, 0, 0, true, DMG, 100, false, NEVER, NEVER);
		assertEquals(4096, f.wk);
		// breathing (kill layers, breathePeriod, breatheAmp): none at a whole period from killT0, some a quarter later
		final EngineTheme calm = t.copy();
		calm.breatheAmp = 0;
		final EngineFrame g = new EngineFrame(calm, false);
		for (int q = 0; q < 2; q++)
		{
			final long at = 2000 + t.breathePeriod + q * (t.breathePeriod / 4);
			f.frame(at, h, 0, 0, true, DMG, 0, false, NEVER, 2000);
			g.frame(at, h, 0, 0, true, DMG, 0, false, NEVER, 2000);
			assertEquals("quarter " + q, q == 0, Arrays.equals(f.pixels(), g.pixels()));
		}
		f.frame(3000, h, 0, 0, false, DMG, 100, false, NEVER, NEVER);
		assertEquals(NEVER, f.killT0);
		assertEquals(0, f.wk);
		f.frame(3100, h, 0, 0, true, DMG, 100, false, NEVER, 2500);
		assertEquals(4096, f.wk);
	}

	static int ss(long a)
	{
		return EngineMath.ss(a);
	}

	@Test
	public void aHitFadesByAgeInsideFadeMs()
	{
		// a theme that moves (a still one keeps its frame while the KEY holds, as the twin)
		final EngineTheme t = ok("demo-reveal");
		final EngineFrame f = new EngineFrame(t, false);
		final int d = f.d;
		final EngineTheme.Layer live = t.layers[1];
		assertTrue(f.moves);
		assertEquals(EngineTheme.LIVE, live.where);
		f.landed(1000, d, d / 2, false, 0, 0);
		final int[][] want = {{0, 4096}, {75, 4096 - 640}, {150, 2048}, {299, 4096 - ss(EngineMath.rdiv(299 * 4096L, 300))}, {300, -1}, {500, -1}};
		for (int[] w : want)
		{
			f.frame(1000 + w[0], d / 2, 0, 0, false, DMG, 100, false, NEVER, NEVER);
			for (int j = 0; j < d; j++)
			{
				assertEquals("age " + w[0] + " j " + j, j >= d / 2 ? w[1] : -1, f.wold(live, j));
			}
		}
		f.frame(1100, d / 2, 0, 0, false, DMG, 100, true, NEVER, NEVER);
		assertEquals(-1, f.wold(live, d - 1));
	}

	@Test
	public void theNewestChangeWins()
	{
		final EngineFrame f = new EngineFrame(ok("demo-still"), false);
		final int d = f.d;
		f.landed(1000, d, 60, false, 0, 0);
		f.landed(1200, 80, 40, true, 0, 0);
		for (int j = 0; j < d; j++)
		{
			assertEquals("j " + j, j >= 80 ? 1000 : j >= 40 ? 1200 : NEVER, f.g.changed[j]);
			assertEquals("j " + j, j >= 80 ? 0 : j >= 40 ? 3 : 0, f.g.kind[j]);
		}
	}

	@Test
	public void aHealUsesHealMs()
	{
		final EngineTheme t = ok("starry");
		assertTrue(t.healMs != t.fadeMs);
		final EngineFrame f = new EngineFrame(t, false);
		final EngineTheme.Layer sky = t.layers[2];
		assertEquals(-1, sky.afterMs);
		f.landed(1000, 40, 80, false, 0, 0);
		for (int j = 0; j < f.d; j++)
		{
			assertEquals(j >= 40 && j < 80, f.g.healed[j]);
			assertEquals(0, f.g.kind[j]);
		}
		f.frame(1000 + t.healMs - 1, 80, 0, 0, false, DMG, 100, false, NEVER, NEVER);
		assertTrue(f.wold(sky, 50) >= 0);
		f.frame(1000 + t.healMs, 80, 0, 0, false, DMG, 100, false, NEVER, NEVER);
		assertEquals(-1, f.wold(sky, 50));
		// a healed column was lost and is live now: the old kind is the lost side
		assertTrue(f.oldIn(t.layers[0], 50));
		assertFalse(f.oldIn(sky, 50));
	}

	@Test
	public void widthChangeAndForgetClearTheAges()
	{
		final EngineFrame f = new EngineFrame(ok("inferno"), false);
		final int n = f.d;
		f.landed(1000, n, 100, false, 0, 0);
		final int v = f.ageVersion;
		f.width(200);
		assertTrue(f.ageVersion > v);
		for (long c : f.g.changed)
		{
			assertEquals(NEVER, c);
		}
		f.landed(1100, 200, 50, false, 0, 0);
		f.width(n);
		for (long c : f.g.changed)
		{
			assertEquals(NEVER, c);
		}
		f.landed(1200, n, 10, false, 0, 0);
		final int v2 = f.ageVersion;
		f.forget();
		assertTrue(f.ageVersion > v2);
		assertEquals(NEVER, f.g.changed[50]);
		assertFalse(f.g.healed[50]);
	}

	@Test
	public void reduceMotionEqualsTheSettledStill()
	{
		for (String id : new String[]{"inferno", "starry", "glass"})
		{
			final EngineTheme t = ok(id);
			final int d = t.fieldWidth, h62 = EngineMath.rdiv(62L * d, 100);
			final int[][] st = {{d, 0, 0, 0}, {h62, 0, 0, 0}, {d, d - h62, 0, 0}, {h62, 20, 30, 0}, {h62, 0, 0, 1}, {0, 0, 0, 0}};
			for (int[] s : st)
			{
				final EngineFrame a = new EngineFrame(t, false), b = new EngineFrame(t, false);
				a.landed(1000, d, s[0], false, 0, 0);
				a.frame(1050, s[0], s[1], s[2], s[3] == 1, DMG, 100, false, 900, NEVER);
				a.frame(1100, s[0], s[1], s[2], s[3] == 1, DMG, 100, true, 900, NEVER);
				assertArrayEquals(id + " " + Arrays.toString(s), still(b, s[0], s[1], s[2], s[3] == 1, 100), a.pixels());
			}
		}
	}

	@Test
	public void lightZeroDrawsNoGlow()
	{
		for (String id : new String[]{"inferno", "starry"})
		{
			final EngineTheme t = ok(id), bare = t.copy();
			bare.taps = new EngineTheme.Tap[0];
			final EngineFrame a = new EngineFrame(t, false), b = new EngineFrame(bare, false);
			final int d = t.fieldWidth;
			assertArrayEquals(id, still(b, d / 2, 10, 0, false, 0), still(a, d / 2, 10, 0, false, 0));
			a.frame(3000, d / 2, 0, 0, false, DMG, 0, false, NEVER, NEVER);
			b.frame(3000, d / 2, 0, 0, false, DMG, 0, false, NEVER, NEVER);
			assertArrayEquals(id, b.pixels(), a.pixels());
			assertFalse(id, Arrays.equals(still(b, d / 2, 10, 0, false, 100), still(a, d / 2, 10, 0, false, 100)));
		}
	}

	@Test
	public void light150IsQ12Of6144()
	{
		final EngineTheme t = ok("inferno");
		final EngineFrame f = new EngineFrame(t, false);
		final int[][] lq = {{0, 0}, {37, 1516}, {100, 4096}, {150, 6144}};
		for (int[] l : lq)
		{
			still(f, 200, 0, 0, false, l[0]);
			assertEquals(l[1], f.lq);
		}
		// one tap pixel: a pixel the glow lights at 100 is lit more at 150
		final int[] p0 = still(f, 200, 0, 0, false, 0), p1 = still(f, 200, 0, 0, false, 100), p2 = still(f, 200, 0, 0, false, 150);
		int seen = 0;
		for (int i = 0; i < p0.length; i++)
		{
			seen += p0[i] != p1[i] && p1[i] != p2[i] ? 1 : 0;
		}
		assertTrue(seen > 0);
	}

	@Test
	public void aKeptFrameIsNotComposedAgain()
	{
		final EngineFrame f = new EngineFrame(ok("glass"), false);
		final BufferedImage a = f.frame(0, 100, 10, 0, false, DMG, 100, true, NEVER, NEVER);
		final int n = f.composes;
		assertSame(a, f.frame(0, 100, 10, 0, false, DMG, 100, true, NEVER, NEVER));
		assertEquals(n, f.composes);
		f.frame(1000, 100, 10, 0, false, DMG, 100, false, NEVER, NEVER);
		final int m = f.composes;
		assertSame(a, f.frame(1000, 100, 10, 0, false, DMG, 100, false, NEVER, NEVER));
		assertEquals(m, f.composes);
		f.frame(1040, 100, 10, 0, false, DMG, 100, false, NEVER, NEVER);
		assertEquals(m + 1, f.composes);
		f.frame(1040, 101, 10, 0, false, DMG, 100, false, NEVER, NEVER);
		assertEquals(m + 2, f.composes);
	}

	@Test
	public void thePlateIsComposedOncePerState()
	{
		for (String id : new String[]{"inferno", "starry", "glass"})
		{
			final EngineFrame f = new EngineFrame(ok(id), false);
			final int h = f.d / 2;
			for (int k = 0; k < 50; k++)
			{
				f.frame(5000 + 40 * k, h, 0, 0, false, DMG, 100, false, NEVER, NEVER);
			}
			assertEquals(id, 1, f.plates);
			f.frame(7000, h - 1, 0, 0, false, DMG, 100, false, NEVER, NEVER);
			assertEquals(id, 2, f.plates);
		}
	}

	@Test
	public void theGateSitsAtXAtFullHealth()
	{
		final EngineTheme t = ok("starry"), bare = t.copy();
		bare.layers = Arrays.copyOf(t.layers, 8);
		for (int k = 8; k < 11; k++)
		{
			assertEquals(EngineTheme.SPRITE, t.layers[k].kind);
		}
		final EngineFrame a = new EngineFrame(t, false), b = new EngineFrame(bare, false);
		final int d = t.fieldWidth, c0 = t.fieldLeft, wd = a.wd;
		for (int h : new int[]{d, EngineMath.rdiv(62L * d, 100)})
		{
			final boolean[] df = diff(still(a, h, 0, 0, false, 0), still(b, h, 0, 0, false, 0), wd, 0, t.h);
			int lo = wd, hi = -1;
			for (int k = 8; k < 11; k++)
			{
				final EngineTheme.Layer l = t.layers[k];
				lo = Math.min(lo, c0 + h - 1 + l.eOff - l.anchor);
				hi = Math.max(hi, c0 + h - 1 + l.eOff - l.anchor + l.pic.w - 1);
			}
			assertTrue(df[c0 + h - 1]);
			for (int c = 0; c < wd; c++)
			{
				assertTrue("h " + h + " column " + c, !df[c] || c >= lo && c <= hi);
			}
		}
	}

	@Test
	public void particlesStayLeftOfTheEdge()
	{
		for (String id : new String[]{"starry", "demo-particles"})
		{
			final EngineTheme t = ok(id), bare = t.copy();
			bare.parts = new EngineTheme.Emitter[0];
			final EngineTheme.Emitter e = t.parts[0];
			final int d = t.fieldWidth;
			int seen = 0;
			for (int h : new int[]{d, EngineMath.rdiv(62L * d, 100), EngineMath.rdiv(20L * d, 100)})
			{
				final EngineFrame a = new EngineFrame(t, false), b = new EngineFrame(bare, false);
				for (int tt = e.firstMs; tt <= e.firstMs + e.lifeMs; tt += 40)
				{
					a.frame(tt, h, 0, 0, false, DMG, 0, false, NEVER, NEVER);
					b.frame(tt, h, 0, 0, false, DMG, 0, false, NEVER, NEVER);
					final boolean[] df = diff(a.pixels(), b.pixels(), a.wd, 0, t.h);
					for (int c = 0; c < a.wd; c++)
					{
						seen += df[c] ? 1 : 0;
						assertTrue(id + " h " + h + " t " + tt + " c " + c, !df[c] || c <= a.cut);
					}
				}
			}
			assertTrue(id, seen > 0);
		}
	}

	@Test
	public void aOnePixelHitMovesOnlyItsWindow()
	{
		for (String id : new String[]{"inferno", "starry", "glass"})
		{
			final EngineTheme t = ok(id);
			final EngineFrame f = new EngineFrame(t, false);
			int sw = 0;
			for (EngineTheme.Layer l : t.layers)
			{
				sw = l.kind == EngineTheme.SPRITE ? Math.max(sw, l.pic.w) : sw;
			}
			final int d = t.fieldWidth, c0 = t.fieldLeft;
			for (int h : new int[]{d - 1, 200, 100, 30})
			{
				// the window spans the new break X (h - 2) on the left and the old one (h - 1) on the right
				final int x = h - 2;
				final int lo = "inferno".equals(id) ? x - 1 - t.layers[6].fold : "starry".equals(id) ? x - sw : x - 1;
				final int hi = ("inferno".equals(id) ? x + 1 : "starry".equals(id) ? x + sw : x + 18) + 1;
				final boolean[] df = diff(still(f, h, 0, 0, false, 0), still(f, h - 1, 0, 0, false, 0), f.wd, 0, t.h);
				for (int c = 0; c < f.wd; c++)
				{
					assertTrue(id + " h " + h + " j " + (c - c0), !df[c] || c - c0 >= lo && c - c0 <= hi);
				}
				assertTrue(id + " h " + h, df[c0 + x + 1]);
			}
		}
	}

	@Test
	public void everyPixelIsValidPremultiplied()
	{
		for (String id : new String[]{"inferno", "starry", "glass"})
		{
			final EngineTheme t = ok(id);
			final EngineFrame f = new EngineFrame(t, false);
			for (int tt = 0; tt <= 22000; tt += 1000)
			{
				EngineReel.play(f, tt, 100, DMG);
				for (int p : f.pixels())
				{
					final int a = p >>> 24;
					assertTrue(id + " t " + tt, (p >> 16 & 255) <= a && (p >> 8 & 255) <= a && (p & 255) <= a);
				}
			}
		}
	}
	/** Glass and Starry: the Inferno's dead bar keeps burning. A moving theme composes it at each new time. */
	@Test
	public void aDeadBarSettlesAndIsKeptStill()
	{
		for (String id : new String[]{"starry", "glass"})
		{
			final EngineFrame f = new EngineFrame(ok(id), false);
			f.landed(1000, f.th.fieldWidth / 2, 0, false, 0, 0);
			f.frame(1040, 0, 0, 0, false, DMG, 100, false, NEVER, NEVER);
			final int[] ending = f.pixels().clone();
			f.frame(2000, 0, 0, 0, false, DMG, 100, false, NEVER, NEVER);
			final int[] settled = f.pixels().clone();
			assertFalse(id + ": still ending at 40 ms", Arrays.equals(ending, settled));
			f.frame(6000, 0, 0, 0, false, DMG, 100, false, NEVER, NEVER);
			assertArrayEquals(id + ": settled", settled, f.pixels());
			f.frame(6040, 0, 0, 0, false, DMG, 100, true, NEVER, NEVER);
			final int n = f.composes;
			f.frame(9000, 0, 0, 0, false, DMG, 100, true, NEVER, NEVER);
			assertEquals(id + ": kept with Reduce motion", n, f.composes);
		}
	}

	/** The kill's time is that of its first frame, a still one too: once its come-in time has passed it is fully in. */
	@Test
	public void aKillFirstSeenStillIsFullyInWhenMotionReturns()
	{
		final EngineTheme t = ok("inferno");
		final EngineFrame f = new EngineFrame(t, false);
		f.frame(1000, 150, 0, 0, false, DMG, 100, false, NEVER, NEVER);
		f.frame(2000, 150, 0, 0, true, DMG, 100, true, NEVER, NEVER);
		f.frame(2000 + t.killInMs, 150, 0, 0, true, DMG, 100, false, NEVER, NEVER);
		assertEquals(4096, f.wk);
		assertEquals(2000, f.killT0);
	}

}
