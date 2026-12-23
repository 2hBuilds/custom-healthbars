package com.customhealthbars;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import static com.customhealthbars.EngineMath.*;
import static com.customhealthbars.EngineTheme.*;

/**
 * One bar of a theme (spec-java-v1 B.4 to B.7): its state (changed, kind, healed per field column), the regions, the
 * layers bottom to top with COLOUR, coverage, AFTER, GAIN, BLEND and emission, the plate and the kept frame, the
 * edge layers and sprites, the pack. Integers only, as the twin; nothing allocated on the moving path.
 */
final class EngineFrame
{
	static final int[] SMOOTH = {0};
	final EngineTheme th;
	final Layer[] ls;
	final boolean stretch;
	final int c0, n0, hh;
	final boolean moves;
	final boolean[] under;
	final EngineGlow glow;
	Geo g, g2;
	int d, wd, h, chip, unsure, x, cc, uu, cut, dmg, light, wc, wk, we, lq, composes, plates, ageVersion;
	boolean killf, hasEdge, still, youngAny, preEmit, kept, plateKept, dead;
	long t, tt, chipT0, kT0, killT0 = NEVER;
	private long[] key = new long[13], key2 = new long[13], plateKey = new long[14];
	private final int[] s4 = new int[4], d4 = new int[4], dl = new int[1024], lut = new int[256], sq;
	private int[] tk = new int[0];
	private final int[][] rowIds;
	private static final short[] ZERO = new short[4];
	private int dlDmg = -1, recN, cLo, cHi;
	private final int[] recA, recB;
	/** The scratch of the widest width seen, shared by both widths (one is drawn at a time; C2): grow-only. */
	int[] rec, dst, emit, pdst, pemit, gb, cov, wcc, wcol, lift, oldW, ageG, band, kq, fadeF, col;
	short[] src, fsrc, nat;
	private int recRows;
	private EngineTheme.Pic dlRamp;
	/** The clock's speed in percent (D: reserved, 100). */
	int speed = 100;
	/** Lot D3 M4, the tests' switch: bit 1 the fused pass (M1), bit 2 the baked glow delta (M2). */
	int fast = 3;
	/** M1: layer i may be fused (see fusable); rep: the layer whose gain the clocked fused layers share. */
	private final boolean[] fz;
	private final int[] fl, fg, fr, fb2;
	private final short[][] fk;
	private int fn, rep = -1;
	/** The layers drawn fused so far (the tests' witness). */
	int fused;
	/** M2: the loop (ms; 0: the theme does not qualify), its samples, the first layer a tap lies under, the widest fold. */
	private final int loopP, keys, under0;
	private int maxFold, amin;
	/** M2: the taps in the order they run; each tap's radii summed; scratch per tap. */
	private final int[] ord, rs, pd;
	/** M2: this bar's glow store; strip: this frame's first exactly drawn column (-1: not baked). */
	Engine.Store st;
	int strip = -1;
	/** M2: a sample is being made (the plate is neither used nor kept). */
	private boolean smp;
	private int[] sv;
	private byte[] qb, zb;
	private final byte[][] dec = new byte[2][];
	private final int[] dk = {-1, -1};
	private Deflater zip;
	private Inflater unzip;

	/** Per destination field width: the maps, the mapped pictures, the state and the buffers. */
	static final class Geo
	{
		int d, wd;
		EngineMaps[] maps;
		short[][] still, mask, sweep, reveal, ids, first, fk;
		int[] firstKey;
		/** The frame's dst (shared by both widths). */
		int[] dst, reg;
		long[] changed, age;
		int[] kind, sh0, sh1;
		boolean[] healed;
		long endT0;
		BufferedImage image;
		int[] px;
	}

	EngineFrame(EngineTheme th, boolean stretch)
	{
		this.th = th;
		this.stretch = stretch;
		ls = th.layers;
		c0 = th.fieldLeft;
		n0 = th.fieldWidth;
		hh = th.h;
		under = new boolean[ls.length];
		boolean m = th.parts.length > 0;
		for (EngineTheme.Tap tp : th.taps)
		{
			m |= tp.breathe != null;
			if (tp.under >= 0)
			{
				under[tp.under] = true;
			}
		}
		for (Layer l : ls)
		{
			m |= l.clocked(false);
		}
		moves = m;
		sq = new int[hh];
		rowIds = new int[ls.length][];
		recA = new int[ls.length];
		recB = recA.clone();
		for (int i = 0; i < ls.length; i++)
		{
			rowIds[i] = new int[ls[i].r1 - ls[i].r0];
			for (int r = 0; r < rowIds[i].length; r++)
			{
				rowIds[i][r] = r;
			}
			recRows += ls[i].emit > 0 && ls[i].blend <= ADD && !ls[i].edgeOrSprite() ? ls[i].r1 - ls[i].r0 : 0;
		}
		col = new int[4 * hh];
		nat = new short[4 * hh * th.w];
		fz = new boolean[ls.length];
		fl = new int[ls.length];
		fg = fl.clone();
		fr = fl.clone();
		fb2 = fl.clone();
		fk = new short[ls.length][];
		// M2 qualifies (M0, from the data): blur taps without breathe, no particles, not a monster bar; on the live side only
		// sheets of ONE loop move; every layer from the first a tap lies under is replayed from the emission pass at a strip
		int p = 0, kk = 0, u0 = ls.length, o = 0;
		boolean ok = th.taps.length > 0 && th.parts.length == 0 && !th.small;
		ord = new int[th.taps.length];
		rs = ord.clone();
		pd = ord.clone();
		for (int u = 0; u <= ls.length; u++)
		{
			for (int k = 0; k < th.taps.length; k++)
			{
				final EngineTheme.Tap tp = th.taps[k];
				if ((tp.under < 0 ? ls.length : tp.under) == u)
				{
					ord[o++] = k;
					ok &= !tp.column && tp.breathe == null;
					u0 = Math.min(u0, u);
					for (int r : tp.radii)
					{
						rs[k] += r;
					}
				}
			}
		}
		for (int i = 0; i < ls.length; i++)
		{
			final Layer l = ls[i];
			fz[i] = fusable(i);
			maxFold = Math.max(maxFold, l.fold);
			if (l.edgeOrSprite() || l.where > LIVE)
			{
				continue;
			}
			if (l.clocked(true))
			{
				final int lp = l.kind == SHEET && l.fps > 0 ? l.count * 1000 / l.fps : -1;
				ok &= lp > 0 && (p == 0 || lp == p);
				p = lp;
				kk = kk == 0 ? l.count : kk;
			}
			ok &= i < u0 || l.emit > 0 && l.blend <= ADD;
		}
		loopP = ok ? p : 0;
		keys = kk;
		under0 = u0;
		glow = new EngineGlow(this);
		width(n0);
	}

	/**
	 * M1 (spec-java-v1 M1, exact): whether a layer is fused: on every live column its draw() is one fixed blend of a
	 * per-pixel constant and one gain. The page lists the conditions; the frame fuses only with health and no kill.
	 */
	private boolean fusable(int i)
	{
		final Layer l = ls[i], r = rep < 0 ? l : ls[rep];
		if (!(l.kind == STILL && l.where == LIVE && l.mask == null && l.blend <= MUL && l.colour != 2 && l.emit <= 0 && !under[i]
			&& l.fold <= 0 && l.cutGain == 4096 && l.age == null && l.event == 0 && l.reveal == null))
		{
			return false;
		}
		if (!l.clocked(false))
		{
			return true;
		}
		rep = rep < 0 ? i : rep;
		return l.value == r.value && l.light == r.light && l.r0 == r.r0 && l.r1 == r.r1 && Arrays.equals(l.breathe, r.breathe)
			&& Arrays.deepEquals(l.sweep, r.sweep) && l.sweepMapAmp == r.sweepMapAmp && Arrays.equals(l.second, r.second)
			&& l.shAmp == r.shAmp && l.shMin == r.shMin && l.shSpan == r.shSpan && l.shSeed == r.shSeed;
	}

