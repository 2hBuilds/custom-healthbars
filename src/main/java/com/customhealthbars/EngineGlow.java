package com.customhealthbars;

import java.util.Arrays;
import static com.customhealthbars.EngineMath.*;

/**
 * The glow taps and the particles (spec-java-v1 B.8, B.7.7): half grids, box cascades, the 9/3/3/1 upsample, the
 * column light, onFrame and shade, the fade cover. Buffers are sized at a width change; nothing per frame.
 * A grid cell or column holds its three channels in ONE long, 21 bits each (red lowest), so sums and differences run on
 * all three at once: exact while a value stays below 2^17 (32 full emissions on a pixel), a sum below 2^21.
 */
final class EngineGlow
{
	private static final int F = 0x1FFFFF;
	/** One in every channel. */
	private static final long ONE = 1L | 1L << 21 | 1L << 42;
	private final EngineFrame f;
	private int wd = -1, gh, gw, cl, cr;
	private long[][] grids;
	private long[] cp, vt, ps, up, colv, ra;
	private int[] cw, ef;
	private final boolean[] kept;
	private final int[] u = new int[3], pr = new int[64], pc = new int[64], pv = new int[64];
	/** The grid rows ya..yb - 1 a tap's light can reach (B3): its source's rows and the radii, from the theme alone. */
	final int[] ya, yb;
	private boolean fadeDone;
	/** Lot D3 M2's windows per tap (0: the whole bar): the first column it writes, the first grid cell it makes. */
	final int[] aLo, gLo;

	EngineGlow(EngineFrame f)
	{
		this.f = f;
		aLo = new int[f.th.taps.length];
		gLo = aLo.clone();
		ya = aLo.clone();
		yb = aLo.clone();
		kept = new boolean[aLo.length];
		gh = (f.hh + 1) / 2;
		for (int k = 0; k < aLo.length; k++)
		{
			final EngineTheme.Tap t = f.th.taps[k];
			int a = t.source == 1 ? 0 : t.source == 0 ? gh : ya[t.source - 2], b = t.source == 1 ? gh : t.source == 0 ? 0 : yb[t.source - 2];
			for (EngineTheme.Layer l : f.ls)
			{
				if (t.source == 0 && l.emit > 0)
				{
					a = Math.min(a, l.r0 / 2);
					b = Math.max(b, (l.r1 + 1) / 2);
				}
			}
			for (int r : t.radii)
			{
				a = Math.max(0, a - r);
				b = Math.min(gh, b + r);
			}
			ya[k] = a;
			yb[k] = Math.max(a, b);
		}
	}

	/** Once a frame, before the first tap. */
	void begin()
	{
		final boolean swap = wd != f.wd;
		wd = f.wd;
		gw = (wd + 1) / 2;
		// the grids of the widest width seen (C2): grow-only, not made again at every width swap
		if (cw == null || cw.length < wd)
		{
			grids = new long[aLo.length][gh * gw];
			cp = new long[(gh + 1) * gw];
			vt = new long[gw];
			up = new long[2 * gw];
			cw = new int[wd];
			ef = new int[wd];
			colv = new long[wd];
			ra = new long[wd + 1];
			ps = new long[wd + 17];
		}
		for (int k = 0; k < grids.length && swap; k++)
		{
			// the rows outside ya..yb stay 0: cleared when the row length changes
			Arrays.fill(grids[k], 0);
		}
		Arrays.fill(kept, false);
		fadeDone = false;
	}

	/** v / span in 4096ths, clipped to 0..4096 (rclip(4096 v, span), in ints). */
	private static int part(int v, int span)
	{
		return v <= 0 ? 0 : v >= span ? 4096 : (8192 * v + span) / (2 * span);
	}

	/** Adds a tap's source row r (B.8 SOURCE: the thresholded emission or image), columns from..to - 1, to out. */
	private void row(EngineTheme.Tap t, int r, long[] out, int from, int to)
	{
		final int[] a = t.source == 0 ? f.emit : f.dst;
		final int n = t.source == 0 ? 3 : 4, t0 = t.from, span = t.span;
		final boolean img = t.source == 1, thr = img || t0 != 0 || span != 4080;
		for (int c = from, o = (r * wd + from) * n; c < to; c++, o += n)
		{
			final int x0 = clip(a[o], 0, 4080), x1 = clip(a[o + 1], 0, 4080), x2 = clip(a[o + 2], 0, 4080);
			final int q = thr ? part(Math.max(x0, Math.max(x1, x2)) - t0, span) : 4096;
			if (q > 0)
			{
				out[c] += m12(img ? x0 : a[o], q) | (long) m12(img ? x1 : a[o + 1], q) << 21 | (long) m12(img ? x2 : a[o + 2], q) << 42;
			}
		}
	}

