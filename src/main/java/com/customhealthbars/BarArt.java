package com.customhealthbars;

import java.awt.image.BufferedImage;
import java.util.Arrays;

/**
 * The theme engine's drawing rules: {@code docs/research/ks_theme_reference.py}'s engine ported line for line, with
 * the same names in camelCase and the same order of operations, in integer arithmetic only (so the plugin's images
 * equal the reference's golden images pixel for pixel). A mask is a {@code byte[]} of 0 / 1, an image an
 * {@code int[]} of straight {@code 0xAARRGGBB}, both row-major. The top boss bar's own shapes and frame are in
 * {@link BarSkin}. Static methods only, no state; used when a skin is built, never per frame.
 */
final class BarArt
{
	static final int WHITE = 0xFFFFFF;
	static final int BLACK = 0x000000;
	/** The shared chip ramp: its base is the damage colour's default. */
	static final int[] CHIP = {0xD6E6FF, 0x7FB2FF, 0x2F6BFF, 0x1C48C8, 0x0E2A82};
	static final int KILL_EDGE = 0xAAD2FF;
	static final int KILL_GLOW = 0x5AA0FF;

	/** E8's kernels, from the centre outwards, each summing to 4096 over -R..R. */
	static final int[] K50 = {330, 321, 302, 273, 238, 199, 159, 123, 91, 65, 44, 29, 18, 11, 6, 4};
	static final int[] K20 = {816, 722, 496, 266, 111, 36, 9};
	static final int[] K15 = {1092, 872, 448, 147, 31, 4};
	static final int[] K26 = {628, 584, 468, 323, 193, 99, 44, 17, 6};
	static final int[] K104 = {1570, 990, 247, 25, 1};
	static final int[] K12 = {1362, 962, 340, 60, 5};

	/** The small emblems by name, each as its rows of {@code '#'}. */
	private static final String[] TINY_NAMES = {"skull", "cross", "flame", "heart", "snow", "star"};
	static final String[][] TINY = {
		{".###.", "#####", "#.#.#", "#####", ".#.#."},
		{"..#..", "..#..", "##.##", "..#..", "..#.."},
		{"..#..", ".##..", ".###.", "#####", ".###."},
		{".#.#.", "#####", "#####", ".###.", "..#.."},
		{"#.#.#", ".###.", "#####", ".###.", "#.#.#"},
		{"..#..", "#####", ".###.", ".###.", "#...#"},
	};
	/** The top bar's medallion emblems, by the same names as {@link #TINY}'s. */
	static final String[][] ICONS = {
		{"..#######..", ".#########.", "###########", "##..###..##", "##..###..##", "###########", ".####.####.",
			"..#######..", "..#.#.#.#..", "..#.#.#.#.."},
		{".....#.....", ".....#.....", "...#####...", "..#..#..#..", "..#.....#..", "###..#..###", "..#.....#..",
			"..#..#..#..", "...#####...", ".....#.....", ".....#....."},
		{".....#.....", "....##.....", "....###....", "...####.#..", "..#####.##.", ".######.###", ".##########",
			".###.######", ".##...####.", "..##..###..", "...#####..."},
		{".###...###.", "#####.#####", "###########", "###########", "###########", ".#########.", "..#######..",
			"...#####...", "....###....", ".....#....."},
		{".....#.....", "..#..#..#..", "...#.#.#...", "....###....", ".#..###..#.", "###########", ".#..###..#.",
			"....###....", "...#.#.#...", "..#..#..#..", ".....#....."},
		{".....#.....", ".....#.....", "....###....", "....###....", "###########", ".#########.", "..#######..",
			"..#######..", ".####.####.", ".##.....##.", "##.......##"},
	};

	private BarArt()
	{
	}

	// ---------------------------------------------------------------- E2: mixing

	static int mixc(int a, int b, int num, int den)
	{
		if (num < 0)
		{
			num = 0;
		}
		if (num > den)
		{
			num = den;
		}
		return (a * (den - num) + b * num + den / 2) / den;
	}