	/** The destination field width d (60..1200; the native N): maps, buffers, forget; the last two widths are kept. */
	void width(int dd)
	{
		if (g != null && g.d == dd)
		{
			return;
		}
		if (g2 != null && g2.d == dd)
		{
			final Geo o = g;
			g = g2;
			g2 = o;
		}
		else
		{
			g2 = g;
			g = geo(dd);
		}
		d = g.d;
		wd = g.wd;
		final int a = hh * wd;
		if (gb == null || gb.length < a)
		{
			rec = new int[5 * wd * recRows];
			dst = new int[4 * a];
			pdst = new int[4 * a];
			emit = new int[3 * a];
			pemit = new int[3 * a];
			gb = new int[a];
			src = new short[4 * a];
			fsrc = new short[4 * a];
			cov = new int[wd];
			wcc = new int[wd];
			wcol = new int[wd];
			lift = new int[wd];
			oldW = new int[wd];
			ageG = new int[wd];
			band = new int[wd];
			kq = new int[wd];
			fadeF = new int[wd];
			sv = new int[loopP > 0 ? 4 * a : 0];
		}
		g.dst = dst;
		Engine.free(st);
		st = null;
		forget();
	}

	private Geo geo(int dd)
	{
		final Geo q = new Geo();
		final int n = ls.length, w = th.w - n0 + dd;
		q.d = dd;
		q.wd = w;
		q.maps = new EngineMaps[n];
		q.still = new short[n][];
		q.mask = new short[n][];
		q.sweep = new short[n][];
		q.reveal = new short[n][];
		q.ids = new short[n][];
		q.first = new short[2 * n][];
		q.firstKey = new int[2 * n];
		final int[] all = new int[hh];
		for (int r = 0; r < hh; r++)
		{
			all[r] = r;
		}
		for (int i = 0; i < n; i++)
		{
			final Layer l = ls[i];
			if (l.mode == PIN)
			{
				continue;
			}
			final EngineMaps m = q.maps[i] = EngineMaps.of(th, l, dd, stretch);
			final int[] rows = new int[l.r1 - l.r0];
			for (int r = l.r0; r < l.r1; r++)
			{
				rows[r - l.r0] = l.kind == STILL && (r - l.y < 0 || r - l.y >= l.pic.h) ? -1 : clip(r - l.y, 0, hh - 1);
			}
			if (l.kind == STILL)
			{
				q.still[i] = m.apply(l.pic, rows);
			}
			final Layer ml = l.mapsLike >= 0 ? ls[l.mapsLike] : l;
			final EngineMaps mm = maps(ml, false, dd);
			q.mask[i] = l.mask == null ? null : mm.apply(l.mask, all);
			q.sweep[i] = l.sweepMap == null ? null : mm.apply(l.sweepMap, all);
			q.reveal[i] = l.reveal == null ? null : mm.apply(l.reveal, all);
			q.ids[i] = l.ids == null ? null : maps(ml, true, dd).apply(l.ids, all);
		}
		// M1: the fused layers' per-pixel constants at this width (COLOUR and alphaMax done; MUL's factor source)
		q.fk = new short[n][];
		for (int i = 0; i < n; i++)
		{
			final Layer l = ls[i];
			final short[] s = q.still[i];
			if (!fz[i] || s == null || l.clocked(false) && !(Arrays.equals(q.ids[i], q.ids[rep]) && Arrays.equals(q.sweep[i], q.sweep[rep])))
			{
				continue;
			}
			final int ch = l.pic.ch == 1 ? 1 : 4;
			final short[] k = q.fk[i] = new short[s.length / ch * 4];
			for (int p = 0; p < k.length; p += 4)
			{
				colour(l, s, p / 4 * ch, 0, 0, null);
				if (l.alphaMax)
				{
					s4[3] = Math.min(4080, rdiv((long) l.alphaK * Math.max(s4[0], Math.max(s4[1], s4[2])), 10));
				}
				for (int c = 0; c < 4; c++)
				{
					k[p + c] = (short) (l.blend == MUL && c < 3 ? div80(s4[c] * 4096L) : s4[c]);
				}
			}
		}
		q.reg = new int[w];
		q.changed = new long[dd];
		q.age = new long[dd];
		q.kind = new int[dd];
		q.sh0 = new int[dd];
		q.sh1 = new int[dd];
		q.healed = new boolean[dd];
		q.image = new BufferedImage(w, hh, BufferedImage.TYPE_INT_ARGB_PRE);
		q.px = ((DataBufferInt) q.image.getRaster().getDataBuffer()).getData();
		return q;
	}

	/** The map of a whole-canvas picture (ids: never mixed) that goes with layer l. */
	private EngineMaps maps(Layer l, boolean ids, int dd)
	{
		final boolean rep = l.mode == REPEAT && !stretch;
		return EngineMaps.make(rep ? 1 : 0, ids && !rep, rep ? l.period : 1, rep && !ids ? l.fade : 0, rep && l.mirror, 0, rep ? l.ends : 0,
			th.w, c0, n0, dd);
	}

	void forget()
	{
		Arrays.fill(g.changed, NEVER);
		Arrays.fill(g.kind, 0);
		Arrays.fill(g.healed, false);
		Arrays.fill(g.sh0, 0);
		Arrays.fill(g.sh1, 0);
		g.endT0 = NEVER;
		killT0 = NEVER;
		ageVersion++;
		kept = false;
		plateKept = false;
	}

	/** A hit or a heal landed at tHit: the field columns between h0 and h1 change (B.6); the newest stamp wins. */
	void landed(long tHit, int h0, int h1, boolean kb, int cb, int ub)
	{
		h0 = clip(h0, 0, d);
		h1 = clip(h1, 0, d);
		for (int j = Math.min(h0, h1); j < Math.max(h0, h1); j++)
		{
			g.changed[j] = tHit;
			g.healed[j] = h1 > h0;
			g.kind[j] = h1 > h0 ? 0 : kb ? 3 : j >= h0 - cb ? 2 : j >= h0 - cb - ub ? 1 : 0;
			g.sh0[j] = h0;
			g.sh1[j] = h1;
		}
		if (h1 != h0)
		{
			g.endT0 = h1 == 0 ? tHit : h1 > h0 ? NEVER : g.endT0;
		}
		ageVersion++;
	}

	/** The frame at t (B.7); chipT0 / killT0 NEVER: unknown (the kill is then stamped on its first frame). */
	BufferedImage frame(long now, int health, int chipPx, int unsurePx, boolean kill, int damage, int lightPct, boolean motionStill,
		long chipAt, long killAt)
	{
		if (dead)
		{
			return null;
		}
		try
		{
			final Geo q = g;
			h = clip(health, 0, d);
			chip = clip(chipPx, 0, h);
			unsure = clip(unsurePx, 0, h - chip);
			t = now;
			still = motionStill;
			tt = still ? 0 : now * speed / 100;
			chipT0 = chipAt;
			dmg = damage;
			light = lightPct;
			lq = rdiv(light * 4096L, 100);
			wc = still || chipAt == NEVER ? 4096 : now >= chipAt ? curve(th.chipInCurve, now - chipAt, th.chipInMs) : 0;
			wk = 0;
			kT0 = killAt;
			if (kill && h > 0)
			{
				if (kT0 == NEVER)
				{
					killT0 = killT0 == NEVER ? now : killT0;
					kT0 = killT0;
				}
				wk = still ? 4096 : curve(th.killInCurve, Math.max(0, now - kT0), th.killInMs);
			}
			else
			{
				killT0 = NEVER;
			}
			we = h > 0 ? 0 : still || q.endT0 == NEVER ? 4096 : curve(SMOOTH, Math.max(0, now - q.endT0), th.endMs);
			final long[] k = key2;
			k[0] = d;
			k[1] = h;
			k[2] = chip;
			k[3] = unsure;
			k[4] = kill ? 1 : 0;
			k[5] = dmg;
			k[6] = light;
			k[7] = still ? 1 : 0;
			k[8] = ageVersion;
			k[9] = wc;
			k[10] = wk;
			k[11] = we;
			k[12] = 0;
			final boolean same = kept && Arrays.equals(k, 0, 12, key, 0, 12);
			key2 = key;
			key = k;
			if (same && (tt == key2[12] || !moves))
			{
				key[12] = tt;
				return q.image;
			}
			key[12] = tt;
			kept = true;
			composes++;
			compose(q);
			return q.image;
		}
		catch (RuntimeException e)
		{
			return fail(e);
		}
	}

