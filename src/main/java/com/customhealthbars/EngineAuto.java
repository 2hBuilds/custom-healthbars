package com.customhealthbars;

import java.util.ArrayList;
import java.util.List;
import static com.customhealthbars.EngineMath.*;
import static com.customhealthbars.EngineTheme.*;

/**
 * The auto monster route (spec-java-v1 B.9, the twin's AutoTheme): a monster bar w x ih is a boss bar of a DERIVED
 * theme, every picture cut to the field and shrunk by area once per (w, ih, Wide setting), a 1 px ring from the boss
 * frame, the taps scaled. The frame code is the boss frame's.
 */
final class EngineAuto
{
	private final EngineTheme b;
	private final int w, ih, ft, fr, c0, n;
	private final boolean stretch;

	private EngineAuto(EngineTheme b, int w, int ih, boolean stretch)
	{
		this.b = b;
		this.w = w;
		this.ih = ih;
		this.stretch = stretch;
		ft = b.fieldTop;
		fr = b.fieldRows;
		c0 = b.fieldLeft;
		n = b.fieldWidth;
	}

	private int sc(int v)
	{
		return rdiv((long) v * ih, fr);
	}

	/** The derived theme of a monster size (w 30..176, ih 5 / 7 / 9) and Wide setting. */
	static synchronized EngineTheme derive(EngineTheme base, int w, int ih, boolean stretch)
	{
		return new EngineAuto(base, w, ih, stretch).make();
	}

	private EngineTheme make()
	{
		final EngineTheme t = b.copy();
		t.w = w + 2;
		t.h = ih + 2;
		t.boxLeft = 0;
		t.boxTop = 0;
		t.boxWidth = w + 2;
		t.fieldLeft = 1;
		t.fieldWidth = w;
		t.rise = 0;
		t.fieldTop = 1;
		t.fieldRows = ih;
		t.parts = new Emitter[0];
		t.small = true;
		t.ring = new int[2][][];
		final List<Layer> out = new ArrayList<>();
		final int[] at = new int[b.layers.length];
		int k = 0;
		for (int i = 0; i < b.layers.length; i++)
		{
			final Layer l = layer(b.layers[i]);
			at[i] = l == null ? -1 : out.size();
			if (l != null)
			{
				out.add(l);
				k = l.edgeOrSprite() ? k : out.size();
			}
		}
		for (int i = 0; i < at.length; i++)
		{
			at[i] += at[i] >= k ? 1 : 0;
		}
		out.add(k, ring());
		for (Layer l : out)
		{
			l.mapsLike = l.mapsLike >= 0 ? at[l.mapsLike] : -1;
		}
		t.layers = out.toArray(new Layer[0]);
		final List<Tap> taps = new ArrayList<>();
		final int[] tix = new int[b.taps.length];
		for (int i = 0; i < b.taps.length; i++)
		{
			final Tap s = b.taps[i];
			tix[i] = -1;
			if (s.source >= 2 && tix[s.source - 2] < 0)
			{
				continue;
			}
			final Tap q = s.copy();
			q.source = s.source >= 2 ? 2 + tix[s.source - 2] : s.source;
			q.radii = new int[s.radii.length];
			for (int r = 0; r < q.radii.length; r++)
			{
				q.radii[r] = Math.min(8, Math.max(1, sc(s.radii[r])));
			}
			q.rowGain = rowVals(s.rowGain, 0, 0, ih + 2);
			q.clipEdge = sc(s.clipEdge);
			q.edgeFade = fade(s.edgeFade);
			q.leftFade = fade(s.leftFade);
			q.under = s.under >= 0 ? at[s.under] : -1;
			tix[i] = taps.size();
			taps.add(q);
		}
		t.taps = taps.toArray(new Tap[0]);
		return t;
	}

	private int[] fade(int[] f)
	{
		return f == null ? null : new int[]{sc(f[0]), Math.min(8192, rdiv((long) f[1] * fr, ih))};
	}

	/** Derived rows a2..b2-1 of a per-row table read from boss row a (B.9 autoRows; ring rows read one boss row). */
	private int[] rowVals(int[] v, int a, int a2, int b2)
	{
		final int[] o = new int[b2 - a2];
		for (int r = a2; r < b2; r++)
		{
			final boolean edge = r == 0 || r == ih + 1;
			final int[] tp = edge ? new int[]{r == 0 ? ft - 1 : ft + fr, 1} : EngineMaps.area(ih, fr, r - 1, ft);
			long s = 0;
			for (int q = 0; q < tp.length; q += edge ? 2 : 3)
			{
				s += (long) tp[q + 1] * v[clip(tp[q] - a, 0, v.length - 1)];
			}
			o[r - a2] = rdiv(s, edge ? 1 : fr);
		}
		return o;
	}