	/** div's factor for a box of radius r: 2^32 / (2 r + 1), rounded up to an even number. */
	private static long inv(int r)
	{
		return ((1L << 32) + 4 * r + 1) / (4 * r + 2) * 2;
	}

	/** Every channel of the box sum s divided by its width (round half up; h: half of it times m), exact below 2^21. */
	private static long div(long s, long m, long h)
	{
		return (s & F) * m + h >>> 32 | ((s >>> 21 & F) * m + h >>> 32) << 21 | ((s >>> 42) * m + h >>> 32) << 42;
	}

	/** A box pass of radius r over the grid's rows y0..y1 - 1, cells c0..gw - 1 (a window's cells near c0 lack their left part). */
	private void box(long[] g, int r, int c0, int y0, int y1)
	{
		final long m = inv(r), h = (2 * r + 1) * (m / 2);
		// along x, then along y: the prefix sums of every column at once, row by row
		for (int y = y0; y < y1; y++)
		{
			box1(g, y * gw + c0, gw - c0, r);
			for (int c = c0, o = (y - y0) * gw; c < gw; c++)
			{
				cp[o + gw + c] = cp[o + c] + g[y * gw + c];
			}
		}
		for (int y = y0; y < y1; y++)
		{
			final int hi = (Math.min(y1, y + r + 1) - y0) * gw, lo = (Math.max(y0, y - r) - y0) * gw, o = y * gw;
			for (int c = c0; c < gw; c++)
			{
				g[o + c] = div(cp[hi + c] - cp[lo + c], m, h);
			}
		}
	}

	/** The columns a tap's light may land on (B.8 COLUMNS, with 16.9 right of the cut) and the fades, into cw, ef. */
	private void cols(EngineTheme.Tap t, int a0)
	{
		if (!fadeDone)
		{
			f.fadeCover();
			fadeDone = true;
		}
		final int lim = f.cut - (f.hasEdge || f.h == 0 ? t.clipEdge : 0);
		// the first and last lit columns (B3)
		cl = wd;
		cr = -1;
		for (int c = 0; c < wd; c++)
		{
			cw[c] = c < a0 ? 0 : c > f.cut ? clip(f.fadeF[c], 0, 4096) : c <= lim ? 4096 : 0;
			if (cw[c] > 0)
			{
				cl = Math.min(cl, c);
				cr = c;
			}
			final int e = t.edgeFade != null && f.hasEdge ? clip((f.x + f.c0 + t.edgeFade[0] - c) * t.edgeFade[1], 0, 4096) : 4096;
			ef[c] = t.onFrame ? 4096 : t.leftFade == null ? e : mul12(e, clip((c - f.c0 - t.leftFade[0]) * t.leftFade[1], 0, 4096));
		}
	}

	/** The upsampled grid row R (B.8 UP), columns a..b, into up. */
	private void upRow(long[] g, int rr, int a, int b)
	{
		final int y = rr >> 1, yn = clip((rr & 1) == 0 ? y - 1 : y + 1, 0, gh - 1);
		for (int i = Math.max(0, (a >> 1) - 1); i <= Math.min(gw - 1, (b >> 1) + 1); i++)
		{
			vt[i] = 3 * g[y * gw + i] + g[yn * gw + i];
		}
		for (int i = a >> 1; i <= b >> 1; i++)
		{
			final long v = 3 * vt[i] + 8 * ONE;
			up[2 * i] = v + vt[Math.max(i - 1, 0)] >>> 4 & 0x1FFFF * ONE;
			up[2 * i + 1] = v + vt[Math.min(i + 1, gw - 1)] >>> 4 & 0x1FFFF * ONE;
		}
	}

	/** The light v at column c into u: the factors q0, q1 (the strength and the row's gain), Light, the fades; the largest. */
	private int lit(long v, int q0, int q1, int c)
	{
		int m = 0;
		for (int ch = 0; ch < 3; ch++, v >>>= 21)
		{
			u[ch] = m12(m12(m12(m12(m12((int) v & F, q0), q1), f.lq), ef[c]), cw[c]);
			m = Math.max(m, u[ch]);
		}
		return m;
	}