	/** A throw while drawing (spec C.4): the theme is refused (one WARN), this bar draws nothing from now on. */
	BufferedImage fail(RuntimeException e)
	{
		dead = true;
		Engine.refuse(th.id, e);
		return null;
	}

	private void compose(Geo q)
	{
		prep(q);
		if (!bake(q))
		{
			whole(-1);
			layers(q, light > 0);
		}
		finish(q);
	}

	/** The regions, the event weights per column and the field columns' ages of this frame's health. */
	private void prep(Geo q)
	{
		x = h - 1;
		killf = h > 0 && key[4] == 1;
		cc = killf ? 0 : x - chip + 1;
		uu = killf ? cc : cc - unsure;
		hasEdge = h > 0 && h < d;
		cut = h == d ? wd - 1 : c0 + x;
		for (int c = 0; c < wd; c++)
		{
			final int j = c - c0, jj = h == d && j >= d ? x : j;
			final boolean live = h > 0 && jj <= x;
			q.reg[c] = (live ? 1 : 0) | (!killf && h > 0 && cc <= jj && jj <= x ? 2 : 0) | (!killf && h > 0 && uu <= jj && jj < cc ? 4 : 0)
				| (live && killf ? 8 : 0);
			wcc[c] = wc;
			if (th.chipSpreadMs > 0 && !still && chipT0 != NEVER && (q.reg[c] & 6) != 0)
			{
				final long a = t - chipT0 - rdiv((long) th.chipSpreadMs * (x - j), Math.max(1, x - uu + 1));
				wcc[c] = a >= 0 ? curve(th.chipInCurve, a, th.chipInMs) : 0;
			}
			wcol[c] = 0;
			lift[c] = (q.reg[c] & 8) != 0 ? th.killLift : (q.reg[c] & 6) != 0 ? th.chipLift : 0;
		}
		youngAny = false;
		for (int j = 0; j < d && !still; j++)
		{
			long a = q.changed[j];
			if (a != NEVER)
			{
				a = t - a;
				if (th.spreadMs > 0 && !q.healed[j])
				{
					a -= rdiv((long) th.spreadMs * (j - q.sh1[j]), Math.max(1, q.sh0[j] - q.sh1[j]));
				}
				youngAny = true;
			}
			q.age[j] = a;
		}
	}

	/** The taps draw the whole bar; s: the strip (see tap; -1: nothing is kept). */
	private void whole(int s)
	{
		Arrays.fill(glow.aLo, 0);
		Arrays.fill(glow.gLo, 0);
		amin = 0;
		strip = s;
	}

	/** The plate, the layers and (taps) the taps in their windows into dst. */
	private void layers(Geo q, boolean taps)
	{
		final int a4 = 4 * hh * wd;
		boolean save = strip >= 0;
		int n = 0;
		for (; n < ls.length; n++)
		{
			final Layer l = ls[n];
			if (l.clocked(false) && !(l.age != null && !youngAny && !l.clocked(true)) || young(l) || l.edgeOrSprite()
				|| light > 0 && under[n] || l.where >= CHIP && l.where <= DAMAGE && (wc != 0 && wc != 4096 || wk != 0 && wk != 4096))
			{
				break;
			}
		}
		for (EngineTheme.Emitter p : th.parts)
		{
			n = Math.min(n, p.after);
		}
		preEmit = false;
		for (EngineTheme.Tap tp : th.taps)
		{
			preEmit |= light > 0 && tp.under >= 0;
		}
		final long[] pk = plateKey;
		final int start = n > 0 && !smp && plateKept && pk[13] == n && Arrays.equals(pk, 0, 12, key, 0, 12) ? n : 0;
		// with preEmit the emission is gathered anew (B6), for the taps alone: the plate's is neither copied nor kept
		final int en = preEmit ? 0 : a4 / 4 * 3;
		System.arraycopy(pdst, 0, dst, 0, start > 0 ? a4 : 0);
		System.arraycopy(pemit, 0, emit, 0, start > 0 ? en : 0);
		Arrays.fill(dst, 0, start > 0 ? 0 : a4, 0);
		Arrays.fill(emit, 0, start > 0 ? 0 : en, 0);
		glow.begin();
		if (preEmit && taps)
		{
			Arrays.fill(emit, 0, a4 / 4 * 3, 0);
			recN = 0;
			for (int i = 0; i < ls.length; i++)
			{
				recA[i] = recN;
				if (ls[i].emit > 0 && !ls[i].edgeOrSprite() && !(ls[i].hide && still))
				{
					draw(i, true);
				}
				recB[i] = recN;
			}
		}
		for (int i = start; i <= ls.length; i++)
		{
			if (i == n && n > 0 && start < n && !smp)
			{
				flush();
				plates++;
				System.arraycopy(dst, 0, pdst, 0, a4);
				System.arraycopy(emit, 0, pemit, 0, en);
				System.arraycopy(key, 0, pk, 0, 12);
				pk[13] = n;
				plateKept = true;
			}
			if (i == ls.length || ls[i].edgeOrSprite() || ls[i].hide && still)
			{
				continue;
			}
			for (int k = 0; k < th.taps.length && taps; k++)
			{
				if (th.taps[k].under == i)
				{
					save = tap(k, save);
				}
			}
			if (preEmit && taps && recB[i] > recA[i])
			{
				flush();
				replay(i, 0, wd);
			}
			else if ((fast & 1) != 0 && q.fk[i] != null && h > 0 && !killf && !(youngAny && young(ls[i]))
				&& (chip == 0 && unsure == 0 || ls[i].rgChip < 0 && ls[i].rgUnsure < 0))
			{
				fl[fn++] = i;
			}
			else
			{
				draw(i, false);
			}
			for (EngineTheme.Emitter p : th.parts)
			{
				if (p.after == i && !still)
				{
					flush();
					glow.particles(p);
				}
			}
		}
		flush();
		for (int k = 0; k < th.taps.length && taps; k++)
		{
			if (th.taps[k].under < 0)
			{
				save = tap(k, save);
			}
		}
	}

	/** Runs tap k after the fused layers waiting; save (M2's strip): first keeps the columns the windowed taps change. */
	private boolean tap(int k, boolean save)
	{
		flush();
		for (int r = 0, w = 4 * (strip - amin); r < hh && save; r++)
		{
			System.arraycopy(dst, 4 * (r * wd + amin), sv, r * w, w);
		}
		glow.tap(k);
		return false;
	}

