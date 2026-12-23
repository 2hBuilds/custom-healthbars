package com.customhealthbars;

/**
 * The engine's integer primitives (spec-java-v1 B.0), exactly as the Python twin (docs/engine/ks_engine.py) has them:
 * P4 channels 0..4080, Q12 gains (4096 = 1), Q16 phases, ms times as long. No floating point anywhere in the engine.
 */
final class EngineMath
{
	/** An unknown time. */
	static final long NEVER = Long.MIN_VALUE / 4;

	/** The built-in curves, by name; a curve is {-code} for these, else {stepMs, v0, v1, ...}. */
	static final String[] BUILT = {"smooth", "linear", "step", "quad", "bell"};

	private EngineMath()
	{
	}

	/** Round-half-up division: floorDiv(2a + b, 2b), b > 0. */
	static int rdiv(long a, long b)
	{
		final long x = 2 * a + b;
		return (int) (x >= 0 ? x / (2 * b) : Math.floorDiv(x, 2 * b));
	}

	private static final long M80 = ((1L << 43) + 4079) / 4080;

	/**
	 * rdiv(a, 4080) (B.10 fast path): floor((a + 2040) / 4080) by a multiply for 0 <= a < 2^28, exact there (the error
	 * term 4079 (a + 2040) stays below 2^43; EngineSpeedMathTest sweeps the whole range), else rdiv.
	 */
	static int div80(long a)
	{
		return a >= 0 && a < 1 << 28 ? (int) ((a + 2040) * M80 >>> 43) : rdiv(a, 4080);
	}

	/** rdiv clipped to lo..hi before the int (an age or a distance may pass 2^31). */
	static int rclip(long a, long b, int lo, int hi)
	{
		return (int) Math.max(lo, Math.min(hi, Math.floorDiv(2 * a + b, 2 * b)));
	}

	static int mul12(long a, long q)
	{
		return (int) ((a * q + 2048) >> 12);
	}

	/** mul12, skipped for a factor of 4096 (exact: (4096 v + 2048) >> 12 is v). */
	static int m12(int v, int q)
	{
		return q == 4096 ? v : mul12(v, q);
	}

	/** v OVER d: v + div80(d ia), the exact shortcuts first. */
	static int on(int d, int v, int ia)
	{
		return ia == 0 || d == 0 ? v : ia == 4080 ? d + v : v + div80((long) d * ia);
	}

	static int lerp12(int a, int b, int w)
	{
		return a + mul12(b - a, w);
	}

	static int clip(int v, int lo, int hi)
	{
		return v < lo ? lo : v > hi ? hi : v;
	}

	static int ss(long a)
	{
		return mul12(mul12(a, a), 12288 - 2 * a);
	}

	static int hash16(int x, int y, int s)
	{
		int h = x * 0x27D4EB2D + y * 0x165667B1 + s * 0x9E3779B1;
		h ^= h >>> 15;
		h *= 0x85EBCA77;
		h ^= h >>> 13;
		h *= 0xC2B2AE3D;
		h ^= h >>> 16;
		return h & 0xFFFF;
	}

	/** Q14 sine of a Q16 angle. */
	static int sin16(int a)
	{
		a &= 0xFFFF;
		final int q = a >> 14;
		long u = a & 0x3FFF;
		if (q == 1 || q == 3)
		{
			u = 16384 - u;
		}
		final int s = (int) ((u * ((3L << 28) - u * u)) >> 29);
		return q < 2 ? s : -s;
	}

	static int phase(long t, long p)
	{
		return (int) (Math.floorMod(t, p) * 65536L / p);
	}

	static int bell(long z)
	{
		return ss(4096 - rclip(z, 3, 0, 4096));
	}

	/** A curve at age a over the length L (built-ins) or by its table (held at its last value). */
	static int curve(int[] c, long a, long len)
	{
		if (c[0] > 0)
		{
			final long i = Math.max(0, a) / c[0];
			return c[(int) Math.min(i, c.length - 2) + 1];
		}
		final int lin = len == 0 ? 4096 : rclip(a * 4096, len, 0, 4096);
		switch (-c[0])
		{
			case 0:
				return ss(lin);
			case 1:
				return lin;
			case 2:
				return a >= len ? 4096 : 0;
			case 3:
				return 4096 - mul12(4096 - lin, 4096 - lin);
			default:
				return bell(rdiv(Math.max(0, a) * 12288, Math.max(1, len)));
		}
	}
}