	static int mix(int c1, int c2, int num, int den)
	{
		final int r = mixc((c1 >> 16) & 255, (c2 >> 16) & 255, num, den);
		final int g = mixc((c1 >> 8) & 255, (c2 >> 8) & 255, num, den);
		final int b = mixc(c1 & 255, c2 & 255, num, den);
		return (r << 16) | (g << 8) | b;
	}

	static int opaque(int c)
	{
		return 0xFF000000 | c;
	}

	static int argb(int alpha, int c)
	{
		if (alpha <= 0)
		{
			return 0;
		}
		return (alpha << 24) | c;
	}

	// ---------------------------------------------------------------- E15: a ramp from one colour, the chip's ramp

	/** Five tones from one colour: white 75 %, white 35 %, the colour, black 35 %, black 60 %. */
	static int[] rampFrom(int c)
	{
		return new int[]{mix(c, WHITE, 75, 100), mix(c, WHITE, 35, 100), c, mix(c, BLACK, 35, 100),
			mix(c, BLACK, 60, 100)};
	}

	/**
	 * The theme's own chip ramp; else the shared ramp while the damage colour is its default (the shared ramp's base);
	 * else a ramp made from the damage colour.
	 */
	static int[] chipRamp(BarTheme theme, int marker)
	{
		if (theme.chip != null)
		{
			return theme.chip;
		}
		if (marker == CHIP[2])
		{
			return CHIP;
		}
		return rampFrom(marker);
	}

	// ---------------------------------------------------------------- E3: hash and noise

	static int hash16(int a, int b, int s)
	{
		int n = a * 374761393 + b * 668265263 + s * 982451653;
		n = (n ^ (n >>> 13)) * 1274126177;
		return (n ^ (n >>> 16)) & 0xFFFF;
	}

	static int noise12(int i, int j, int s, int sc)
	{
		final int x0 = i / sc;
		final int rx = i % sc;
		final int y0 = j / sc;
		final int ry = j % sc;
		final long d = (long) sc * sc * sc;
		final long fx = (long) rx * rx * (3 * sc - 2 * rx);
		final long fy = (long) ry * ry * (3 * sc - 2 * ry);
		final long a = hash16(x0, y0, s);
		final long b = hash16(x0 + 1, y0, s);
		final long c = hash16(x0, y0 + 1, s);
		final long e = hash16(x0 + 1, y0 + 1, s);
		final long n = (a * (d - fx) + b * fx) * (d - fy) + (c * (d - fx) + e * fx) * fy;
		return (int) ((n * 4096) / (65535 * d * d));
	}

	// ---------------------------------------------------------------- E4: shapes on a mask

	static void rect(byte[] m, int w, int h, int x0, int y0, int x1, int y1)
	{
		for (int y = Math.max(0, y0); y <= Math.min(h - 1, y1); y++)
		{
			for (int x = Math.max(0, x0); x <= Math.min(w - 1, x1); x++)
			{
				m[y * w + x] = 1;
			}
		}
	}

	/**
	 * A convex polygon of the points {@code x0, y0, x1, y1, ...}: a pixel is set when the cross products over all
	 * edges are all >= 0 or all <= 0.
	 */
	static void poly(byte[] m, int w, int h, int[] pts)
	{
		final int n = pts.length / 2;
		int xa = pts[0];
		int xb = pts[0];
		int ya = pts[1];
		int yb = pts[1];
		for (int k = 1; k < n; k++)
		{
			xa = Math.min(xa, pts[2 * k]);
			xb = Math.max(xb, pts[2 * k]);
			ya = Math.min(ya, pts[2 * k + 1]);
			yb = Math.max(yb, pts[2 * k + 1]);
		}
		for (int y = Math.max(0, ya); y <= Math.min(h - 1, yb); y++)
		{
			for (int x = Math.max(0, xa); x <= Math.min(w - 1, xb); x++)
			{
				boolean pos = false;
				boolean neg = false;
				for (int k = 0; k < n; k++)
				{
					final int ax = pts[2 * k];
					final int ay = pts[2 * k + 1];
					final int bx = pts[2 * ((k + 1) % n)];
					final int by = pts[2 * ((k + 1) % n) + 1];
					final int c = (bx - ax) * (y - ay) - (by - ay) * (x - ax);
					if (c > 0)
					{
						pos = true;
					}
					else if (c < 0)
					{
						neg = true;
					}
				}
				if (!(pos && neg))
				{
					m[y * w + x] = 1;
				}
			}
		}
	}