	/**
	 * M2 (spec-java-v1 M2; not exact, the tolerance test): a steady boss frame of a qualifying theme is drawn without taps,
	 * plus the glow delta (the uncut frame minus the uncut frame without taps) lerped between the two nearest of the
	 * loop's samples (8 bits: v 17 - 192, a sample made the first time it is needed); left of a cut only, the strip from
	 * strip() on drawn exactly. False: the exact path draws (an event, a young column, no store, Reduce motion ...).
	 */
	private boolean bake(Geo q)
	{
		boolean young = false;
		for (Layer l : ls)
		{
			young |= youngAny && young(l);
		}
		if ((fast & 2) == 0 || loopP == 0 || light <= 0 || h <= 0 || young || chip > 0 || unsure > 0 || killf || wc != 4096 || still)
		{
			return false;
		}
		Engine.Store s = st;
		if (s == null || s.d != d || s.light != light)
		{
			Engine.free(s);
			s = st = new Engine.Store(d, light, keys);
			dk[0] = dk[1] = -1;
		}
		final long ph = Math.floorMod(tt, (long) loopP) * keys;
		int k = (int) (ph / loopP), k2 = (k + 1) % keys;
		final int w = (int) (ph % loopP * 256 / loopP), w0 = 256 - w, a4 = 4 * hh * wd;
		if (!Engine.hold(s, 0) || (s.v[k] == null || s.v[k2] == null) && !sample(q, s, s.v[k] == null ? k : k2))
		{
			return false;
		}
		// while the store fills, a missing neighbour is the other sample
		k2 = s.v[k2] == null ? k : k2;
		k = s.v[k] == null ? k2 : k;
		final int sx = strip = h < d ? strip() : wd, sw = 4 * (sx - amin);
		layers(q, sx < wd);
		for (int r = 0; r < hh && sx < wd; r++)
		{
			System.arraycopy(sv, r * sw, dst, 4 * (r * wd + amin), sw);
		}
		for (int i = under0; i < ls.length && sx < wd; i++)
		{
			replay(i, amin, sx);
		}
		final byte[] a = get(s, k, k2, a4), b = get(s, k2, k, a4);
		final int base = 128 * 256 * 17 - 192 * 256 + 128;
		for (int r = 0; r < hh; r++)
		{
			for (int i = 4 * r * wd, e = i + 4 * sx; i < e; i++)
			{
				dst[i] += ((a[i] * w0 + b[i] * w) * 17 + base) >> 8;
			}
		}
		return true;
	}

	/**
	 * M2: the first column of the exact strip at this cut, and each tap's windows (into the glow). The cut changes the
	 * layers from cut - fold + 1 on, or cut (cutGain); a tap's grid cell i reads columns 2i, 2i + 1, its
	 * boxes reach the sum of their radii, its upsample lights columns 2i - 1 to 2i + 2 from it; clipEdge and edgeFade
	 * reach left of the cut (B.8). Forwards: where the change reaches; backwards from there: the columns each tap must
	 * write exactly (aLo) and the cells its grid needs (gLo).
	 */
	private int strip()
	{
		final EngineTheme.Tap[] tp = th.taps;
		final int dl = cut - Math.max(maxFold, 1) + 1;
		int img = dl, s = dl;
		for (int k : ord)
		{
			final EngineTheme.Tap t = tp[k];
			pd[k] = (t.source == 0 ? dl >> 1 : t.source == 1 ? img >> 1 : pd[t.source - 2]) - rs[k];
			int out = Math.min(2 * pd[k] - 1, cut - t.clipEdge + 1);
			if (t.edgeFade != null)
			{
				out = Math.min(out, cut + t.edgeFade[0] - (4095 + Math.max(1, t.edgeFade[1])) / Math.max(1, t.edgeFade[1]));
			}
			img = Math.min(img, out);
			s = Math.min(s, out);
		}
		img = amin = s = Math.max(0, s);
		Arrays.fill(pd, Integer.MAX_VALUE);
		for (int q = ord.length - 1; q >= 0; q--)
		{
			final int k = ord[q], src = tp[k].source;
			glow.aLo[k] = img;
			amin = Math.min(amin, img);
			final int c = glow.gLo[k] = Math.max(0, Math.min(img - 1 >> 1, pd[k]) - rs[k]);
			img = src == 1 ? Math.min(img, 2 * c) : img;
			if (src >= 2)
			{
				pd[src - 2] = Math.min(pd[src - 2], c);
			}
		}
		return s;
	}

	/** M2: makes sample j (the uncut frame and the uncut frame without taps at its time, quantized); false: no room. */
	private boolean sample(Geo q, Engine.Store s, int j)
	{
		final int hs = h, a4 = 4 * hh * wd;
		final long ts = tt;
		// at full health the plate is the sample's too
		smp = h != d;
		h = d;
		tt = ((long) loopP * j + keys - 1) / keys;
		prep(q);
		whole(wd);
		layers(q, true);
		// sv holds the whole frame before its first tap: with the layers above replayed, the frame without taps
		final int[] e = dst, bare = sv;
		dst = bare;
		for (int i = under0; i < ls.length; i++)
		{
			replay(i, 0, wd);
		}
		dst = e;
		if (qb == null || qb.length < a4)
		{
			qb = new byte[a4];
			zb = new byte[a4 + a4 / 8 + 64];
		}
		for (int i = 0; i < a4; i++)
		{
			// rdiv(e - bare + 192, 17) - 128, clipped to a byte
			qb[i] = (byte) (Math.min(255, Math.max(0, e[i] - bare[i] + 200) / 17) - 128);
		}
		h = hs;
		smp = false;
		tt = ts;
		prep(q);
		byte[] v = Arrays.copyOf(qb, a4);
		// above the width where raw samples fit one store: each sample deflated (level 1), two decoded ones kept (get)
		s.z = (long) keys * a4 > Engine.cap / 2;
		if (s.z)
		{
			zip = zip == null ? new Deflater(1) : zip;
			zip.reset();
			zip.setInput(qb, 0, a4);
			zip.finish();
			final int n = zip.deflate(zb);
			v = zip.finished() ? Arrays.copyOf(zb, n) : null;
		}
		if (v == null || !Engine.hold(s, v.length))
		{
			Engine.free(s);
			return false;
		}
		s.v[j] = v;
		return true;
	}

	/** M2: sample j of the store as bytes; a deflated one is inflated into the slot not holding keep. */
	private byte[] get(Engine.Store s, int j, int keep, int a4)
	{
		if (!s.z)
		{
			return s.v[j];
		}
		final int i = dk[0] == j ? 0 : dk[1] == j ? 1 : dk[0] == keep ? 1 : 0;
		if (dk[i] != j)
		{
			dec[i] = dec[i] == null || dec[i].length < a4 ? new byte[a4] : dec[i];
			unzip = unzip == null ? new Inflater() : unzip;
			unzip.reset();
			unzip.setInput(s.v[j]);
			try
			{
				unzip.inflate(dec[i], 0, a4);
			}
			catch (DataFormatException e)
			{
				throw new IllegalStateException(e);
			}
			dk[i] = j;
		}
		return dec[i];
	}

	/** The edge layers and sprites, then the pack. */
	private void finish(Geo q)
	{
		for (int i = 0; i < ls.length; i++)
		{
			if (ls[i].edgeOrSprite() && !(ls[i].hide && still) && (ls[i].always || hasEdge))
			{
				edge(i);
			}
		}
		final int[] px = q.px;
		for (int p = 0; p < px.length; p++)
		{
			final int r = clip(dst[4 * p], 0, 4080), gg = clip(dst[4 * p + 1], 0, 4080), b = clip(dst[4 * p + 2], 0, 4080);
			final int a = Math.max(Math.max(clip(dst[4 * p + 3], 0, 4080), r), Math.max(gg, b));
			px[p] = (a + 8) >> 4 << 24 | (r + 8) >> 4 << 16 | (gg + 8) >> 4 << 8 | (b + 8) >> 4;
		}
	}

	/** Whether the region bits of column c hold the layer's where. */
	boolean in(int where, int c)
	{
		final int r = g.reg[c];
		final int bit = where == LIVE || where == LOST ? 1 : where == CHIP ? 2 : where == UNSURE ? 4
			: where == KILL ? 8 : where == DAMAGE ? 14 : 0;
		return where == ALL || (r & bit) != 0 != (where == LOST);
	}

	private long lim(Layer l, int j)
	{
		return g.healed[j] ? th.healMs : l.afterMs < 0 ? th.fadeMs : l.afterMs;
	}

	/** wOld of field column j for the layer (B.7.4), or -1 when j is not young for it. */
	int wold(Layer l, int j)
	{
		final long lim = lim(l, j), a = g.age[j];
		if (still || g.changed[j] == NEVER || a >= lim || lim <= 0)
		{
			return -1;
		}
		final long age = Math.max(a, 0);
		return l.afterCurve != null ? curve(l.afterCurve, age, lim) : 4096 - ss(rclip(age * 4096, Math.max(lim, 1), 0, 4096));
	}

