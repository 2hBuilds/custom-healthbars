package com.customhealthbars;

import com.google.gson.Gson;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Lot D1: the twin's golden set (docs/engine/ks_bar.py golden_set) drawn by the Java engine, for the dev-only golden
 * test (com.customhealthbars.local.EngineGoldenTest) and the bench. Not a test itself.
 */
public final class EngineReel
{
	public static final int DAMAGE = 0x2F6BFF;
	static final int[] BOXES = {200, 274, 330, 600, 1210};
	static final int[][] SMALL3 = {{30, 5}, {100, 7}, {176, 9}};
	/** ks_bar.py REEL: (t, what, px); what 0 chip, 1 land, 2 heal, 3 kill, 4 end. */
	static final int[][] REEL;

	static
	{
		final int[][] head = {{5000, 0, 60}, {6000, 1, 0}, {7600, 0, 10}, {8100, 1, 0}, {9100, 0, 3}, {9600, 1, 0}, {10600, 0, 1},
			{11100, 1, 0}};
		REEL = new int[head.length + 13][];
		System.arraycopy(head, 0, REEL, 0, head.length);
		for (int k = 0; k < 5; k++)
		{
			REEL[head.length + 2 * k] = new int[]{12100 + 600 * k, 0, 3};
			REEL[head.length + 2 * k + 1] = new int[]{12400 + 600 * k, 1, 0};
		}
		REEL[head.length + 10] = new int[]{15600, 2, 20};
		REEL[head.length + 11] = new int[]{17100, 3, 0};
		REEL[head.length + 12] = new int[]{20100, 4, 0};
	}

	private EngineReel()
	{
	}

	/** The bench's handle on one bar of a shipped theme: the boss bar (w 0) or a monster bar w x ih. */
	public static final class Bench
	{
		final EngineTheme base;
		final EngineFrame f;

		public Bench(String id, int w, int ih)
		{
			base = EngineTheme.load(id, Engine.RESOURCES, new Gson());
			f = w == 0 ? new EngineFrame(base, false) : new EngineFrame(EngineAuto.derive(base, w, ih, false), false);
		}

		/** The field width of a box (boss) and sets it. */
		public int box(int b)
		{
			f.width(base.fitWidth(b));
			return f.d;
		}

		public void width(int d)
		{
			f.width(d);
		}

		public int d()
		{
			return f.d;
		}

		public void frame(long t, int h, int chip, boolean kill, int light, boolean still)
		{
			f.frame(t, h, chip, 0, kill, DAMAGE, light, still, chip > 0 ? t - 40 : EngineMath.NEVER, EngineMath.NEVER);
		}

		public void landed(long t, int h0, int h1)
		{
			f.landed(t, h0, h1, false, 0, 0);
		}

		public int composes()
		{
			return f.composes;
		}

		/** Lot D3 M4: the fast paths' bits (1 the fused pass, 2 the baked glow delta; 0 the exact path). */
		public void fast(int bits)
		{
			f.fast = bits;
		}

		/** The bytes of this bar's glow store (M3), 0 when none. */
		public long stored()
		{
			return f.st == null ? 0 : f.st.bytes;
		}

		public int[] pixels()
		{
			return f.pixels();
		}

		/** The bar's picture size {width, height} at its width. */
		public int[] size()
		{
			return new int[]{f.wd, f.hh};
		}

		/** One derivation of a monster size (the auto route, B.9). */
		public void derive(int w, int ih)
		{
			EngineAuto.derive(base, w, ih, false);
		}
	}

	/** The theme's engine opener over two functions (the dev test's files). */
	static Engine.Opener opener(Function<String, InputStream> open, Function<String, BufferedImage> image)
	{
		return new Engine.Opener()
		{
			@Override
			public InputStream open(String path)
			{
				return open.apply(path);
			}

			@Override
			public BufferedImage image(String path)
			{
				return image.apply(path);
			}
		};
	}

	/** The refusal reason of a theme folder, or null when it loads. */
	public static String why(String id, Function<String, InputStream> open, Function<String, BufferedImage> image)
	{
		return EngineTheme.load(id, opener(open, image), new Gson()).why;
	}

	public static String sha(int[] px)
	{
		try
		{
			final MessageDigest md = MessageDigest.getInstance("SHA-256");
			final byte[] b = new byte[4 * px.length];
			for (int i = 0; i < px.length; i++)
			{
				b[4 * i] = (byte) px[i];
				b[4 * i + 1] = (byte) (px[i] >> 8);
				b[4 * i + 2] = (byte) (px[i] >> 16);
				b[4 * i + 3] = (byte) (px[i] >> 24);
			}
			final StringBuilder s = new StringBuilder();
			for (byte x : md.digest(b))
			{
				s.append(String.format("%02x", x & 255));
			}
			return s.toString();
		}
		catch (java.security.NoSuchAlgorithmException e)
		{
			throw new IllegalStateException(e);
		}
	}

	static void put(Map<String, String> out, String name, BufferedImage im, int[] px)
	{
		out.put(name, im.getWidth() + "x" + im.getHeight() + " " + sha(px));
	}

	static int rd(long a, long b)
	{
		return EngineMath.rdiv(a, b);
	}