	/** One derived layer, or null when it lies wholly outside the field (B.9). */
	private Layer layer(Layer l)
	{
		final Layer d = l.copy();
		d.y = 0;
		d.squashCurve = null;
		d.fold = sc(l.fold);
		d.reach = l.reach != 0 ? Math.max(1, sc(l.reach)) : 0;
		if (l.kind == SPRITE)
		{
			final Pic p = l.pic;
			final int h2 = Math.max(1, sc(p.h)), w2 = Math.max(1, sc(p.w));
			final int a2 = 1 + clip(Math.floorDiv((l.r0 + l.y - ft) * ih, fr), 0, ih), b2 = Math.min(ih + 1, a2 + h2);
			if (a2 >= b2)
			{
				return null;
			}
			final short[] s = shrink(p, ident(0, p.h), 0, p.w, w2, h2, false);
			d.pic = new Pic(w2, b2 - a2, 4, java.util.Arrays.copyOf(s, (b2 - a2) * w2 * 4));
			d.r0 = a2;
			d.r1 = b2;
			d.anchor = sc(l.anchor);
			d.wOffset = sc(l.wOffset);
			d.eOff = sc(l.eOff);
			return d;
		}
		final int a2 = 1 + clip(Math.floorDiv((l.r0 - ft) * ih, fr), 0, ih), b2 = 1 + clip(-Math.floorDiv(-(l.r1 - ft) * ih, fr), 0, ih);
		if (a2 >= b2)
		{
			return null;
		}
		d.r0 = a2;
		d.r1 = b2;
		final int[] wx = width(l);
		if (wx[2] > 0)
		{
			d.period = wx[2];
			d.fade = sc(l.fade);
			d.ends = 0;
		}
		else
		{
			d.mode = STRETCH;
			d.nearest = false;
			d.offsetMs = 0;
		}
		final int dw = wx[2] > 0 ? wx[2] : w;
		final int[] rows = new int[fr];
		if (l.kind == STILL)
		{
			for (int i = 0; i < fr; i++)
			{
				final int r = ft + i, s = r - l.y;
				rows[i] = s >= 0 && s < l.pic.h && r >= l.r0 && r < l.r1 ? s : -1;
			}
			d.pic = place(l.pic.ch, shrink(l.pic, rows, wx[0], wx[1], dw, ih, false), dw, ih + 2, 1);
		}
		else if (l.kind == SHEET)
		{
			final short[] all = new short[(w + 2) * (ih + 2) * l.count];
			for (int f = 0; f < l.count; f++)
			{
				for (int i = 0; i < fr; i++)
				{
					final int r = ft + i;
					rows[i] = r >= l.r0 && r < l.r1 ? f * l.fh + clip(r - l.y, 0, l.fh - 1) : -1;
				}
				final short[] one = place(1, shrink(l.pic, rows, wx[0], wx[1], dw, ih, false), dw, ih + 2, 1).v;
				System.arraycopy(one, 0, all, f * one.length, one.length);
			}
			d.pic = new Pic(w + 2, (ih + 2) * l.count, 1, all);
			d.fw = w + 2;
			d.fh = ih + 2;
		}
		else if (l.kind == RIBBON)
		{
			d.xs = new int[w];
			for (int j = 0; j < w; j++)
			{
				d.xs[j] = c0 + (wx[2] > 0 ? (2 * j + 1) * fr / (2 * ih) : (2 * j + 1) * n / (2 * w));
			}
			d.ys = new int[ih + 2];
			for (int r = 0; r < ih + 2; r++)
			{
				d.ys[r] = r == 0 ? ft - 1 : r == ih + 1 ? ft + fr : ft + (2 * r - 1) * fr / (2 * ih);
			}
			d.mode = STRETCH;
			d.period = 1;
			d.fade = 0;
		}
		else if (l.kind == ROWS)
		{
			d.rowGains = rowVals(l.rowGains, l.r0, a2, b2);
		}
		final int[] mx = width(l.mapsLike >= 0 ? b.layers[l.mapsLike] : l);
		final int mw = mx[2] > 0 ? mx[2] : w;
		d.mask = map(l.mask, mx, mw);
		d.sweepMap = map(l.sweepMap, mx, mw);
		d.reveal = map(l.reveal, mx, mw);
		if (l.ids != null)
		{
			d.ids = place(1, shrink(l.ids, ident(ft, fr), mx[0], mx[1], mw, ih, true), mw, ih + 2, 1);
		}
		return d;
	}

	/** {x0, nx, Wn} of a layer's derived width: Wn 0 when it stretches (B.9 width). */
	private int[] width(Layer l)
	{
		if (l.mode != REPEAT || stretch)
		{
			return new int[]{c0, n, 0};
		}
		final int e = Math.min(l.ends, n / 2 - 1), p = Math.min(l.period, n - 2 * e);
		return new int[]{c0 + e, p, Math.max(1, sc(p))};
	}