	private boolean young(Layer l)
	{
		for (int j = 0; j < d && youngAny; j++)
		{
			if (wold(l, j) >= 0)
			{
				return true;
			}
		}
		return false;
	}

	/** Whether the OLD kind of field column j lay in the layer's where. */
	boolean oldIn(Layer l, int j)
	{
		final int k = g.kind[j];
		final boolean hl = g.healed[j];
		switch (l.where)
		{
			case ALL:
				return true;
			case LIVE:
				return !hl;
			case LOST:
				return hl;
			case DAMAGE:
				return k >= 1 && !hl;
			case EDGE:
				return false;
			default:
				return k == (l.where == CHIP ? 2 : l.where == UNSURE ? 1 : 3) && !hl;
		}
	}

	/** The region coverage of column c (B.7.3): the region, its event weight, regionGain, reach, the cut. */
	int regionCov(Layer l, int c)
	{
		final int r = g.reg[c];
		int v = in(l.where, c) ? 4096 : 0;
		if ((r & 6) != 0 && (l.where == CHIP || l.where == UNSURE || l.where == DAMAGE))
		{
			v = mul12(v, wcc[c]);
		}
		if ((r & 8) != 0 && (l.where == KILL || l.where == DAMAGE))
		{
			v = mul12(v, wk);
		}
		v = rg(l, r, v);
		if (l.where == LOST && l.reach > 0 && (c <= c0 + x || c > c0 + x + l.reach))
		{
			v = 0;
		}
		return l.liveSide() && c > cut ? 0 : v;
	}

	/** regionGain (B.7.3) of the region bits r on v. */
	private static int rg(Layer l, int r, int v)
	{
		v = (r & 2) != 0 && l.rgChip >= 0 ? mul12(v, l.rgChip) : v;
		v = (r & 4) != 0 && l.rgUnsure >= 0 ? mul12(v, l.rgUnsure) : v;
		return (r & 8) != 0 && l.rgKill >= 0 ? mul12(v, l.rgKill) : v;
	}

	/** The source of layer i over its rows: a cached mapped picture or this frame's sheet / ribbon values. */
	private short[] source(int i, Layer l)
	{
		final Geo q = g;
		final int r0 = l.r0, n = l.r1 - r0;
		if (l.kind == SHEET)
		{
			final EngineMaps m = q.maps[i];
			final int loop = l.count * 1000 / l.fps, nt = m.taps, fw = l.fw;
			final short[] pv = l.pic.v;
			// the drawn columns only (B2; the fold reads right of the break), the time once per column
			// and tap (K.5), then row by row (B5)
			final int hi = Math.min(wd - 1, Math.max(cHi, c0 + x + l.fold));
			if (tk.length < 4 * nt * wd)
			{
				tk = new int[4 * nt * wd];
			}
			final int[] k = tk;
			for (int c = cLo; c <= hi; c++)
			{
				for (int tp = 0, e = 4 * c * nt; tp < nt; tp++, e += 4)
				{
					final long tm = Math.floorMod(tt + m.toff[c * nt + tp], loop) * l.fps;
					final int ki = (int) (tm / 1000);
					k[e] = ki * l.fh * fw + m.idx[c * nt + tp];
					k[e + 1] = (ki + 1) % l.count * l.fh * fw + m.idx[c * nt + tp];
					k[e + 2] = (int) (tm % 1000 * 256 / 1000);
					k[e + 3] = m.ident ? 1 : m.wt[c * nt + tp];
				}
			}
			for (int r = 0; r < n; r++)
			{
				final int row = clip(r0 + r - l.y, 0, l.fh - 1) * fw;
				for (int c = cLo; c <= hi; c++)
				{
					long acc = 0;
					for (int e = 4 * c * nt; e < 4 * (c + 1) * nt; e += 4)
					{
						final int w = k[e + 2];
						acc += (long) ((pv[k[e] + row] * (256 - w) + pv[k[e + 1] + row] * w + 128) >> 8) * k[e + 3];
					}
					src[r * wd + c] = (short) (m.ident ? acc : m.div[c] == 256 ? acc + 128 >> 8 : rdiv(acc, m.div[c]));
				}
			}
			return src;
		}
		if (l.kind != RIBBON)
		{
			return q.still[i];
		}
		final boolean cont = l.mode == REPEAT && !stretch, nv = !cont && l.xs == null;
		final int w = nv ? th.w : wd, cols = l.xs != null ? l.xs.length : cont ? d : n0;
		final short[] out = nv ? nat : src;
		Arrays.fill(out, 0, 4 * n * w, (short) 0);
		final int rs = (int) (Math.floorMod(tt, l.rayMs) * l.rayRate / 1000);
		for (int bi = 0; bi < l.bands.length; bi++)
		{
			final int[] b = l.bands[bi];
			final int p1 = phase(tt, b[7]), p2 = phase(tt, b[8]);
			for (int j = 0; j < cols; j++)
			{
				final long xx = 2L * (l.xs != null ? l.xs[j] : c0 + j) - l.xOff;
				final int a1 = (int) (((xx * b[5] + 256) >> 9) + p1 + b[9]) & 0xFFFF, a2 = (int) (((xx * b[6] + 256) >> 9) - p2 + b[10]) & 0xFFFF;
				final int yc = l.yc8 - b[0] - ((b[1] * sin16(a1) + b[2] * sin16(a2) + 8192) >> 14);
				final int u = Math.min(4096, rdiv(Math.abs(l.foldMix[0] * sin16(a1 + 16384) + l.foldMix[1] * sin16(a2 + 16384)), l.rfold[1]));
				final int fold = 4096 + mul12(l.rfold[0], mul12(u, u));
				final long pos = (2 * xx + (long) l.gap * bi) * 256 + rs;
				final int fr = (int) (pos & 255), nr = l.rv.length;
				final int rv = (l.rv[(int) Math.floorMod(pos >> 8, nr)] * (256 - fr) + l.rv[(int) Math.floorMod((pos >> 8) + 1, nr)] * fr + 128) >> 8;
				final int rays = clip(l.ray[0] + mul12(l.ray[1], rv), l.ray[2], l.ray[3]);
				for (int r = 0; r < n; r++)
				{
					final int dy = yc - 256 * (l.ys != null ? l.ys[r0 + r] : r0 + r);
					final int z = rdiv(Math.abs(dy) * 4096L, dy < 0 ? b[3] : b[4]);
					final int bl = bell(mul12(z, 7094));
					if (bl == 0)
					{
						// below the band the rows only move away from it: nothing more in this column
						if (dy < 0)
						{
							break;
						}
						continue;
					}
					final int gg = mul12(mul12(bl, rays), fold);
					final int tp = mul12(l.top, Math.min(4096, dy < 0 ? 0 : z));
					final int o = 4 * (r * w + c0 + j);
					for (int k = 0; k < 3; k++)
					{
						out[o + k] += mul12(gg, mul12((long) b[11 + k] * (4096 - tp) + (long) b[14 + k] * tp, 1));
					}
				}
			}
		}
		if (nv)
		{
			q.maps[i].apply(nat, th.w, 4, rowIds[i], src);
		}
		return src;
	}

