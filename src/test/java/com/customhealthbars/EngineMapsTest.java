package com.customhealthbars;

import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Lot D1 tests 13 to 17 (spec-java-v1 E.1): the column maps against the twin's make_cmap (docs/engine/ks_engine.py at
 * 0ce6b07; each row: canvas column, then (native column, weight, time offset) per tap, then the divisor).
 */
public class EngineMapsTest
{
	static int[] row(EngineMaps m, int c)
	{
		final int[] r = new int[2 + 3 * m.taps];
		r[0] = c;
		for (int i = 0; i < m.taps; i++)
		{
			r[1 + 3 * i] = m.idx[c * m.taps + i];
			r[2 + 3 * i] = m.wt[c * m.taps + i];
			r[3 + 3 * i] = m.toff[c * m.taps + i];
		}
		r[r.length - 1] = m.div[c];
		return r;
	}

	static void rows(EngineMaps m, int[][] want)
	{
		for (int[] w : want)
		{
			assertArrayEquals("column " + w[0], w, row(m, w[0]));
		}
	}

	@Test
	public void nativeWidthMapsAreIdentity()
	{
		for (String id : new String[]{"inferno", "starry", "glass", "demo-still", "demo-reveal", "demo-ribbon", "demo-particles"})
		{
			final EngineTheme t = EngineThemeTest.ok(id);
			for (EngineTheme.Layer l : t.layers)
			{
				if (l.kind != EngineTheme.RIBBON && l.mode != EngineTheme.PIN)
				{
					assertTrue(id + " " + l.id, EngineMaps.of(t, l, t.fieldWidth, false).ident);
				}
			}
		}
	}

	@Test
	public void stretchMapsMatchTheTwin()
	{
		rows(EngineMaps.make(0, false, 1, 0, false, 0, 0, 354, 19, 316, 186), new int[][]{{0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1},
			{19, 19, 186, 0, 20, 130, 0, 19, 0, 0, 316}, {20, 20, 56, 0, 21, 186, 0, 22, 74, 0, 316},
			{112, 177, 186, 0, 178, 130, 0, 177, 0, 0, 316}, {204, 333, 130, 0, 334, 186, 0, 333, 0, 0, 316},
			{223, 353, 1, 0, 353, 0, 0, 353, 0, 0, 1}});
		rows(EngineMaps.make(0, false, 1, 0, false, 0, 0, 354, 19, 316, 586), new int[][]{{0, 0, 1, 0, 0, 0, 0, 1},
			{19, 19, 1, 0, 19, 0, 0, 1}, {20, 19, 810, 0, 20, 362, 0, 1172}, {312, 176, 270, 0, 177, 902, 0, 1172},
			{604, 334, 1, 0, 334, 0, 0, 1}, {623, 353, 1, 0, 353, 0, 0, 1}});
		rows(EngineMaps.make(0, false, 1, 0, false, 0, 0, 354, 19, 316, 1196), new int[][]{{0, 0, 1, 0, 0, 0, 0, 1},
			{19, 19, 1, 0, 19, 0, 0, 1}, {20, 19, 1, 0, 19, 0, 0, 1}, {617, 176, 880, 0, 177, 1512, 0, 2392},
			{1214, 334, 1, 0, 334, 0, 0, 1}, {1233, 353, 1, 0, 353, 0, 0, 1}});
	}

	@Test
	public void repeatMirrorsAndFadesAtSeams()
	{
		final EngineTheme t = EngineThemeTest.ok("inferno");
		rows(EngineMaps.of(t, t.layers[6], 586, false), new int[][]{{322, 322, 256, 0, 322, 0, 0, 256},
			{323, 323, 251, 0, 323, 5, 1720, 256}, {334, 334, 134, 0, 334, 122, 1720, 256}, {335, 334, 123, 0, 334, 133, 1720, 256},
			{346, 323, 6, 0, 323, 250, 1720, 256}, {347, 322, 256, 1720, 322, 0, 1720, 256}});
	}

	@Test
	public void endsKeepTheBorderColumns()
	{
		final EngineTheme t = EngineThemeTest.ok("glass");
		rows(EngineMaps.of(t, t.layers[0], 1200, false), new int[][]{{17, 17, 256, 0, 256}, {18, 18, 256, 0, 256},
			{19, 19, 256, 0, 256}, {20, 20, 256, 0, 256}, {1213, 82, 256, 0, 256}, {1214, 334, 256, 0, 256},
			{1215, 335, 256, 0, 256}, {1216, 336, 256, 0, 256}});
	}

	@Test
	public void wideStretchTurnsRepeatIntoStretch()
	{
		for (String id : new String[]{"inferno", "glass"})
		{
			final EngineTheme t = EngineThemeTest.ok(id);
			for (EngineTheme.Layer l : t.layers)
			{
				final EngineMaps s = EngineMaps.of(t, l, 600, true);
				final EngineMaps want = EngineMaps.make(0, l.mode == EngineTheme.STRETCH && l.nearest, 1, 0, false, 0, 0, t.w,
					t.fieldLeft, t.fieldWidth, 600);
				assertArrayEquals(want.idx, s.idx);
				assertArrayEquals(want.wt, s.wt);
				assertArrayEquals(want.toff, s.toff);
				assertArrayEquals(want.div, s.div);
			}
		}
		final EngineTheme st = EngineThemeTest.ok("starry");
		assertEquals(EngineTheme.PIN, st.layers[8].mode);
	}
}
