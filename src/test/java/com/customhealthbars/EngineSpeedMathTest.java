package com.customhealthbars;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

/**
 * Lot D fixer, group B1: the exact replacements of divisions by constants, swept over their reachable ranges (and
 * beyond): rdiv(x, 4096) as mul12(x, 1) = (x + 2048) >> 12, rdiv(x, 256) as (x + 128) >> 8, rdiv(x, 4080) as div80.
 */
public class EngineSpeedMathTest
{
	@Test
	public void rdivBy4096IsTheShift()
	{
		for (long a = -(1L << 26); a <= 1L << 26; a++)
		{
			if (EngineMath.rdiv(a, 4096) != EngineMath.mul12(a, 1))
			{
				assertEquals("a " + a, EngineMath.rdiv(a, 4096), EngineMath.mul12(a, 1));
			}
		}
		for (long a = -(1L << 42); a <= 1L << 42; a += 4093)
		{
			assertEquals("a " + a, EngineMath.rdiv(a, 4096), EngineMath.mul12(a, 1));
		}
	}

	@Test
	public void rdivBy256IsTheShift()
	{
		for (long a = 0; a <= 1L << 26; a++)
		{
			if (EngineMath.rdiv(a, 256) != (int) (a + 128 >> 8))
			{
				assertEquals("a " + a, EngineMath.rdiv(a, 256), (int) (a + 128 >> 8));
			}
		}
	}

	@Test
	public void div80IsRdivBy4080()
	{
		for (long a = 0; a < 1L << 28; a++)
		{
			if (EngineMath.rdiv(a, 4080) != EngineMath.div80(a))
			{
				assertEquals("a " + a, EngineMath.rdiv(a, 4080), EngineMath.div80(a));
			}
		}
		for (long a = -(1L << 40); a <= 1L << 40; a += 40_009)
		{
			assertEquals("a " + a, EngineMath.rdiv(a, 4080), EngineMath.div80(a));
		}
	}
}