	/** COLOUR of one source sample into s4 (B.7.2): normal, or lerped toward the damage look by w. */
	private void colour(Layer l, short[] s, int o, int w, int lift, short[] first)
	{
		final int[] p = s4;
		if (l.kind == ROWS)
		{
			p[0] = l.rowGains[Math.min(o / wd, l.rowGains.length - 1)];
			return;
		}
		final boolean grey = l.kind == SHEET || l.pic != null && l.pic.ch == 1;
		final int gv = grey ? clip(s[o], 0, 255) : 0;
		for (int k = 0; k < 4; k++)
		{
			p[k] = l.kind == FLAT ? l.flat[k] : !grey ? s[o + k] : l.ramp != null ? l.ramp.v[4 * gv + k] : 16 * gv;
		}
		if (w <= 0 || l.colour != 2)
		{
			return;
		}
		final int a = grey ? 4080 : p[3], gx = grey ? gv : clip(Math.max(p[0], Math.max(p[1], p[2])) >> 4, 0, 255);
		final int lum = mul12(1229L * p[0] + 2417L * p[1] + 451L * p[2], 1);
		final int[] dk = d4;
		for (int k = 0; k < 4; k++)
		{
			final long dc = (dmg >> (16 - 8 * k)) & 255;
			if (l.dramp != null)
			{
				final int c = lerp12(rdiv((l.dramp.v[4 * gx] >> 4) * dc * 16 + (l.dramp.v[4 * gx + 1] >> 4) * 4080L, 255), 4080, lift);
				dk[k] = first != null ? first[o + k] : k == 3 ? a : grey ? c : div80((long) c * a);
			}
			else
			{
				dk[k] = grey ? (l.ramp != null ? dlut(l)[4 * gv + k] : p[k]) : k == 3 ? p[3]
					: div80((long) lerp12(div80(lum * dc * 16), 4080, lift) * p[3]);
			}
		}
		for (int k = 0; k < 4; k++)
		{
			p[k] = lerp12(p[k], dk[k], w);
		}
	}

	/** The derived damage ramp of a grey layer's ramp for the damage colour (s4.11), one kept. */
	private int[] dlut(Layer l)
	{
		if (dlDmg != dmg || dlRamp != l.ramp)
		{
			dlDmg = dmg;
			dlRamp = l.ramp;
			final int[] dr = {(dmg >> 16) & 255, (dmg >> 8) & 255, dmg & 255};
			final int m = Math.max(dr[0], Math.max(dr[1], dr[2]));
			for (int gv = 0; gv < 256; gv++)
			{
				final short[] r = l.ramp.v;
				final int s = Math.max(r[4 * gv], Math.max(r[4 * gv + 1], r[4 * gv + 2]));
				final int t2 = Math.min(4096, rdiv((long) s * th.rampBoost, 4080)), mm = mul12(th.rampWhite, t2);
				for (int k = 0; k < 3; k++)
				{
					final int hue = mul12((long) (m > 0 ? rdiv(dr[k] * 4096L, m) : 0) * (4096 - mm) + (long) new int[]{3359, 3686, 4096}[k] * mm, 1);
					dl[4 * gv + k] = mul12(mul12(hue, t2), 4080);
				}
				dl[4 * gv + 3] = r[4 * gv + 3];
			}
		}
		return dl;
	}

	/** GAIN (B.7.5) of layer i into gb over its rows; false when the layer has no gain term. */
	private boolean gain(int i, Layer l)
	{
		final Geo q = g;
		final boolean breathe = l.breathe != null && !still, shim = l.ids != null && !still, sweep = l.sweep != null && !still;
		final boolean kb = killf && (l.where == KILL || l.where == DAMAGE || l.where == LIVE) && !still && th.breathePeriod > 0 && kT0 != NEVER;
		if (l.value < 0 && !l.light && !breathe && !shim && !sweep && l.age == null && l.event == 0 && l.reveal == null && !kb)
		{
			return false;
		}
		int pre = l.value >= 0 ? l.value : 4096;
		pre = l.light ? mul12(pre, lq) : pre;
		pre = breathe ? mul12(pre, 4096 + rdiv((long) l.breathe[1] * sin16(phase(tt, l.breathe[0]) + l.breathe[2]), 16384)) : pre;
		if (shim)
		{
			lut[0] = 4096;
			for (int k = 1; k < 256; k++)
			{
				final int p = l.shMin + hash16(k, 0, l.shSeed) % l.shSpan, ph = hash16(k, 1, l.shSeed), s1 = sin16(phase(tt, p) + ph);
				final int s = l.second == null ? s1
					: rdiv((10L - l.second[1]) * s1 + (long) l.second[1] * sin16(phase(tt, Math.max(1, rdiv((long) l.second[0] * p, 100))) + 2 * ph), 10);
				lut[k] = 4096 + rdiv((long) l.shAmp * s, 16384);
			}
		}
		for (int c = cLo; c <= cHi && sweep; c++)
		{
			int bs = 0;
			for (int[] b : l.sweep)
			{
				long u = Math.floorMod(tt + b[1], b[0]) * 65536L / b[0];
				u -= (b[5] * sin16((int) u) + 8192) >> 14;
				final long c8 = (c0 - b[4]) * 256L - 128 + rdiv((long) (d + 2 * b[4]) * 256 * u, 65536);
				bs += mul12(b[2], bell(rdiv(Math.abs(c * 256L - c8) * 16, b[3])));
			}
			band[c] = 4096 + bs;
			kq[c] = rclip(bs * 4096L, l.sweep[0][2] == 0 ? 1 : l.sweep[0][2], 0, 6144);
		}
		if (l.age != null)
		{
			final int last = curve(l.age, 1000000000L, 1);
			for (int c = cLo; c <= cHi; c++)
			{
				final int j = c - c0;
				ageG[c] = youngAny && j >= 0 && j < d && q.changed[j] != NEVER ? curve(l.age, Math.max(q.age[j], 0), th.fadeMs) : last;
			}
		}
		final int ev = l.event == 1 ? wc : l.event == 2 ? wk : l.event == 3 ? we : 4096 - we;
		long reach = 1000000;
		if (l.reveal != null && chipT0 != NEVER && !still)
		{
			final long a = t - chipT0;
			reach = a >= (l.revealCurve[0] > 0 ? (long) (l.revealCurve.length - 1) * l.revealCurve[0] : 0) ? reach : curve(l.revealCurve, a, 1);
		}
		final int kg = kb ? 4096 + mul12(rdiv((long) th.breatheAmp * sin16(phase(Math.max(0, t - kT0), th.breathePeriod)), 16384), wk) : 0;
		final short[] ids = q.ids[i], sm = q.sweep[i], rm = q.reveal[i];
		for (int r = l.r0; r < l.r1; r++)
		{
			for (int c = cLo; c <= cHi; c++)
			{
				final int p = r * wd + c;
				int gv = pre;
				gv = shim ? mul12(gv, lut[ids[p]]) : gv;
				gv = sweep ? mul12(gv, sm == null ? band[c] : mul12(band[c], 4096 + mul12(l.sweepMapAmp, mul12(sm[p], kq[c])))) : gv;
				gv = l.age != null ? mul12(gv, ageG[c]) : gv;
				gv = l.event > 0 ? mul12(gv, ev) : gv;
				gv = rm != null ? mul12(gv, (q.reg[c] & 2) != 0 ? (int) Math.max(0, Math.min(4096, (reach - rm[p]) * l.soft)) : 4096) : gv;
				gb[(r - l.r0) * wd + c] = kb ? mul12(gv, kg) : gv;
			}
		}
		return true;
	}

	/** The damage look's weight of column c for the layer (B.7.2), into wcol. */
	private void wcol(Layer l, int c)
	{
		final int rg = g.reg[c];
		wcol[c] = (rg & 2) != 0 && l.colourOn < 2 ? wcc[c] : (rg & 4) != 0 && l.colourOn == 0 ? mul12(wcc[c], th.unsureMix)
			: (rg & 8) != 0 && l.colourOn != 1 ? wk : 0;
	}

