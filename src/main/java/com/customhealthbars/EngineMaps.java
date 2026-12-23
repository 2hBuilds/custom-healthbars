package com.customhealthbars;

/**
 * Column maps (spec-java-v1 B.5): per canvas column up to T taps (native column, weight, time offset) and a divisor;
 * a value is rdiv(sum w v, div). Made at a width change, applied to pictures once per width.
 */
final class EngineMaps
{
	final int wd, taps;
	final int[] idx, wt, toff, div;
	final boolean ident, single;

	private EngineMaps(int wd, int[][] rows, int[] divs)
	{
		this.wd = wd;
		int t = 1;
		for (int[] r : rows)
		{
			t = Math.max(t, r.length / 3);
		}
		taps = t;
		idx = new int[wd * t];
		wt = new int[wd * t];
		toff = new int[wd * t];
		div = divs;
		boolean id = true, one = t == 1;
		for (int c = 0; c < wd; c++)
		{
			final int[] r = rows[c];
			for (int i = 0; i < t; i++)
			{
				final int s = i < r.length / 3 ? i : 0;
				idx[c * t + i] = r[3 * s];
				wt[c * t + i] = s == i ? r[3 * s + 1] : 0;
				toff[c * t + i] = r[3 * s + 2];
			}
			id &= t == 1 && r[0] == c && r[2] == 0;
			one &= divs[c] == 1;
		}
		ident = id;
		single = one;
	}

	/**
	 * A boss layer's map for the canvas W0 (field c0, N) at the destination field D: mode 0 stretch (nearest or
	 * linear; area when D < N), 1 repeat (period, fade, mirror, time offset, ends).
	 */
	static EngineMaps make(int mode, boolean nearest, int period, int fade, boolean mirror, int off, int ends, int w0, int c0,
		int n, int d)
	{
		final int wd = w0 - n + d;
		final int[][] rows = new int[wd][];
		final int[] divs = new int[wd];
		for (int c = 0; c < wd; c++)
		{
			rows[c] = new int[]{c < c0 ? c : c - d + n, 1, 0};
			divs[c] = 1;
		}
		final int e = mode == 1 ? Math.min(Math.min(ends, n / 2 - 1), d / 2) : 0;
		final int p = Math.min(period, n - 2 * e);
		final int h2 = fade / 2, dm = d - 2 * e;
		for (int j = 0; j < d; j++)
		{
			final int c = c0 + j;
			if (mode == 1)
			{
				divs[c] = 256;
				if (j < e || j >= d - e)
				{
					rows[c] = new int[]{c0 + (j < e ? j : n - d + j), 256, 0};
					continue;
				}
				final int jm = j - e, k = jm / p, lo = k * p, hi = lo + p;
				if (k > 0 && fade > 0 && jm < lo + h2)
				{
					final int wv = (2 * (jm - lo + h2) + 1) * 256 / (2 * fade);
					rows[c] = new int[]{c0 + e + rep(k - 1, jm, p, mirror), 256 - wv, (k - 1) * off, c0 + e + rep(k, jm, p, mirror), wv, k * off};
				}
				else if (fade > 0 && hi < dm && jm >= hi - h2)
				{
					final int wv = (2 * (jm - hi + h2) + 1) * 256 / (2 * fade);
					rows[c] = new int[]{c0 + e + rep(k, jm, p, mirror), 256 - wv, k * off, c0 + e + rep(k + 1, jm, p, mirror), wv, (k + 1) * off};
				}
				else
				{
					rows[c] = new int[]{c0 + e + rep(k, jm, p, mirror), 256, k * off};
				}
			}
			else if (d == n)
			{
				rows[c] = new int[]{c, 1, 0};
			}
			else if (d > n && nearest)
			{
				rows[c] = new int[]{c0 + (2 * j + 1) * n / (2 * d), 1, 0};
			}
			else if (d > n)
			{
				final int num = (2 * j + 1) * n - d, i = Math.floorDiv(num, 2 * d), f = num - 2 * d * i;
				final int k0 = EngineMath.clip(i, 0, n - 1), k1 = EngineMath.clip(i + 1, 0, n - 1);
				rows[c] = k0 == k1 ? new int[]{c0 + k0, 1, 0} : new int[]{c0 + k0, 2 * d - f, 0, c0 + k1, f, 0};
				divs[c] = k0 == k1 ? 1 : 2 * d;
			}
			else
			{
				rows[c] = area(d, n, j, c0);
				divs[c] = n;
			}
		}
		return new EngineMaps(wd, rows, divs);
	}

	/** A layer's map at d (the Wide bars setting: with stretch a repeat layer stretches, linear, offset 0). */
	static EngineMaps of(EngineTheme t, EngineTheme.Layer l, int d, boolean stretch)
	{
		final boolean rep = l.mode == EngineTheme.REPEAT && !stretch;
		return make(rep ? 1 : 0, !rep && l.mode != EngineTheme.REPEAT && l.nearest, l.period, l.fade, l.mirror, rep ? l.offsetMs : 0,
			l.ends, t.w, t.fieldLeft, t.fieldWidth, d);
	}

	/** The area taps of destination cell j of dn cells over nn native cells (from x0): {k, w, 0} triples. */
	static int[] area(int dn, int nn, int j, int x0)
	{
		final int lo = j * nn, hi = (j + 1) * nn;
		final int[] out = new int[3 * ((hi - 1) / dn - lo / dn + 1)];
		int m = 0;
		for (int k = lo / dn; k <= (hi - 1) / dn; k++)
		{
			final int w = Math.min((k + 1) * dn, hi) - Math.max(k * dn, lo);
			if (w > 0)
			{
				out[m++] = x0 + k;
				out[m++] = w;
				m++;
			}
		}
		return java.util.Arrays.copyOf(out, m);
	}

	private static int rep(int k, int j, int p, boolean mirror)
	{
		int q = j - k * p;
		if (q < 0)
		{
			q = -1 - q;
		}
		if (q >= p)
		{
			q = 2 * p - 1 - q;
		}
		return mirror && k % 2 == 1 ? p - 1 - q : q;
	}

	/**
	 * The map applied to a picture's rows: output row r reads picture row rows[r] (or 0 when rows[r] < 0), every
	 * channel; -> rows.length x wd x ch.
	 */
	short[] apply(EngineTheme.Pic p, int[] rows)
	{
		return apply(p.v, p.w, p.ch, rows, new short[rows.length * wd * p.ch]);
	}

	/** apply into out (the moving path: no allocation). */
	short[] apply(short[] v, int w0, int ch, int[] rows, short[] out)
	{
		for (int r = 0; r < rows.length; r++)
		{
			if (rows[r] < 0)
			{
				java.util.Arrays.fill(out, r * wd * ch, (r + 1) * wd * ch, (short) 0);
				continue;
			}
			final int base = rows[r] * w0;
			for (int c = 0; c < wd; c++)
			{
				final int o = (r * wd + c) * ch;
				for (int k = 0; k < ch; k++)
				{
					if (single)
					{
						out[o + k] = v[(base + idx[c]) * ch + k];
						continue;
					}
					long s = 0;
					for (int i = 0; i < taps; i++)
					{
						s += (long) wt[c * taps + i] * v[(base + idx[c * taps + i]) * ch + k];
					}
					out[o + k] = (short) EngineMath.rdiv(s, div[c]);
				}
			}
		}
		return out;
	}
}