	/** A fresh replay of the reel to t on a bar (ks_engine.play over script_state). */
	static BufferedImage play(EngineFrame bar, long t, int light, int dmg)
	{
		final int d = bar.d, n = bar.n0;
		int h = d, chip = 0;
		long chipT0 = EngineMath.NEVER, killT0 = EngineMath.NEVER;
		boolean kill = false;
		bar.forget();
		for (int[] e : REEL)
		{
			if (e[0] > t)
			{
				break;
			}
			final int px = e[2] == 0 ? 0 : Math.max(1, rd((long) e[2] * d, n));
			switch (e[1])
			{
				case 0:
					chip = Math.min(px, h);
					chipT0 = e[0];
					break;
				case 1:
					bar.landed(e[0], h, h - chip, false, chip, 0);
					h -= chip;
					chip = 0;
					chipT0 = EngineMath.NEVER;
					break;
				case 2:
					bar.landed(e[0], h, Math.min(d, h + px), false, 0, 0);
					h = Math.min(d, h + px);
					break;
				case 3:
					kill = true;
					killT0 = e[0];
					break;
				default:
					bar.landed(e[0], h, 0, kill, 0, 0);
					h = 0;
					kill = false;
					killT0 = EngineMath.NEVER;
					chip = 0;
					chipT0 = EngineMath.NEVER;
			}
		}
		return bar.frame(t, h, chip, 0, kill, dmg, light, false, chipT0, killT0);
	}

	/** Name -> "WxH sha256" of every golden frame the Java draws (boss, reel, stretch; small when auto). */
	public static Map<String, String> golden(String id, Function<String, InputStream> open, Function<String, BufferedImage> image,
		boolean small)
	{
		final EngineTheme th = EngineTheme.load(id, opener(open, image), new Gson());
		final Map<String, String> out = new LinkedHashMap<>();
		EngineFrame bar = new EngineFrame(th, false);
		// the goldens are the exact definition: the fused pass (exact, M1) on, the baked glow delta (M2) off
		bar.fast = 1;
		for (int b : BOXES)
		{
			final int d = th.fitWidth(b);
			if (d < 60 || d > 1200)
			{
				continue;
			}
			bar.width(d);
			final int h62 = rd(62L * d, 100);
			final int[][] st = {{d, 0, 0, 0}, {h62, 0, 0, 0}, {rd(10L * d, 100), 0, 0, 0}, {d, d - h62, 0, 0},
				{h62, rd(20L * d, 316), rd(30L * d, 316), 0}, {h62, 0, 0, 1}, {0, 0, 0, 0}};
			final String[] names = {"full", "mid", "low", "chip", "unsure", "kill", "dead"};
			for (int k = 0; k < 7; k++)
			{
				put(out, "box" + b + "-" + names[k], bar.frame(0, st[k][0], st[k][1], st[k][2], st[k][3] == 1, DAMAGE, 100, true,
					EngineMath.NEVER, EngineMath.NEVER), bar.pixels());
			}
		}
		bar = new EngineFrame(th, false);
		bar.fast = 1;
		for (int t = 0; t <= 22000; t += 2000)
		{
			put(out, String.format("reel-%05d", t), play(bar, t, 100, DAMAGE), bar.pixels());
		}
		for (EngineTheme.Emitter e : th.parts)
		{
			final int tp = (e.firstMs + e.lifeMs / 2) / 40 * 40;
			final EngineFrame pb = new EngineFrame(th, false);
			pb.fast = 1;
			put(out, String.format("reel-%05d", tp), play(pb, tp, 100, DAMAGE), pb.pixels());
		}
		bar = new EngineFrame(th, true);
		for (int b : BOXES)
		{
			final int d = th.fitWidth(b);
			if (d >= 60 && d <= 1200 && d != th.fieldWidth)
			{
				bar.width(d);
				put(out, "stretch" + b + "-mid", bar.frame(0, rd(62L * d, 100), 0, 0, false, DAMAGE, 100, true, EngineMath.NEVER,
					EngineMath.NEVER), bar.pixels());
			}
		}
		for (int[] s : SMALL3)
		{
			if (!small)
			{
				break;
			}
			final int w = s[0];
			bar = new EngineFrame(EngineAuto.derive(th, w, s[1], false), false);
			final int[][] st = {{rd(62L * w, 100), 0, 0}, {w, w / 3, 0}, {w / 2, 0, 1}, {0, 0, 0}};
			final String[] names = {"idle", "chip", "kill", "dead"};
			for (int k = 0; k < 4; k++)
			{
				put(out, "small" + w + "x" + s[1] + "-" + names[k], bar.frame(0, st[k][0], st[k][1], 0, st[k][2] == 1, DAMAGE, 100, true,
					EngineMath.NEVER, EngineMath.NEVER), bar.pixels());
			}
			bar = new EngineFrame(EngineAuto.derive(th, w, s[1], true), true);
			put(out, "smallstretch" + w + "x" + s[1] + "-idle", bar.frame(0, st[0][0], 0, 0, false, DAMAGE, 100, true, EngineMath.NEVER,
				EngineMath.NEVER), bar.pixels());
		}
		return out;
	}
}