	/** M1: draws the fused layers waiting (fl) in one pass over the live pixels, in registers, one gain per pixel. */
	private void flush()
	{
		final int lo = cLo, hi = cHi, gr = rep < 0 ? 0 : ls[rep].r0;
		int gq = -1;
		for (int f = 0; f < fn; f++)
		{
			final Layer l = ls[fl[f]];
			if (l.clocked(false) && gq < 0)
			{
				cLo = 0;
				cHi = cut;
				gq = gain(rep, ls[rep]) ? 1 : 0;
			}
			fk[f] = g.fk[fl[f]];
			fr[f] = l.r0;
			fb2[f] = l.blend;
			fg[f] = l.clocked(false) ? (gq == 1 ? -1 : 4096) : mul12(l.value >= 0 ? l.value : 4096, l.light ? lq : 4096);
		}
		for (int r = 0; r < hh && fn > 0; r++)
		{
			for (int c = 0, p = 4 * r * wd; c <= cut; c++, p += 4)
			{
				int d0 = dst[p], d1 = dst[p + 1], d2 = dst[p + 2], d3 = dst[p + 3];
				for (int f = 0; f < fn; f++)
				{
					final short[] k = fk[f];
					final int s = 4 * ((r - fr[f]) * wd + c), bl = fb2[f];
					if (s < 0 || s >= k.length)
					{
						continue;
					}
					final int gv = fg[f] < 0 ? gb[(r - gr) * wd + c] : fg[f];
					if (bl == MUL)
					{
						// lerp12(4096, k, 4096) is k
						d0 = mul12(d0, gv == 4096 ? k[s] : lerp12(4096, k[s], gv));
						d1 = mul12(d1, gv == 4096 ? k[s + 1] : lerp12(4096, k[s + 1], gv));
						d2 = mul12(d2, gv == 4096 ? k[s + 2] : lerp12(4096, k[s + 2], gv));
						continue;
					}
					final int v0 = m12(k[s], gv), v1 = m12(k[s + 1], gv), v2 = m12(k[s + 2], gv), v3 = m12(k[s + 3], gv);
					final int ia = 4080 - v3;
					if (bl == ADD || ia == 4080)
					{
						d0 += v0;
						d1 += v1;
						d2 += v2;
						d3 = Math.max(d3, v3);
						continue;
					}
					d0 = on(d0, v0, ia);
					d1 = on(d1, v1, ia);
					d2 = on(d2, v2, ia);
					d3 = on(d3, v3, ia);
				}
				dst[p] = d0;
				dst[p + 1] = d1;
				dst[p + 2] = d2;
				dst[p + 3] = d3;
			}
		}
		fused += fn;
		fn = 0;
		cLo = lo;
		cHi = hi;
	}

	/** Draws layer i (B.7.1 to B.7.6); emitOnly: its emission alone (the taps under a layer, B.7 step 5). */
	private void draw(int i, boolean emitOnly)
	{
		final Geo q = g;
		final Layer l = ls[i];
		final int r0 = l.r0, n = l.r1 - r0, ch = l.kind == ROWS || l.kind == SHEET || l.pic != null && l.pic.ch == 1 ? 1 : 4;
		cLo = wd;
		cHi = -1;
		for (int c = 0; c < wd; c++)
		{
			wcol(l, c);
			cov[c] = regionCov(l, c);
			oldW[c] = -1;
			final int j = c - c0, w = j >= 0 && j < d && youngAny ? wold(l, j) : -1;
			if (w >= 0)
			{
				final boolean o = oldIn(l, j);
				if (cov[c] > 0 && !o)
				{
					cov[c] = mul12(cov[c], 4096 - w);
				}
				else if (cov[c] == 0 && o)
				{
					oldW[c] = w;
				}
			}
			if (cov[c] > 0 || oldW[c] >= 0)
			{
				cLo = Math.min(cLo, c);
				cHi = c;
			}
		}
		if (cHi < 0)
		{
			return;
		}
		if (!emitOnly)
		{
			flush();
		}
		final short[] s = source(i, l);
		final boolean live = l.liveSide(), gsrc = l.kind == ROWS;
		short[] sf = s;
		final int e = c0 + x + 1, fk = Math.min(l.fold, Math.min(wd - 1 - e, e));
		if (fk > 0 && live && hasEdge && s != null)
		{
			sf = fsrc;
			System.arraycopy(s, 0, sf, 0, n * wd * ch);
			for (int r = 0; r < n; r++)
			{
				for (int jj = 0; jj < fk; jj++)
				{
					for (int k = 0; k < ch; k++)
					{
						final int a = (r * wd + e - 1 - jj) * ch + k;
						sf[a] = (short) Math.max(sf[a], sf[(r * wd + e + jj) * ch + k] * (fk - jj) / fk);
					}
				}
			}
		}
		final short[] first = l.colourFirst && l.dramp != null && l.colour == 2 ? first(i, l) : null;
		final boolean hasGain = gain(i, l), cutting = !gsrc && l.cutGain != 4096 && live && hasEdge;
		final short[] mask = q.mask[i];
		// an empty P4 sample drawn OVER or ADD leaves dst as it is (s, the emission and the kept pixel are 0): exact to skip
		final boolean skip0 = l.blend <= ADD && ch == 4 && first == null && s != null;
		for (int r = 0; r < n; r++)
		{
			for (int c = cLo; c <= cHi; c++)
			{
				final int cv = cov[c], o = r * wd + c;
				if (cv == 0 || skip0 && sf[4 * o] == 0 && sf[4 * o + 1] == 0 && sf[4 * o + 2] == 0 && sf[4 * o + 3] == 0)
				{
					continue;
				}
				colour(l, sf, o * ch, wcol[c], lift[c], first == null ? null : q.first[2 * i + ((q.reg[c] & 8) != 0 ? 1 : 0)]);
				if (cutting && c == cut)
				{
					for (int k = 0; k < 4; k++)
					{
						s4[k] = mul12(s4[k], l.cutGain);
					}
				}
				blend(l, mask == null ? cv : mul12(cv, mask[(r0 + r) * wd + c]), hasGain ? gb[o] : 4096, (r0 + r) * wd + c, c <= cut, emitOnly);
			}
		}
		for (int c = cLo; c <= cHi; c++)
		{
			final int w = oldW[c];
			if (w < 0)
			{
				continue;
			}
			final int j = c - c0, kd = q.kind[j], age = (int) Math.min(Math.max(q.age[j], 0), 1 << 30);
			final int ms = l.afterMs < 0 ? th.fadeMs : l.afterMs;
			final int wv = kd == 2 ? (l.colourOn < 2 ? 4096 : 0) : kd == 1 ? (l.colourOn == 0 ? th.unsureMix : 0) : kd == 3 && l.colourOn != 1 ? 4096 : 0;
			final int lift = kd == 3 ? th.killLift : kd >= 1 ? th.chipLift : 0;
			for (int r = 0; r < n; r++)
			{
				colour(l, s, (r * wd + c) * ch, wv, lift, null);
				System.arraycopy(s4, 0, col, 4 * r, 4);
			}
			if (l.squashCurve != null && !gsrc)
			{
				final int b = l.squashBase - r0, hs = clip(curve(l.squashCurve, age, ms), 0, b);
				for (int k = 0; k < 4; k++)
				{
					for (int dd = b - 1; dd >= 0; dd--)
					{
						// only the source rows overlapping [a0, a0 + b) (B4): the rows before and after add 0
						final int a0 = (dd - b + hs) * b;
						long sum = 0;
						for (int sr = a0 >= 0 ? a0 / hs : b; sr < b && sr * hs < a0 + b; sr++)
						{
							sum += (long) (Math.min((sr + 1) * hs, a0 + b) - Math.max(sr * hs, a0)) * col[4 * sr + k];
						}
						sq[dd] = a0 >= 0 ? rdiv(sum, b) : 0;
					}
					for (int dd = 0; dd < b; dd++)
					{
						col[4 * dd + k] = sq[dd];
					}
				}
			}
			final int ag = l.afterGain != null && !gsrc ? curve(l.afterGain, age, ms) : 4096;
			for (int r = 0; r < n; r++)
			{
				for (int k = 0; k < 4; k++)
				{
					s4[k] = ag == 4096 ? col[4 * r + k] : mul12(col[4 * r + k], ag);
				}
				blend(l, mask == null ? w : mul12(w, mask[(r0 + r) * wd + c]), hasGain ? gb[r * wd + c] : 4096, (r0 + r) * wd + c, true, emitOnly);
			}
		}
	}