	static void disc(byte[] m, int w, int h, int cx, int cy, int r)
	{
		for (int y = Math.max(0, cy - r); y <= Math.min(h - 1, cy + r); y++)
		{
			for (int x = Math.max(0, cx - r); x <= Math.min(w - 1, cx + r); x++)
			{
				final int dx = x - cx;
				final int dy = y - cy;
				if (dx * dx + dy * dy <= r * r + r)
				{
					m[y * w + x] = 1;
				}
			}
		}
	}

	static void rrect(byte[] m, int w, int h, int x0, int y0, int x1, int y1, int r)
	{
		for (int y = Math.max(0, y0); y <= Math.min(h - 1, y1); y++)
		{
			for (int x = Math.max(0, x0); x <= Math.min(w - 1, x1); x++)
			{
				final int ax = Math.min(x - x0, x1 - x);
				final int ay = Math.min(y - y0, y1 - y);
				if (ax < r && ay < r)
				{
					final int p = 2 * r - 1 - 2 * ax;
					final int q = 2 * r - 1 - 2 * ay;
					if (p * p + q * q > 4 * r * r)
					{
						continue;
					}
				}
				m[y * w + x] = 1;
			}
		}
	}

	static byte[] maskOr(byte[] a, byte[] b)
	{
		final byte[] out = new byte[a.length];
		for (int i = 0; i < a.length; i++)
		{
			out[i] = (byte) (a[i] != 0 || b[i] != 0 ? 1 : 0);
		}
		return out;
	}

	// ---------------------------------------------------------------- E5: silhouettes

	static void silhouette(byte[] m, int w, int h, String kind, int x0, int y0, int x1, int y1, int e, int cut, int rad)
	{
		final int cy = (y0 + y1) / 2;
		if (kind.equals("point"))
		{
			if ((y1 - y0 + 1) % 2 == 0)
			{
				poly(m, w, h, new int[]{x0 - e, cy, x0 - e, cy + 1, x0, y1, x1, y1, x1 + e, cy + 1, x1 + e, cy, x1, y0,
					x0, y0});
			}
			else
			{
				poly(m, w, h, new int[]{x0 - e, cy, x0, y1, x1, y1, x1 + e, cy, x1, y0, x0, y0});
			}
		}
		else if (kind.equals("slant"))
		{
			poly(m, w, h, new int[]{x0, y0, x1 + e, y0, x1, y1, x0 - e, y1});
		}
		else if (kind.equals("chamfer"))
		{
			final int c = cut;
			poly(m, w, h, new int[]{x0 + c, y0, x1 - c, y0, x1, y0 + c, x1, y1 - c, x1 - c, y1, x0 + c, y1, x0, y1 - c,
				x0, y0 + c});
		}
		else if (kind.equals("round"))
		{
			rrect(m, w, h, x0, y0, x1, y1, rad);
		}
		else
		{
			rect(m, w, h, x0, y0, x1, y1);
		}
	}

	// ---------------------------------------------------------------- E6: shade

	private static boolean inMask(byte[] m, int w, int h, int x, int y)
	{
		if (x < 0 || y < 0 || x >= w || y >= h)
		{
			return false;
		}
		return m[y * w + x] != 0;
	}