	private Pic map(Pic m, int[] mx, int mw)
	{
		if (m == null)
		{
			return null;
		}
		final Pic g = place(1, shrink(m.grey, ident(ft, fr), mx[0], mx[1], mw, ih, false), mw, ih + 2, 1);
		for (int i = 0; i < g.v.length; i++)
		{
			g.v[i] = (short) rdiv(g.v[i] * 4096, 255);
		}
		return g;
	}

	private static int[] ident(int r0, int len)
	{
		final int[] r = new int[len];
		for (int i = 0; i < len; i++)
		{
			r[i] = r0 + i;
		}
		return r;
	}

	/** A dw x dh block placed at (1, top) of a canvas (w + 2) x hh, cut at column w. */
	private Pic place(int ch, short[] s, int dw, int hh, int top)
	{
		final short[] o = new short[(w + 2) * hh * ch];
		final int k = Math.min(dw, w);
		for (int r = 0; r < s.length / (dw * ch); r++)
		{
			System.arraycopy(s, r * dw * ch, o, ((top + r) * (w + 2) + 1) * ch, k * ch);
		}
		return new Pic(w + 2, hh, ch, o);
	}

	/**
	 * The picture's rows (rows[i]: picture row, -1 zero) x columns x0..x0+nx-1 shrunk by area to dw x dh, one rounding
	 * (B.9 shrink), or point-sampled (nearest).
	 */
	private static short[] shrink(Pic p, int[] rows, int x0, int nx, int dw, int dh, boolean nearest)
	{
		final int ny = rows.length, ch = p.ch;
		final short[] o = new short[dw * dh * ch];
		final int[][] txs = new int[dw][];
		for (int x = 0; x < dw; x++)
		{
			txs[x] = nearest ? new int[]{x0 + (2 * x + 1) * nx / (2 * dw), 1, 0} : EngineMaps.area(dw, nx, x, x0);
		}
		for (int y = 0; y < dh; y++)
		{
			final int[] ty = nearest ? new int[]{(2 * y + 1) * ny / (2 * dh), 1, 0} : EngineMaps.area(dh, ny, y, 0);
			for (int x = 0; x < dw; x++)
			{
				final int[] tx = txs[x];
				for (int k = 0; k < ch; k++)
				{
					long s = 0;
					for (int a = 0; a < ty.length; a += 3)
					{
						final int r = rows[ty[a]];
						for (int c = 0; c < tx.length && r >= 0; c += 3)
						{
							s += (long) ty[a + 1] * tx[c + 1] * p.v[(r * p.w + tx[c]) * ch + k];
						}
					}
					o[(y * dw + x) * ch + k] = (short) (nearest ? s : rdiv(s, (long) nx * ny));
				}
			}
		}
		return o;
	}

	/** The ring layer (B.9 THE RING): the base's still full-health frame at the native width, Light 0, kept. */
	private Layer ring()
	{
		final int si = stretch ? 1 : 0;
		if (b.ring[si] == null)
		{
			final EngineFrame f = new EngineFrame(b, stretch);
			f.frame(0, n, 0, 0, false, 0x2F6BFF, 0, true, NEVER, NEVER);
			final int[] dst = f.dst;
			final int ww = b.w;
			final int[][] c = new int[3][4];
			for (int k = 0; k < 4; k++)
			{
				long top = 0, bot = 0, side = 0;
				for (int j = c0; j < c0 + n; j++)
				{
					top += ft >= 1 ? dst[4 * ((ft - 1) * ww + j) + k] : 0;
					bot += ft + fr < b.h ? dst[4 * ((ft + fr) * ww + j) + k] : 0;
				}
				for (int r = ft; r < ft + fr; r++)
				{
					side += dst[4 * (r * ww + c0 - 1) + k] + dst[4 * (r * ww + c0 + n) + k];
				}
				c[0][k] = rdiv(top, n);
				c[1][k] = rdiv(side, 2 * fr);
				c[2][k] = rdiv(bot, n);
			}
			b.ring[si] = c;
		}
		final int[][] c = b.ring[si];
		final short[] v = new short[(w + 2) * (ih + 2) * 4];
		for (int r = 0; r < ih + 2; r++)
		{
			for (int x = 0; x < w + 2; x++)
			{
				final int[] col = r == 0 ? c[0] : r == ih + 1 ? c[2] : x == 0 || x == w + 1 ? c[1] : null;
				for (int k = 0; col != null && k < 4; k++)
				{
					v[(r * (w + 2) + x) * 4 + k] = (short) col[k];
				}
			}
		}
		final Layer l = new Layer();
		l.id = "~ring";
		l.pic = new Pic(w + 2, ih + 2, 4, v);
		l.r1 = ih + 2;
		l.eGains = new int[]{4096};
		l.period = 1;
		l.value = -1;
		l.rgChip = -1;
		l.rgUnsure = -1;
		l.rgKill = -1;
		l.afterMs = -1;
		l.alphaK = 10;
		l.cutGain = 4096;
		return l;
	}
}