	/** Runs tap k (B.8). */
	void tap(int k)
	{
		final EngineTheme.Tap t = f.th.taps[k];
		final int hh = f.hh, c0 = gLo[k], y0 = ya[k], y1 = yb[k];
		final int[] dst = f.dst;
		int str = t.strength;
		if (t.breathe != null && !f.still)
		{
			str = mul12(str, 4096 + rdiv((long) t.breathe[1] * sin16(phase(f.tt, t.breathe[0]) + t.breathe[2]), 16384));
		}
		final long[] g = grids[k];
		final boolean grid = !t.column || t.source >= 2;
		if (t.source >= 2)
		{
			if (!kept[t.source - 2])
			{
				return;
			}
			System.arraycopy(grids[t.source - 2], y0 * gw, g, y0 * gw, (y1 - y0) * gw);
		}
		for (int y = y0; y < y1 && t.source < 2 && grid; y++)
		{
			Arrays.fill(ra, 2 * c0, wd + 1, 0);
			row(t, 2 * y, ra, 2 * c0, wd);
			if (2 * y + 1 < hh)
			{
				row(t, 2 * y + 1, ra, 2 * c0, wd);
			}
			for (int i = c0; i < gw; i++)
			{
				g[y * gw + i] = ra[2 * i] + ra[2 * i + 1] + 2 * ONE >>> 2 & 0x7FFFF * ONE;
			}
		}
		for (int i = 0; i < t.radii.length && grid; i++)
		{
			box(g, t.radii[i], c0, y0, y1);
		}
		kept[k] = !t.column;
		cols(t, aLo[k]);
		if (!t.column)
		{
			// a row's light comes from its grid row and the nearer neighbour
			for (int r = Math.max(0, 2 * y0 - 1); r < Math.min(hh, 2 * y1 + 1); r++)
			{
				if (t.rowGain[r] <= 0)
				{
					continue;
				}
				upRow(g, r, cl, cr);
				for (int c = cl, o = 4 * (r * wd + cl); c <= cr; c++, o += 4)
				{
					// no light here (or light on a clear pixel): every apply leaves dst as it is (exact; add keeps a non-negative alpha)
					if (cw[c] <= 0 || up[c] == 0 && dst[o + 3] >= 0 || t.apply == 1 && dst[o + 3] == 0)
					{
						continue;
					}
					final int m = lit(up[c], str, t.rowGain[r], c);
					if (t.apply == 0)
					{
						dst[o] += u[0];
						dst[o + 1] += u[1];
						dst[o + 2] += u[2];
						dst[o + 3] = Math.max(dst[o + 3], Math.min(4080, mul12(m, 1720)));
						continue;
					}
					final int al = t.apply == 1 ? dst[o + 3] : Math.min(4080, rdiv((long) t.alphaK * m, 10));
					for (int ch = 0; ch < 3; ch++)
					{
						dst[o + ch] = t.apply == 1 ? dst[o + ch] + div80((long) u[ch] * al) : on(dst[o + ch], u[ch], 4080 - al);
					}
					dst[o + 3] = t.apply == 1 ? al : on(dst[o + 3], al, 4080 - al);
				}
			}
			return;
		}
		final int f0 = f.th.fieldTop, fr = f.th.fieldRows, c1 = t.onFrame ? f.c0 : 0, c2 = t.onFrame ? Math.min(f.cut + 1, f.c0 + f.d) : wd;
		Arrays.fill(colv, 0, wd, 0);
		for (int r = f0; r < f0 + fr; r++)
		{
			if (!grid)
			{
				row(t, r, colv, c1, c2);
				continue;
			}
			upRow(g, r, 0, wd - 1);
			for (int c = c1; c < c2; c++)
			{
				colv[c] += up[c];
			}
		}
		for (int c = c1; c < c2; c++)
		{
			final long v = colv[c];
			colv[c] = rdiv(v & F, fr) | (long) rdiv(v >>> 21 & F, fr) << 21 | (long) rdiv(v >>> 42, fr) << 42;
		}
		for (int r : t.radii)
		{
			box1(colv, 0, wd, r);
		}
		for (int r = 0; r < hh; r++)
		{
			if (t.rowGain[r] <= 0)
			{
				continue;
			}
			for (int c = 0; c < wd; c++)
			{
				if (t.onFrame && c == f.c0 && r >= f0 && r < f0 + fr)
				{
					// the frame's light keeps off the field
					c += f.d - 1;
					continue;
				}
				final int o = 4 * (r * wd + c), ia = 4080 - dst[o + 3];
				if (cw[c] <= 0 || (t.onFrame ? ia >= 2040 : ia == 0))
				{
					continue;
				}
				final int m = lit(colv[c], t.rowGain[r], str, c);
				for (int ch = 0; ch < 3; ch++)
				{
					dst[o + ch] += t.onFrame ? u[ch] : div80((long) u[ch] * ia);
				}
				if (!t.onFrame)
				{
					dst[o + 3] = Math.max(dst[o + 3], Math.min(4080, rdiv((long) t.alphaK * div80((long) m * ia), 10)));
				}
			}
		}
		for (int r = f0 + fr; r < hh && t.shade != null && !t.onFrame; r++)
		{
			for (int c = 0; c < wd && c <= f.cut; c++)
			{
				final int o = 4 * (r * wd + c);
				if (cw[c] > 0)
				{
					final int lum = Math.min(Math.max(dst[o], Math.max(dst[o + 1], dst[o + 2])), 4080);
					dst[o + 3] = Math.max(dst[o + 3], Math.min(4080, mul12(mul12(part(lum, t.shade[0]), t.shade[1]), f.lq)));
				}
			}
		}
	}

