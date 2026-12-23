package com.customhealthbars;

import org.junit.Test;
import static com.customhealthbars.EngineMath.*;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

/**
 * Lot D1 tests 1 and 2 (spec-java-v1 E.1): the primitives and the curves against the Python twin's printed values
 * (docs/engine/ks_engine.py at 0ce6b07, printed by the builder with python -B).
 */
public class EngineMathTest
{
	@Test
	public void primitivesMatchTheTwin()
	{
		assertArrayEquals(new int[]{-3, -2, 4, 0, -1, 3},
			new int[]{rdiv(-7, 2), rdiv(-5, 3), rdiv(7, 2), rdiv(-1, 4), rdiv(-6, 4), rdiv(13, 5)});
		assertArrayEquals(new int[]{2040, -100, -904, 0},
			new int[]{mul12(4080, 2048), mul12(-100, 4096), mul12(-3000, 1234), mul12(77, 3)});
		assertArrayEquals(new int[]{0, 640, 2048, 3373, 4096}, new int[]{ss(0), ss(1024), ss(2048), ss(3000), ss(4096)});
		final int[] sines = new int[8];
		for (int i = 0; i < 8; i++)
		{
			sines[i] = sin16(i * 8192);
		}
		assertArrayEquals(new int[]{0, 11264, 16384, 11264, 0, -11264, -16384, -11264}, sines);
		assertEquals(-7267, sin16(-5000));
		assertEquals(6530, sin16(70000));
		assertArrayEquals(new int[]{4096, 4019, 2121, 0, 0}, new int[]{bell(0), bell(1000), bell(6000), bell(12288), bell(20000)});
		assertArrayEquals(new int[]{0, 2405, 3278, 30552, 28957},
			new int[]{hash16(0, 0, 0), hash16(1, 0, 11), hash16(5, 1, 21), hash16(255, 1, 21), hash16(-3, 7, 65535)});
		assertArrayEquals(new int[]{8077, 43215, 65208, 62410},
			new int[]{phase(1700000000123L, 8300), phase(1700000000123L, 29000), phase(-5, 1000), phase(1765432109876L, 2600)});
	}

	@Test
	public void curvesHoldTheirLastValue()
	{
		final int[] table = {40, 1, 2, 3};
		final int[] got = new int[6];
		final long[] ages = {0, 39, 40, 119, 120, 5000};
		for (int i = 0; i < 6; i++)
		{
			got[i] = curve(table, ages[i], 0);
		}
		assertArrayEquals(new int[]{1, 1, 2, 3, 3, 3}, got);
		final int[][] want = {{0, 2048, 4096}, {0, 2048, 4096}, {0, 0, 4096}, {0, 3072, 4096}, {4096, 2048, 0}};
		for (int k = 0; k < 5; k++)
		{
			assertArrayEquals(BUILT[k], want[k], new int[]{curve(new int[]{-k}, 0, 300), curve(new int[]{-k}, 150, 300),
				curve(new int[]{-k}, 300, 300)});
		}
		assertEquals(4096, curve(new int[]{0}, 1000000000L, 1));
	}
}
