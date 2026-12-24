package com.customhealthbars;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.image.Raster;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * One theme in memory (spec-java-v1 B.1 to B.3): the kept keys of theme.json format 1 read into int fields, the
 * pictures as P4 / grey samples. Immutable after load. A refused theme keeps only its one reason ({@link #why}).
 */
final class EngineTheme implements Cloneable
{
	static final int ALL = 0, LIVE = 1, LOST = 2, CHIP = 3, UNSURE = 4, KILL = 5, DAMAGE = 6, EDGE = 7;
	static final int STILL = 0, SHEET = 1, FLAT = 2, ROWS = 3, SPRITE = 4, RIBBON = 5;
	static final int STRETCH = 0, REPEAT = 1, PIN = 2;
	static final int OVER = 0, ADD = 1, MUL = 2, LIFT = 3;
	private static final String WHERE = "where:all|live|lost|chip|unsure|kill|damage|edge";
	private static final String[] KINDS = {"still", "sheet", "flat", "rows", "sprite", "ribbon"};

	/** A picture: w x h samples of ch channels (4: P4 premultiplied; 1: grey 0..255 or a Q12 map). */
	static final class Pic
	{
		final int w, h, ch;
		final short[] v;
		/** A Q12 map's grey8 picture (the auto route shrinks the grey, B.9). */
		Pic grey;

		Pic(int w, int h, int ch, short[] v)
		{
			this.w = w;
			this.h = h;
			this.ch = ch;
			this.v = v;
		}
	}

	static final class Layer implements Cloneable
	{
		String id;
		int kind, fw, fh, count, fps, anchor;
		Pic pic, ramp, dramp, ids, sweepMap, reveal, mask;
		int[] flat, rowGains, rv, ray, rfold, foldMix, xs, ys, eGains, breathe, second, age, revealCurve, afterCurve,
			squashCurve, afterGain;
		int[][] bands, sweep;
		int rayMs, rayRate, yc8, xOff, gap, top, where, eOff, reach, r0, r1, y, mode, period, offsetMs, fade, at, wOffset,
			ends, colour, colourOn, value, shAmp, shMin, shSpan, shSeed, sweepMapAmp, event, soft, rgChip, rgUnsure, rgKill,
			cutGain, fold, afterMs, squashBase, blend, alphaK, emit, mapsLike = -1;
		boolean always, nearest, mirror, colourFirst, light, alphaMax, hide;

		Layer copy()
		{
			try
			{
				return (Layer) super.clone();
			}
			catch (CloneNotSupportedException e)
			{
				throw new IllegalStateException(e);
			}
		}

		boolean edgeOrSprite()
		{
			return where == EDGE || kind == SPRITE;
		}

		/** Whether the layer moves by the clock (ageless: the age gain aside). */
		boolean clocked(boolean ageless)
		{
			return kind == SHEET || kind == RIBBON || breathe != null || ids != null || sweep != null || event > 0
				|| reveal != null || age != null && !ageless;
		}

		boolean liveSide()
		{
			return where >= LIVE && where != LOST && where != EDGE;
		}
	}

	static final class Tap implements Cloneable
	{
		int source, from, span, apply, strength, alphaK, clipEdge, under;
		boolean column, onFrame;
		int[] radii, rowGain, edgeFade, leftFade, breathe, shade;

		Tap copy()
		{
			try
			{
				return (Tap) super.clone();
			}
			catch (CloneNotSupportedException e)
			{
				throw new IllegalStateException(e);
			}
		}
	}

	static final class Emitter
	{
		int firstMs, everyMs, lifeMs, y8, slope, speed8, tail, tailGap8, sigma8, peak, r0, r1, where, after;
		int[] from, colour;
	}

	String id, why;
	/** A monster bar's derived theme (B.9): no glow store (lot D3 M3). */
	boolean small;
	int w, h, boxLeft, boxTop, boxWidth, boxHeight, fieldLeft, fieldWidth, rise, fieldTop, fieldRows;
	int nameX, numberEnd, textY, markerRow, labelGap, lineTop, lineRows;
	int[] mark, chipInCurve, killInCurve;
	int chipLift, killLift, unsureMix, rampBoost, rampWhite;
	int chipInMs, killInMs, fadeMs, healMs, endMs, spreadMs, chipSpreadMs, breathePeriod, breatheAmp;
	Layer[] layers;
	Tap[] taps;
	Emitter[] parts;

	int fitWidth(int boxW)
	{
		return boxW - (boxWidth - fieldWidth);
	}

	/** A shallow copy (the auto route's derived theme, B.9). */
	EngineTheme copy()
	{
		try
		{
			return (EngineTheme) super.clone();
		}
		catch (CloneNotSupportedException e)
		{
			throw new IllegalStateException(e);
		}
	}

	/** The auto ring's three P4 colours per Wide setting (B.9), made once. */
	int[][][] ring = new int[2][][];

	/** Loads a theme folder; never throws: a refused theme has {@link #why}. */
	static EngineTheme load(String id, Engine.Opener op, Gson gson)
	{
		final EngineTheme t = new EngineTheme();
		t.id = id;
		try
		{
			new Loader(t, op).read(gson);
		}
		catch (EngineJson.Refused e)
		{
			t.why = e.getMessage();
		}
		catch (RuntimeException | IOException e)
		{
			t.why = "theme " + id + ": : not valid JSON: " + e.getMessage();
		}
		return t;
	}

	private static final class Loader
	{
		final EngineTheme t;
		final Engine.Opener op;
		final EngineJson j;
		final Map<String, Pic> pics = new HashMap<>();
		final Map<String, int[]> curves = new HashMap<>();

		Loader(EngineTheme t, Engine.Opener op)
		{
			this.t = t;
			this.op = op;
			j = new EngineJson(t.id);
		}

		void read(Gson gson) throws IOException
		{
			final JsonObject o;
			try (InputStream in = op.open(t.id + "/theme.json"))
			{
				if (in == null)
				{
					throw j.no("theme.json", "missing");
				}
				try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8))
				{
					o = gson.fromJson(r, JsonObject.class);
				}
				catch (RuntimeException e)
				{
					throw j.no("", "not valid JSON: " + e.getMessage());
				}
			}
			if (!o.has("format") || !"1".equals(o.get("format").toString()))
			{
				throw j.no("format", o.has("format") ? "format " + o.get("format") + " is not supported (this engine reads format 1)" : "missing");
			}
			j.read(o, "", "", "format", "id", "name", "family", "version", "canvas", "text", "knobs", "damage", "events", "kill",
				"curves", "layers", "glow", "particles", "waivers");
			final String fid = j.s(o, "id", "", null);
			if (!fid.equals(t.id))
			{
				throw j.no("id", "id \"" + fid + "\" does not match its folder \"" + t.id + "\"");
			}
			j.s(o, "name", "", null);
			int[] v = j.read(j.obj(o, "canvas", "", true), "canvas",
				"w h boxLeft boxTop boxWidth boxHeight=42 fieldLeft fieldWidth rise=-1 fieldTop=-1 fieldRows=-1");
			t.w = j.range(v[0], "canvas.w", 16, 512);
			t.h = j.range(v[1], "canvas.h", 8, 128);
			t.boxLeft = v[2];
			t.boxTop = v[3];
			t.boxWidth = v[4];
			t.boxHeight = v[5];
			t.fieldLeft = j.range(v[6], "canvas.fieldLeft", 1, t.w - 2);
			t.fieldWidth = j.range(v[7], "canvas.fieldWidth", 1, t.w - 1 - t.fieldLeft);
			t.rise = v[8] < 0 ? t.boxTop : v[8];
			t.fieldTop = j.range(v[9] < 0 ? t.boxTop : v[9], "canvas.fieldTop", 0, t.h - 1);
			t.fieldRows = j.range(v[10] < 0 ? t.boxHeight : v[10], "canvas.fieldRows", 1, t.h - t.fieldTop);
			final JsonObject x = j.obj(o, "text", "", true);
			v = j.read(x, "text", "nameX=9 numberEnd=9 textY=28 markerRow labelGap=13 lineTop lineRows", "mark");
			t.nameX = v[0];
			t.numberEnd = v[1];
			t.textY = v[2];
			t.markerRow = v[3];
			t.labelGap = v[4];
			t.lineTop = v[5];
			t.lineRows = v[6];
			t.mark = j.col(x, "mark", "text", "FFFFFF");
			v = j.read(j.obj(o, "damage", "", false), "damage", "chipLift=0 killLift=0 unsureMix=2048 rampBoost=6554 rampWhite=2253");
			t.chipLift = v[0];
			t.killLift = v[1];
			t.unsureMix = v[2];
			t.rampBoost = v[3];
			t.rampWhite = v[4];
			v = j.read(j.obj(o, "kill", "", false), "kill", "breathePeriod=2200 breatheAmp=410");
			t.breathePeriod = j.range(v[0], "kill.breathePeriod", 0, 1 << 20);
			t.breatheAmp = v[1];
			final JsonObject cv = j.obj(o, "curves", "", false);
			for (String n : cv.keySet())
			{
				final String p = EngineJson.at("curves", n);
				final JsonObject co = j.obj(cv.get(n), p);
				final int step = j.range(j.read(co, p, "stepMs=40", "v")[0], p + ".stepMs", 1, 1000);
				final int[] vals = j.req(co, "v", p, 1, 2048);
				if (curve(n, "") != null)
				{
					throw j.no(p, "unknown key");
				}
				final int[] tab = new int[vals.length + 1];
				tab[0] = step;
				System.arraycopy(vals, 0, tab, 1, vals.length);
				curves.put(n, tab);
			}
			final JsonObject e = j.obj(o, "events", "", false);
			v = j.read(e, "events", "chipInMs=150 killInMs=400 fadeMs=300 healMs=300 endMs=300 spreadMs=0 chipSpreadMs=0",
				"chipInCurve", "killInCurve");
			t.chipInMs = v[0];
			t.killInMs = v[1];
			t.fadeMs = v[2];
			t.healMs = v[3];
			t.endMs = v[4];
			t.spreadMs = v[5];
			t.chipSpreadMs = v[6];
			t.chipInCurve = curve(j.s(e, "chipInCurve", "events", "smooth"), "events.chipInCurve");
			t.killInCurve = curve(j.s(e, "killInCurve", "events", "smooth"), "events.killInCurve");
			final JsonArray la = j.list(o, "layers", "", 24);
			if (la.size() == 0)
			{
				throw j.no("layers", "missing");
			}
			t.layers = new Layer[la.size()];
			for (int i = 0; i < t.layers.length; i++)
			{
				t.layers[i] = layer(j.obj(la.get(i), "layers[" + i + "]"), "layers[" + i + "]");
			}
			for (int i = 0; i < t.layers.length; i++)
			{
				final JsonObject lo = la.get(i).getAsJsonObject();
				t.layers[i].mapsLike = lo.has("mapsLike") ? ref(lo, "mapsLike", "layers[" + i + "]") : -1;
			}
			final JsonArray ga = j.list(o, "glow", "", 4);
			t.taps = new Tap[ga.size()];
			for (int i = 0; i < t.taps.length; i++)
			{
				t.taps[i] = tap(j.obj(ga.get(i), "glow[" + i + "]"), "glow[" + i + "]", i);
			}
			final JsonArray pa = j.list(o, "particles", "", 2);
			t.parts = new Emitter[pa.size()];
			for (int i = 0; i < t.parts.length; i++)
			{
				t.parts[i] = emitter(j.obj(pa.get(i), "particles[" + i + "]"), "particles[" + i + "]");
			}
		}

		int[] curve(String n, String path)
		{
			final int b = Arrays.asList(EngineMath.BUILT).indexOf(n);
			final int[] c = b >= 0 ? new int[]{-b} : curves.get(n);
			if (c == null && !path.isEmpty())
			{
				throw j.no(path, "no curve \"" + n + "\"");
			}
			return c;
		}

		int[] curve(JsonObject o, String key, String path)
		{
			return o.has(key) ? curve(j.s(o, key, path, null), EngineJson.at(path, key)) : null;
		}

		int ref(JsonObject o, String key, String path)
		{
			final String n = j.s(o, key, path, null);
			for (int i = 0; i < t.layers.length; i++)
			{
				if (t.layers[i].id.equals(n))
				{
					return i;
				}
			}
			throw j.no(EngineJson.at(path, key), "no layer \"" + n + "\"");
		}

		Pic pic(JsonObject o, String key, String path, int ww, int hh, String kinds) throws IOException
		{
			return o.has(key) ? pic(j.s(o, key, path, null), EngineJson.at(path, key), ww, hh, kinds) : null;
		}

		Layer layer(JsonObject o, String p) throws IOException
		{
			final Layer L = new Layer();
			int[] v = j.read(o, p, WHERE + " y=0 colour:painted|ramp|damage colourOn:damage|chip|kill colourFirst:false|true"
				+ " cutGain=4096 fold=0 blend:over|add|mul|lift alpha:picture|max alphaK=10 emit=0 still:keep|hide swap:false|true",
				"id", "src", "edge", "rows", "width", "ramp", "dramp", "gain", "regionGain", "after", "mask", "mapsLike");
			L.id = j.s(o, "id", p, null);
			L.where = v[0];
			L.y = v[1];
			L.colour = v[2];
			L.colourOn = v[3];
			L.colourFirst = v[4] == 1;
			L.cutGain = v[5];
			L.fold = v[6];
			L.blend = v[7];
			L.alphaMax = v[8] == 1;
			L.alphaK = v[9];
			L.emit = v[10];
			L.hide = v[11] == 1;
			final String ep = EngineJson.at(p, "edge"), wp = EngineJson.at(p, "width"), ap = EngineJson.at(p, "after");
			final JsonObject eo = j.obj(o, "edge", p, false);
			v = j.read(eo, ep, "offset=0 reach=0 always:false|true", "gains");
			L.eOff = v[0];
			L.reach = v[1];
			L.always = v[2] == 1;
			L.eGains = j.ints(eo, "gains", ep, new int[]{4096}, 1, 16);
			final int[] rows = j.ints(o, "rows", p, new int[]{0, t.h}, 2, 2);
			if (rows[0] < 0 || rows[0] >= rows[1] || rows[1] > t.h)
			{
				throw j.no(EngineJson.at(p, "rows"), "must be 0.." + t.h + ", is [" + rows[0] + ", " + rows[1] + "]");
			}
			L.r0 = rows[0];
			L.r1 = rows[1];
			v = j.read(j.obj(o, "width", p, false), wp,
				"mode:stretch|repeat|pin sample:linear|nearest period=1 offsetMs=0 mirror:false|true fade=0 at:left|x|edge offset=0 ends=0");
			L.mode = v[0];
			L.nearest = v[1] == 1;
			L.period = j.range(v[2], wp + ".period", 1, 4096);
			L.offsetMs = v[3];
			L.mirror = v[4] == 1;
			L.fade = j.range(v[5], wp + ".fade", 0, 1 << 20);
			L.at = v[6];
			L.wOffset = v[7];
			L.ends = j.range(v[8], wp + ".ends", 0, t.fieldWidth / 2);
			L.ramp = pic(o, "ramp", p, 256, 1, "RGBA RGB");
			L.dramp = pic(o, "dramp", p, 256, 1, "RGB");
			L.mask = map(o, "mask", p);
			src(L, j.obj(o, "src", p, true), EngineJson.at(p, "src"));
			if (L.mode == PIN && L.kind != SPRITE)
			{
				throw j.no(wp + ".mode", "must be one of stretch, repeat; is \"pin\"");
			}
			gain(L, j.obj(o, "gain", p, false), EngineJson.at(p, "gain"));
			v = j.read(j.obj(o, "regionGain", p, false), EngineJson.at(p, "regionGain"), "chip=-1 unsure=-1 kill=-1");
			L.rgChip = v[0];
			L.rgUnsure = v[1];
			L.rgKill = v[2];
			final JsonObject a = j.obj(o, "after", p, false);
			L.afterMs = j.read(a, ap, "ms=-1", "curve", "squash", "gain")[0];
			L.afterCurve = curve(a, "curve", ap);
			L.afterGain = curve(a, "gain", ap);
			if (a.has("squash"))
			{
				final JsonObject sq = j.obj(a, "squash", ap, true);
				L.squashBase = j.range(j.read(sq, ap + ".squash", "base", "curve")[0], ap + ".squash.base", L.r0 + 1, L.r1);
				L.squashCurve = curve(j.s(sq, "curve", ap + ".squash", null), ap + ".squash.curve");
			}
			return L;
		}

		void src(Layer L, JsonObject s, String p) throws IOException
		{
			L.kind = -1;
			for (String k : s.keySet())
			{
				final int i = Arrays.asList(KINDS).indexOf(k);
				if (i < 0 && !"frame count fps ramp index parts anchor".contains(k) || i >= 0 && L.kind >= 0)
				{
					throw j.no(p, "must be one of " + String.join(", ", KINDS) + "; is \"" + k + "\"");
				}
				L.kind = i >= 0 ? i : L.kind;
			}
			if (L.kind < 0)
			{
				throw j.no(p, "must be one of " + String.join(", ", KINDS) + "; is \"\"");
			}
			final String kp = EngineJson.at(p, KINDS[L.kind]);
			final String aux = L.kind == SHEET ? "frame count fps ramp index parts" : L.kind == SPRITE ? "anchor" : "";
			j.read(s, p, "", (KINDS[L.kind] + " " + aux).trim().split(" "));
			if (L.kind == STILL)
			{
				L.pic = pic(s, "still", p, t.w, t.h, "RGBA RGB grey8 grey4");
			}
			else if (L.kind == SHEET)
			{
				final int[] fr = j.req(s, "frame", p, 2, 2);
				final int[] v = j.read(s, p, "count fps index:clock parts=1", "sheet", "frame", "ramp");
				L.fw = j.range(fr[0], p + ".frame[0]", t.w, t.w);
				L.fh = j.range(fr[1], p + ".frame[1]", 1, 4096);
				L.count = j.range(v[0], p + ".count", 1, 256);
				L.fps = j.range(v[1], p + ".fps", 1, 50);
				if (L.count * 1000 % L.fps != 0)
				{
					throw j.no(p + ".fps", "must be 1..50, is " + L.fps);
				}
				L.ramp = s.has("ramp") ? pic(s, "ramp", p, 256, 1, "RGBA RGB") : L.ramp;
				if (L.ramp == null)
				{
					throw j.no(p + ".ramp", "missing");
				}
				final int m = j.range(v[3], p + ".parts", 1, 16);
				j.range(L.count % m, p + ".parts", 0, 0);
				L.pic = new Pic(L.fw, L.fh * L.count, 1, new short[L.fw * L.fh * L.count]);
				for (int i = 0; i < m; i++)
				{
					final short[] q = pic(j.s(s, "sheet", p, null).replace(".", m < 2 ? "." : "-" + (i + 1) + "."), p + ".sheet",
						L.fw, L.pic.h / m, "grey8 grey4").v;
					System.arraycopy(q, 0, L.pic.v, i * q.length, q.length);
				}
			}
			else if (L.kind == FLAT)
			{
				L.flat = j.col(s, "flat", p, null);
			}
			else if (L.kind == ROWS)
			{
				final JsonObject r = j.obj(s, "rows", p, true);
				j.read(r, kp, "", "gains");
				final JsonObject g = j.obj(r, "gains", kp, true);
				j.read(g, kp + ".gains", "", "boss");
				L.rowGains = j.req(g, "boss", kp + ".gains", 1, 512);
			}
			else if (L.kind == SPRITE)
			{
				L.pic = pic(s, "sprite", p, -t.w, -t.h, "RGBA");
				L.anchor = j.read(s, p, "anchor=0", "sprite")[0];
			}
			else
			{
				final JsonObject b = j.obj(s, "ribbon", p, true);
				final int[] v = j.read(b, kp, "rayMs=844000 rayRate=1536 yc8 xOff=0 gap=0 top=2253", "bands", "rays", "ray", "fold", "foldMix");
				final JsonArray bl = j.list(b, "bands", kp, 3);
				L.bands = new int[bl.size()][];
				for (int i = 0; i < L.bands.length; i++)
				{
					final JsonObject one = new JsonObject();
					one.add("bands", bl.get(i));
					L.bands[i] = j.req(one, "bands", kp, 17, 17);
					for (int k : new int[]{3, 4, 7, 8})
					{
						j.range(L.bands[i][k], kp + ".bands[" + i + "][" + k + "]", 1, 1 << 30);
					}
				}
				final Pic rays = pic(b, "rays", kp, 0, 0, "grey8");
				L.rv = new int[rays.v.length];
				for (int i = 0; i < L.rv.length; i++)
				{
					L.rv[i] = (rays.v[i] - 128) * 64;
				}
				L.rayMs = j.range(v[0], kp + ".rayMs", 1, 1 << 30);
				L.rayRate = v[1];
				L.yc8 = v[2];
				L.xOff = v[3];
				L.gap = v[4];
				L.top = v[5];
				L.ray = j.ints(b, "ray", kp, new int[]{3195, 983, 1638, 4915}, 4, 4);
				L.rfold = j.ints(b, "fold", kp, new int[]{3686, 612}, 2, 2);
				j.range(L.rfold[1], kp + ".fold[1]", 1, 1 << 20);
				L.foldMix = j.ints(b, "foldMix", kp, new int[]{100, 53}, 2, 2);
			}
		}

		void gain(Layer L, JsonObject g, String p) throws IOException
		{
			int[] v = j.read(g, p, "value=-1 light:false|true sweepMapAmp=0 event:none|chipIn|kill|end|endInv", "breathe", "shimmer",
				"sweep", "sweepMap", "age", "reveal");
			L.value = v[0];
			L.light = v[1] == 1;
			L.sweepMapAmp = v[2];
			L.event = v[3];
			L.breathe = breathe(g, p);
			L.age = curve(g, "age", p);
			L.sweepMap = map(g, "sweepMap", p);
			if (g.has("shimmer"))
			{
				final JsonObject s = j.obj(g, "shimmer", p, true);
				final String sp = p + ".shimmer";
				v = j.read(s, sp, "amp=410 periodMin=5500 periodSpan=4001 seed=0", "ids", "second");
				L.ids = pic(s, "ids", sp, t.w, t.h, "grey8");
				L.shAmp = v[0];
				L.shMin = j.range(v[1], sp + ".periodMin", 1, 1 << 20);
				L.shSpan = j.range(v[2], sp + ".periodSpan", 1, 1 << 20);
				L.shSeed = v[3];
				L.second = j.ints(s, "second", sp, null, 2, 2);
			}
			final JsonArray sw = j.list(g, "sweep", p, 3);
			if (sw.size() > 0)
			{
				L.sweep = new int[sw.size()][];
				for (int i = 0; i < L.sweep.length; i++)
				{
					final String bp = p + ".sweep[" + i + "]";
					L.sweep[i] = j.read(j.obj(sw.get(i), bp), bp, "periodMs offsetMs=0 amp sigma reach=0 ease=0");
					j.range(L.sweep[i][0], bp + ".periodMs", 1, 1 << 20);
					j.range(L.sweep[i][3], bp + ".sigma", 1, 1 << 20);
				}
			}
			if (g.has("reveal"))
			{
				final JsonObject r = j.obj(g, "reveal", p, true);
				final String rp = p + ".reveal";
				L.soft = j.read(r, rp, "soft=1", "map", "curve")[0];
				L.reveal = map(r, "map", rp);
				L.revealCurve = curve(j.s(r, "curve", rp, null), rp + ".curve");
			}
		}

		int[] breathe(JsonObject o, String p)
		{
			final int[] b = j.ints(o, "breathe", p, null, 3, 3);
			if (b != null)
			{
				j.range(b[0], p + ".breathe[0]", 1, 1 << 20);
			}
			return b;
		}

		Tap tap(JsonObject o, String p, int index)
		{
			final Tap T = new Tap();
			final int[] v = j.read(o, p, "from=0 span=4080 shape:blur|column apply:add|light|over strength=4096 alphaK=13 clipEdge=0"
				+ " onFrame:false|true", "source", "radii", "rowGain", "edgeFade", "leftFade", "breathe", "shade", "under");
			final String s = j.s(o, "source", p, "emit");
			T.source = s.matches("tap:[0-3]") ? 2 + j.range(s.charAt(4) - '0', p + ".source", 0, index - 1)
				: j.read(o, p, "source:emit|image", "from", "span", "shape", "apply", "strength", "alphaK", "clipEdge", "onFrame",
				"radii", "rowGain", "edgeFade", "leftFade", "breathe", "shade", "under")[0];
			T.from = v[0];
			T.span = j.range(v[1], p + ".span", 1, 1 << 20);
			T.column = v[2] == 1;
			T.apply = v[3];
			T.strength = v[4];
			T.alphaK = v[5];
			T.clipEdge = v[6];
			T.onFrame = v[7] == 1;
			T.radii = j.ints(o, "radii", p, new int[]{2}, 1, 4);
			for (int r : T.radii)
			{
				j.range(r, p + ".radii", 1, 8);
			}
			final int[] rg = j.ints(o, "rowGain", p, new int[0], 0, 4096);
			T.rowGain = new int[t.h];
			for (int r = 0; r < t.h; r++)
			{
				T.rowGain[r] = r < rg.length ? rg[r] : 4096;
			}
			T.edgeFade = j.ints(o, "edgeFade", p, null, 2, 2);
			T.leftFade = j.ints(o, "leftFade", p, null, 2, 2);
			T.breathe = breathe(o, p);
			T.shade = j.ints(o, "shade", p, null, 2, 2);
			if (T.shade != null)
			{
				j.range(T.shade[0], p + ".shade[0]", 1, 1 << 20);
			}
			T.under = o.has("under") ? ref(o, "under", p) : -1;
			if (T.under >= 0 && t.layers[T.under].edgeOrSprite())
			{
				throw j.no(p + ".under", "must not name an edge or sprite layer");
			}
			return T;
		}

		Emitter emitter(JsonObject o, String p)
		{
			final Emitter P = new Emitter();
			final int[] v = j.read(o, p, "kind:period firstMs=0 everyMs lifeMs y8 slope=0 speed8 tail=1 tailGap8=256 sigma8=256 peak=4096 "
				+ WHERE.replace("all|live", "live|all"), "id", "from", "colour", "rows", "after");
			j.s(o, "id", p, null);
			P.firstMs = v[1];
			P.everyMs = j.range(v[2], p + ".everyMs", 1, 1 << 30);
			P.lifeMs = j.range(v[3], p + ".lifeMs", 1, 1 << 20);
			P.y8 = v[4];
			P.slope = v[5];
			P.speed8 = v[6];
			P.tail = j.range(v[7], p + ".tail", 1, 64);
			P.tailGap8 = v[8];
			P.sigma8 = j.range(v[9], p + ".sigma8", 1, 1 << 20);
			P.peak = v[10];
			P.where = v[11] < 2 ? 1 - v[11] : v[11];
			P.from = j.req(o, "from", p, 1, 16);
			P.colour = j.col(o, "colour", p, "FFFFFF");
			final int[] r = j.req(o, "rows", p, 2, 2);
			P.r0 = r[0];
			P.r1 = r[1];
			P.after = o.has("after") ? ref(o, "after", p) : -1;
			for (int i = t.layers.length - 1; i >= 0 && P.after < 0; i--)
			{
				P.after = t.layers[i].edgeOrSprite() ? -1 : i;
			}
			return P;
		}

		/** A grey8 map of the canvas size as Q12 (rdiv(v 4096, 255)). */
		Pic map(JsonObject o, String key, String path) throws IOException
		{
			final Pic g = pic(o, key, path, t.w, t.h, "grey8");
			if (g == null)
			{
				return null;
			}
			final short[] q = new short[g.v.length];
			for (int i = 0; i < q.length; i++)
			{
				q[i] = (short) EngineMath.rdiv(g.v[i] * 4096, 255);
			}
			final Pic m = new Pic(g.w, g.h, 1, q);
			m.grey = g;
			return m;
		}

		/** A picture by name (B.2): its PNG header checked for kind and size (negative: at most; 0: any), its samples P4 or grey. */
		Pic pic(String n, String path, int ww, int hh, String kinds) throws IOException
		{
			final byte[] hd = new byte[26];
			int got = 0;
			try (InputStream in = n.matches("[a-z0-9-]+\\.png") ? op.open(t.id + "/" + n) : null)
			{
				for (int r = 0; in != null && got < 26 && r >= 0; got += Math.max(r, 0))
				{
					r = in.read(hd, got, 26 - got);
				}
			}
			if (got < 26 || hd[1] != 'P')
			{
				throw j.no(path, "no picture \"" + n + "\"");
			}
			final int pw = (hd[18] & 255) << 8 | hd[19] & 255, ph = (hd[22] & 255) << 8 | hd[23] & 255, bits = hd[24], ct = hd[25];
			final String kind = ct == 6 ? "RGBA" : ct == 2 ? "RGB" : ct == 0 ? "grey" + bits : "type" + ct;
			if (!Arrays.asList(kinds.split(" ")).contains(bits == 8 || ct == 0 ? kind : kind + "/" + bits)
				|| (ww > 0 ? pw != ww || ph != hh : pw > -ww && ww < 0 || ph > -hh && hh < 0))
			{
				throw j.no(path, "picture \"" + n + "\" is " + pw + "x" + ph + " " + kind + ", must be " + (ww == 0 ? pw : Math.abs(ww))
					+ "x" + (ww == 0 ? ph : Math.abs(hh)) + " " + kinds.replace(' ', '/'));
			}
			final String key = n + kinds;
			if (!pics.containsKey(key))
			{
				final Raster r = op.image(t.id + "/" + n).getRaster();
				final int ch = ct == 0 ? 1 : 4, nb = r.getNumBands(), np = pw * ph;
				final int[] s = r.getPixels(0, 0, pw, ph, (int[]) null);
				final short[] out = new short[np * ch];
				for (int i = 0; i < np; i++)
				{
					final int a = nb == 4 ? s[i * 4 + 3] : 255;
					for (int k = 0; k < ch; k++)
					{
						out[i * ch + k] = (short) (ch == 1 ? s[i] * (bits == 4 ? 17 : 1) : k == 3 ? 16 * a
							: nb == 4 ? EngineMath.rdiv(s[i * 4 + k] * a * 16, 255) : 16 * s[i * nb + k]);
					}
				}
				pics.put(key, new Pic(pw, ph, ch, out));
			}
			return pics.get(key);
		}
	}
}