	/** One box pass along x over n values of a from off (B.8 GRID, the column tap's cascade_x). */
	private void box1(long[] a, int off, int n, int r)
	{
		final long m = inv(r), h = (2 * r + 1) * (m / 2);
		final long[] p = ps;
		// p[i]: the sum of the first i - r values, held at both ends
		long s = 0;
		Arrays.fill(p, 0, r + 1, 0);
		for (int i = 0; i < n; i++)
		{
			s += a[off + i];
			p[i + r + 1] = s;
		}
		Arrays.fill(p, n + r + 1, n + 2 * r + 1, s);
		for (int i = 0; i < n; i++)
		{
			a[off + i] = div(p[i + 2 * r + 1] - p[i], m, h);
		}
	}

	/** The particles of an emitter (B.7.7): at most 64 pixels, summed, added to dst. */
	void particles(EngineTheme.Emitter e)
	{
		final long tt = f.tt;
		if (tt < e.firstMs)
		{
			return;
		}
		final long n = (tt - e.firstMs) / e.everyMs;
		final int tau = (int) (tt - e.firstMs - n * e.everyMs);
		if (tau > e.lifeMs)
		{
			return;
		}
		final int env = sin16((int) (tau * 65536L / (2L * e.lifeMs))), head = rdiv((long) tau * e.speed8, 256);
		final int sx = e.from[(int) (n % e.from.length)] + f.c0 * 256;
		int np = 0;
		for (int j = 0; j < e.tail; j++)
		{
			final int tl = head - e.tailGap8 * j;
			if (tl < 0)
			{
				break;
			}
			final int cx = sx + tl, cy = e.y8 + rdiv((long) e.slope * tl, 100);
			final int amp = rdiv((long) e.peak * env * (e.tail - j), 16384L * e.tail);
			for (int row = (cy >> 8) - 4; row < (cy >> 8) + 4; row++)
			{
				for (int c = (cx >> 8) - 4; c < (cx >> 8) + 4; c++)
				{
					if (row < e.r0 || row >= e.r1 || c < f.c0 || c >= f.c0 + f.d || row < 0 || row >= f.hh || !f.in(e.where, c))
					{
						continue;
					}
					final int v = mul12(mul12(amp, bell(rdiv(Math.abs(256L * c - cx) * 4096, e.sigma8))), bell(rdiv(Math.abs(256L * row - cy) * 4096, e.sigma8)));
					int q = 0;
					while (q < np && (pr[q] != row || pc[q] != c))
					{
						q++;
					}
					if (v <= 0 || q == np && np >= 64)
					{
						continue;
					}
					if (q == np)
					{
						pr[q] = row;
						pc[q] = c;
						pv[q] = 0;
						np++;
					}
					pv[q] += v;
				}
			}
		}
		for (int q = 0; q < np; q++)
		{
			final int o = 4 * (pr[q] * wd + pc[q]);
			for (int k = 0; k < 3; k++)
			{
				f.dst[o + k] += div80((long) pv[q] * e.colour[k]);
			}
		}
	}
}