	/** The pixels of rem with a 4-neighbour outside rem (outside the canvas counts as outside), row by row. */
	static int[] ringOf(byte[] rem, int w, int h)
	{
		int[] out = new int[16];
		int n = 0;
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				if (rem[y * w + x] != 0 && (!inMask(rem, w, h, x + 1, y) || !inMask(rem, w, h, x - 1, y)
					|| !inMask(rem, w, h, x, y + 1) || !inMask(rem, w, h, x, y - 1)))
				{
					if (n == out.length)
					{
						out = Arrays.copyOf(out, 2 * n);
					}
					out[n++] = y * w + x;
				}
			}
		}
		return Arrays.copyOf(out, n);
	}

	/**
	 * A mask becomes an opaque piece: a face from the top colour to the bottom one over the mask's own rows, a 1 px
	 * outline, and bevel rings lit from the top left. {@code ramp} = (top, bottom, light, dark, outline).
	 */
	static int[] shade(byte[] m, int w, int h, int[] ramp, int bevel, int speckle, int seed, int bx, int by)
	{
		final int top = ramp[0];
		final int bot = ramp[1];
		final int light = ramp[2];
		final int dark = ramp[3];
		final int outline = ramp[4];
		final int[] out = new int[w * h];
		int ymin = -1;
		int ymax = -1;
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				if (m[y * w + x] != 0)
				{
					if (ymin < 0)
					{
						ymin = y;
					}
					ymax = y;
				}
			}
		}
		if (ymin < 0)
		{
			return out;
		}
		final int d = Math.max(1, ymax - ymin);
		for (int y = ymin; y <= ymax; y++)
		{
			final int face = mix(top, bot, y - ymin, d);
			for (int x = 0; x < w; x++)
			{
				if (m[y * w + x] != 0)
				{
					int c = face;
					if (speckle != 0)
					{
						final int j = ((hash16(x - bx, y - by, seed) * (2 * speckle + 1)) >> 16) - speckle;
						final int r = Math.min(255, Math.max(0, ((c >> 16) & 255) + j));
						final int g = Math.min(255, Math.max(0, ((c >> 8) & 255) + j));
						final int b = Math.min(255, Math.max(0, (c & 255) + j));
						c = (r << 16) | (g << 8) | b;
					}
					out[y * w + x] = opaque(c);
				}
			}
		}
		final byte[] rem = m.clone();
		final int[] ring = ringOf(rem, w, h);
		for (int i : ring)
		{
			out[i] = opaque(outline);
		}
		for (int i : ring)
		{
			rem[i] = 0;
		}
		final int half = mix(light, dark, 1, 2);
		for (int k = 0; k < bevel; k++)
		{
			final int[] edge = ringOf(rem, w, h);
			for (int i : edge)
			{
				final int x = i % w;
				final int y = i / w;
				final boolean up = !inMask(rem, w, h, x, y - 1) || !inMask(rem, w, h, x - 1, y);
				final boolean down = !inMask(rem, w, h, x, y + 1) || !inMask(rem, w, h, x + 1, y);
				if (up && !down)
				{
					out[i] = opaque(light);
				}
				else if (down && !up)
				{
					out[i] = opaque(dark);
				}
				else
				{
					out[i] = opaque(half);
				}
			}
			for (int i : edge)
			{
				rem[i] = 0;
			}
		}
		return out;
	}

	/** An opaque piece laid over a layer: its set pixels replace the layer's. */
	static void paint(int[] dst, int[] src)
	{
		for (int i = 0; i < dst.length; i++)
		{
			if (src[i] != 0)
			{
				dst[i] = src[i];
			}
		}
	}

	// ---------------------------------------------------------------- E7: contour and paintLine

	static byte[] erode(byte[] m, int w, int h)
	{
		final byte[] out = new byte[w * h];
		for (int y = 1; y < h - 1; y++)
		{
			for (int x = 1; x < w - 1; x++)
			{
				byte keep = 1;
				for (int dy = -1; dy <= 1; dy++)
				{
					for (int dx = -1; dx <= 1; dx++)
					{
						if (m[(y + dy) * w + x + dx] == 0)
						{
							keep = 0;
						}
					}
				}
				out[y * w + x] = keep;
			}
		}
		return out;
	}

	static byte[] contour(byte[] m, int w, int h, int k)
	{
		byte[] er = m;
		for (int i = 0; i < k; i++)
		{
			er = erode(er, w, h);
		}
		final byte[] more = erode(er, w, h);
		final byte[] out = new byte[w * h];
		for (int i = 0; i < w * h; i++)
		{
			out[i] = (byte) (er[i] != 0 && more[i] == 0 ? 1 : 0);
		}
		return out;
	}

	static void paintLine(int[] layer, int w, int h, byte[] line, int light, int mid, int dark)
	{
		int ymin = -1;
		int ymax = -1;
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				if (line[y * w + x] != 0)
				{
					if (ymin < 0)
					{
						ymin = y;
					}
					ymax = y;
				}
			}
		}
		if (ymin < 0)
		{
			return;
		}
		final int d = Math.max(1, ymax - ymin);
		for (int y = ymin; y <= ymax; y++)
		{
			final int n = y - ymin;
			final int c;
			if (2 * n < d)
			{
				c = mix(light, mid, 2 * n, d);
			}
			else
			{
				c = mix(mid, dark, 2 * n - d, d);
			}
			for (int x = 0; x < w; x++)
			{
				if (line[y * w + x] != 0)
				{
					layer[y * w + x] = opaque(c);
				}
			}
		}
	}

	// ---------------------------------------------------------------- E8: blur, glow, halo

	/** One pass across, one pass down, each (sum of weight * value + 2048) >> 12; outside the canvas counts 0. */
	static int[] blur(int[] values, int w, int h, int[] kernel)
	{
		final int r = kernel.length - 1;
		final int[] across = new int[w * h];
		for (int y = 0; y < h; y++)
		{
			final int o = y * w;
			for (int x = 0; x < w; x++)
			{
				int s = 0;
				for (int xx = Math.max(0, x - r); xx <= Math.min(w - 1, x + r); xx++)
				{
					final int v = values[o + xx];
					if (v != 0)
					{
						s += kernel[Math.abs(xx - x)] * v;
					}
				}
				across[o + x] = (s + 2048) >> 12;
			}
		}
		final int[] out = new int[w * h];
		for (int x = 0; x < w; x++)
		{
			for (int y = 0; y < h; y++)
			{
				int s = 0;
				for (int yy = Math.max(0, y - r); yy <= Math.min(h - 1, y + r); yy++)
				{
					final int v = across[yy * w + x];
					if (v != 0)
					{
						s += kernel[Math.abs(yy - y)] * v;
					}
				}
				out[y * w + x] = (s + 2048) >> 12;
			}
		}
		return out;
	}

	static int[] values255(byte[] m)
	{
		final int[] out = new int[m.length];
		for (int i = 0; i < m.length; i++)
		{
			out[i] = m[i] != 0 ? 255 : 0;
		}
		return out;
	}

	/** E8's glow from the three blurs already made (they depend on the mask only, so one skin shares them). */
	static int[] glowFrom(int[] wide, int[] tight, int[] dark, int colour, int s)
	{
		final int[] out = new int[wide.length];
		final int cr = (colour >> 16) & 255;
		final int cg = (colour >> 8) & 255;
		final int cb = colour & 255;
		for (int i = 0; i < wide.length; i++)
		{
			final int a = Math.min(255, Math.min(255, wide[i] * s * 11 / 1000) + Math.min(255, tight[i] * s * 7 / 1000));
			final int da = dark[i] / 2;
			final int oa = a + (da * (255 - a) + 127) / 255;
			if (oa == 0)
			{
				out[i] = 0;
			}
			else
			{
				final int r = (cr * a + oa / 2) / oa;
				final int g = (cg * a + oa / 2) / oa;
				final int b = (cb * a + oa / 2) / oa;
				out[i] = (oa << 24) | (r << 16) | (g << 8) | b;
			}
		}
		return out;
	}

	/** The soft shadow: the mask moved 2 px down, blurred by {@link #K20}, black at 60 % of the blur. */
	static int[] shadow(byte[] m, int w, int h)
	{
		final int[] moved = new int[w * h];
		for (int y = 2; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				if (m[(y - 2) * w + x] != 0)
				{
					moved[y * w + x] = 255;
				}
			}
		}
		final int[] v = blur(moved, w, h, K20);
		final int[] out = new int[w * h];
		for (int i = 0; i < w * h; i++)
		{
			out[i] = argb(v[i] * 6 / 10, BLACK);
		}
		return out;
	}

	static int[] halo(byte[] m, int w, int h)
	{
		final int[] v = blur(values255(m), w, h, K12);
		final int[] out = new int[w * h];
		for (int i = 0; i < w * h; i++)
		{
			out[i] = argb(v[i] * 55 / 100, BLACK);
		}
		return out;
	}

	// ---------------------------------------------------------------- E9: stamp

	/** The small emblem of that name: {@link #TINY}'s rows. */
	static String[] tiny(String art)
	{
		for (int i = 0; i < TINY_NAMES.length; i++)
		{
			if (TINY_NAMES[i].equals(art))
			{
				return TINY[i];
			}
		}
		throw new IllegalArgumentException(art);
	}

	/** The top bar's emblem of that name: {@link #ICONS}'s rows. */
	static String[] icon(String art)
	{
		for (int i = 0; i < TINY_NAMES.length; i++)
		{
			if (TINY_NAMES[i].equals(art))
			{
				return ICONS[i];
			}
		}
		throw new IllegalArgumentException(art);
	}

	/**
	 * A small bitmap from rows of '#', centred at {@code cx - w / 2, cy - h / 2}; the optional shadow 1 px right and
	 * down, drawn first. {@code shadeColour} is -1 for none.
	 */
	static void stamp(int[] layer, int w, int h, String[] rows, int cx, int cy, int colour, int shadeColour)
	{
		final int ah = rows.length;
		int aw = 0;
		for (String row : rows)
		{
			aw = Math.max(aw, row.length());
		}
		final int x0 = cx - aw / 2;
		final int y0 = cy - ah / 2;
		final int[][] passes = {{shadeColour, 1}, {colour, 0}};
		for (int[] pass : passes)
		{
			final int col = pass[0];
			final int off = pass[1];
			if (col < 0)
			{
				continue;
			}
			for (int j = 0; j < ah; j++)
			{
				final String row = rows[j];
				for (int i = 0; i < row.length(); i++)
				{
					if (row.charAt(i) == '#')
					{
						final int x = x0 + i + off;
						final int y = y0 + j + off;
						if (0 <= x && x < w && 0 <= y && y < h)
						{
							layer[y * w + x] = opaque(col);
						}
					}
				}
			}
		}
	}

	// ---------------------------------------------------------------- E10: fill rows and textures

	static int[] fillRows(int[] stops, int h)
	{
		final int hi = stops[0];
		final int li = stops[1];
		final int ba = stops[2];
		final int de = stops[3];
		final int sh = stops[4];
		final int[] rows = new int[h];
		for (int j = 0; j < h; j++)
		{
			if (j == 0)
			{
				rows[j] = hi;
			}
			else if (j == h - 1)
			{
				rows[j] = sh;
			}
			else
			{
				final int n = j - 1;
				final int d = Math.max(1, h - 3);
				if (2 * n < d)
				{
					rows[j] = mix(li, ba, 2 * n, d);
				}
				else
				{
					rows[j] = mix(ba, de, 2 * n - d, d);
				}
			}
		}
		return rows;
	}

	static int tex(String kind, int i, int j, int h, int c, int seed)
	{
		if (kind.equals("molten"))
		{
			final int n = noise12(i, j, seed, 5);
			if (n * 100 > 237568)
			{
				return mix(c, 0xFFE896, (n * 100 - 237568) * 17, 4096000);
			}
			if (n * 100 < 147456)
			{
				return mix(c, 0x280402, (147456 - n * 100) * 15, 4096000);
			}
		}
		else if (kind.equals("veins"))
		{
			final int n = noise12(i, j, seed, 6);
			if (Math.abs(n * 1000 - 2048000) < 143360)
			{
				return mix(c, 0x1E0204, 55, 100);
			}
		}
		else if (kind.equals("crystal"))
		{
			final int k = (i + 2 * j + seed) / 7;
			final int q = (hash16(k, 3, seed) * 4) / 65535;
			c = mix(c, WHITE, 7 * q, 100);
			if ((i + 2 * j + seed) % 7 == 0)
			{
				return mix(c, WHITE, 35, 100);
			}
		}
		else if (kind.equals("scan"))
		{
			if (j % 2 == 1)
			{
				return mix(c, BLACK, 16, 100);
			}
		}
		else if (kind.equals("candy"))
		{
			if (((i + j) / 4) % 2 == 0)
			{
				return mix(c, WHITE, 13, 100);
			}
		}
		else if (kind.equals("dots"))
		{
			if (100 * j < 55 * h && (i + j) % 2 == 0)
			{
				return mix(c, WHITE, 16, 100);
			}
		}
		else if (kind.equals("grain"))
		{
			final int n = noise12(i, j, seed, 2);
			return mix(c, BLACK, n, 40960);
		}
		return c;
	}

	// ---------------------------------------------------------------- the shapes' bounding box

	/** {x_lo, y_lo, x_hi, y_hi} of the set pixels. */
	static int[] bbox(byte[] m, int w, int h)
	{
		int xLo = w;
		int yLo = h;
		int xHi = -1;
		int yHi = -1;
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				if (m[y * w + x] != 0)
				{
					xLo = Math.min(xLo, x);
					xHi = Math.max(xHi, x);
					yLo = Math.min(yLo, y);
					yHi = Math.max(yHi, y);
				}
			}
		}
		return new int[]{xLo, yLo, xHi, yHi};
	}

	// ---------------------------------------------------------------- the cached image

	/**
	 * A {@code TYPE_INT_ARGB_PRE} image of straight {@code 0xAARRGGBB} pixels: its raster holds, per pixel, the alpha
	 * and each channel {@code (c * a + 127) / 255}.
	 */
	static BufferedImage image(int[] pixels, int w, int h)
	{
		final int[] pre = new int[w * h];
		for (int i = 0; i < w * h; i++)
		{
			final int p = pixels[i];
			final int a = p >>> 24;
			final int r = (((p >> 16) & 255) * a + 127) / 255;
			final int g = (((p >> 8) & 255) * a + 127) / 255;
			final int b = ((p & 255) * a + 127) / 255;
			pre[i] = (a << 24) | (r << 16) | (g << 8) | b;
		}
		final BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
		out.getRaster().setDataElements(0, 0, w, h, pre);
		return out;
	}

	/** A picture theme's line ({@code th} rows high, 2 wide) and its 9 x 5 marker, in that order. */
	static BufferedImage[] markImages(int rgb, int th)
	{
		final int mh = 5;
		final int[] m = new int[2 * th];
		for (int j = 0; j < th; j++)
		{
			m[j * 2] = opaque(rgb);
			m[j * 2 + 1] = argb(115, BLACK);
		}
		final int[] k = new int[9 * mh];
		for (int x = 0; x < 9; x++)
		{
			k[x] = opaque(BLACK);
		}
		for (int row = 1; row < mh; row++)
		{
			final int rr = 4 - row;
			for (int x = 0; x < 9; x++)
			{
				final int dx = Math.abs(x - 4);
				if (dx <= rr)
				{
					k[row * 9 + x] = opaque(rgb);
				}
				else if (dx == rr + 1)
				{
					k[row * 9 + x] = opaque(BLACK);
				}
			}
		}
		return new BufferedImage[]{image(m, 2, th), image(k, 9, mh)};
	}
}