	/** colourFirst (B.7.2): the dramp look of the native picture per lift in use, through the layer's map, kept. */
	private short[] first(int i, Layer l)
	{
		final Geo q = g;
		for (int s = 0; s < 2; s++)
		{
			final int lift = s == 1 ? th.killLift : th.chipLift;
			if (q.first[2 * i + s] == null || q.firstKey[2 * i + s] != dmg)
			{
				final short[] nat = new short[l.pic.v.length];
				for (int p = 0; p < nat.length; p += 4)
				{
					colour(l, l.pic.v, p, 4096, lift, null);
					for (int k = 0; k < 4; k++)
					{
						nat[p + k] = (short) s4[k];
					}
				}
				final int[] rows = new int[l.r1 - l.r0];
				for (int r = 0; r < rows.length; r++)
				{
					rows[r] = clip(l.r0 + r - l.y, 0, l.pic.h - 1);
				}
				q.first[2 * i + s] = q.maps[i].apply(new EngineTheme.Pic(l.pic.w, l.pic.h, 4, nat), rows);
				q.firstKey[2 * i + s] = dmg;
			}
		}
		return q.first[2 * i];
	}

	/** BLEND (B.7.6) of s4 at pixel p with coverage cv and gain gv; the emission at c <= cut (or always: emitAll). */
	private void blend(Layer l, int cv, int gv, int p, boolean emitAll, boolean emitOnly)
	{
		final int[] s = s4;
		final boolean gsrc = l.kind == ROWS;
		if (emitOnly && l.blend > ADD)
		{
			return;
		}
		if (!gsrc && l.alphaMax)
		{
			s[3] = Math.min(4080, rdiv((long) l.alphaK * Math.max(s[0], Math.max(s[1], s[2])), 10));
		}
		if (gv != 4096 && l.blend == ADD && !gsrc)
		{
			for (int k = 0; k < 4; k++)
			{
				s[k] = mul12(s[k], gv);
			}
		}
		else
		{
			cv = mul12(cv, gv);
		}
		final int o = 4 * p;
		if (l.blend <= ADD)
		{
			for (int k = 0; k < 4 && cv != 4096; k++)
			{
				s[k] = mul12(s[k], cv);
			}
			if (l.emit > 0 && emitAll && (emitOnly || !preEmit))
			{
				for (int k = 0; k < 3; k++)
				{
					emit[3 * p + k] += mul12(s[k], l.emit);
				}
			}
			if (emitOnly)
			{
				// O10: the layer's pixels are kept and laid on dst in the main pass (replay), not drawn twice
				final int[] rc = rec;
				rc[recN] = o;
				System.arraycopy(s, 0, rc, recN + 1, 4);
				recN += 5;
				return;
			}
			if (l.blend == OVER)
			{
				over(dst, o, s, 0);
			}
			else
			{
				dst[o] += s[0];
				dst[o + 1] += s[1];
				dst[o + 2] += s[2];
				dst[o + 3] = Math.max(dst[o + 3], s[3]);
			}
		}
		else if (l.blend == MUL)
		{
			for (int k = 0; k < 3; k++)
			{
				dst[o + k] = mul12(dst[o + k], lerp12(4096, gsrc ? s[0] : div80(s[k] * 4096L), cv));
			}
		}
		else
		{
			final int w = mul12(cv, div80(dst[o + 3] * 4096L));
			for (int k = 0; k < 3; k++)
			{
				dst[o + k] = lerp12(dst[o + k], s[k], w);
			}
		}
	}

	/** Lays layer i's kept pixels (its emission pass) on dst columns lo..hi - 1: the main pass's OVER / ADD, same values. */
	private void replay(int i, int lo, int hi)
	{
		final int[] rc = rec;
		final boolean add = ls[i].blend == ADD;
		int row = 0;
		for (int e = recA[i]; e < recB[i]; e += 5)
		{
			// a window's pixels come row by row (no young column under M2)
			final int o = rc[e];
			while (hi < wd && o >= row + 4 * wd)
			{
				row += 4 * wd;
			}
			if (hi < wd && (o < row + 4 * lo || o >= row + 4 * hi))
			{
				continue;
			}
			if (!add)
			{
				over(dst, o, rc, e + 1);
				continue;
			}
			for (int k = 0; k < 3; k++)
			{
				dst[o + k] += rc[e + 1 + k];
			}
			dst[o + 3] = Math.max(dst[o + 3], rc[e + 4]);
		}
	}

	/** OVER of the P4 pixel s[so..so+3] on dst[o..]. */
	private static void over(int[] dst, int o, int[] s, int so)
	{
		final int ia = 4080 - s[so + 3];
		for (int k = 0; k < 4; k++)
		{
			dst[o + k] = on(dst[o + k], s[so + k], ia);
		}
	}

	/** An edge layer or a sprite (B.7.8): at the break X (or the cut), no AFTER, no emission. */
	private void edge(int i)
	{
		final Geo q = g;
		final Layer l = ls[i];
		final int n = l.r1 - l.r0, x0 = (l.at == 1 ? c0 + x : cut) + l.eOff - l.anchor, e = c0 + x + l.eOff;
		final boolean sprite = l.kind == SPRITE, span = !sprite || l.blend <= ADD;
		// gain and the damage weight over the drawn columns only (B2): a sprite's span, the edge gains' columns
		cLo = span ? Math.max(0, sprite ? x0 : e - l.eGains.length + 1) : 0;
		cHi = span ? Math.min(wd - 1, sprite ? x0 + l.pic.w - 1 : e) : wd - 1;
		final boolean hasGain = gain(i, l);
		for (int c = cLo; c <= cHi; c++)
		{
			wcol(l, c);
		}
		if (sprite)
		{
			final EngineTheme.Pic sp = l.pic;
			for (int c = cLo; c <= cHi; c++)
			{
				for (int r = 0; r < n; r++)
				{
					final int sr = r - l.y, sc = c - x0;
					final boolean on = sr >= 0 && sr < sp.h && sc >= 0 && sc < sp.w;
					colour(l, on ? sp.v : ZERO, on ? 4 * (sr * sp.w + sc) : 0, wcol[c], lift[c], null);
					blend(l, 4096, hasGain ? gb[r * wd + c] : 4096, (l.r0 + r) * wd + c, false, false);
				}
			}
			return;
		}
		final short[] s = source(i, l), mask = q.mask[i];
		final int ch = l.kind == ROWS || l.pic != null && l.pic.ch == 1 ? 1 : 4;
		for (int qi = 0; qi < l.eGains.length; qi++)
		{
			final int c = e - qi;
			if (c < 0 || c >= wd)
			{
				continue;
			}
			final int cv = rg(l, q.reg[c], l.eGains[qi]);
			for (int r = 0; r < n; r++)
			{
				final int o = r * wd + c;
				colour(l, s, o * ch, wcol[c], lift[c], null);
				blend(l, mask == null ? cv : mul12(cv, mask[(l.r0 + r) * wd + c]), hasGain ? gb[o] : 4096, (l.r0 + r) * wd + c, false, false);
			}
		}
	}

	/** The largest AFTER fade of an emitting over / add layer's old-only part per column (16.9), into fadeF. */
	void fadeCover()
	{
		Arrays.fill(fadeF, 0);
		for (int i = 0; i < ls.length && youngAny && !still; i++)
		{
			final Layer l = ls[i];
			if (l.edgeOrSprite() || l.hide && still || l.emit <= 0 || l.blend > ADD)
			{
				continue;
			}
			for (int j = 0; j < d; j++)
			{
				final int w = wold(l, j), c = c0 + j;
				if (w >= 0 && oldIn(l, j) && regionCov(l, c) <= 0)
				{
					fadeF[c] = Math.max(fadeF[c], w);
				}
			}
		}
	}

	int[] pixels()
	{
		return g.px;
	}
}
