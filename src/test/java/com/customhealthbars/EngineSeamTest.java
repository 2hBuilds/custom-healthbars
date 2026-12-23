package com.customhealthbars;

import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Lot D1 (spec-java-v1 E.1 tests 37 to 39, 41, 42): the seams of the one engine: the factories and the bars' pinned values. */
public class EngineSeamTest
{
	static final String[] OLD = {"dawn1", "starry1", "inferno1"};

	static EngineBar engine(String picture)
	{
		Engine.use(EngineThemeTest.GSON);
		final EngineBar b = EngineBar.of(picture);
		assertNotNull(picture, b);
		return b;
	}

	@Test
	public void smallReasonsAreUnchanged()
	{
		Engine.use(EngineThemeTest.GSON);
		final Object[][] cases = {{"dawn1", 29, 7, SmallArt.WIDTH}, {"dawn1", 177, 7, SmallArt.WIDTH},
			{"starry1", 100, 6, SmallArt.HEIGHT}, {"starry1", 100, 10, SmallArt.HEIGHT},
			{"inferno1", 100, 7, SmallArt.DRAWN}, {"gold1", 100, 7, SmallArt.NO_PICTURE},
			{"dawn1", 100, 7, SmallArt.DRAWN}, {"starry1", 30, 5, SmallArt.DRAWN}, {"dawn1", 176, 9, SmallArt.DRAWN}};
		for (final Object[] c : cases)
		{
			final String p = (String) c[0];
			final int w = (int) c[1], h = (int) c[2], why = (int) c[3];
			assertEquals(p + " " + w + "x" + h, why, SmallArt.why(p, w, h));
			final SmallArt a = SmallArt.of(p, w, h, 0x2F6BFF);
			assertEquals(why == SmallArt.DRAWN, a != null);
			if (a != null)
			{
				assertEquals(w + 2, a.width());
				assertEquals(h + 2, a.height());
				final SmallBar s = a.bar();
				assertSame(a, s.art());
				final BufferedImage im = s.frame(0, w / 2, 0, 0, false, 100, EngineMath.NEVER, true);
				assertEquals(w + 2, im.getWidth());
				assertSame(im, s.frame(0, w / 2, 0, 0, false, 100, EngineMath.NEVER, true));
				assertEquals(1, s.composes());
			}
		}
	}

	/*
	 * The old bars' values, written out as literals so they outlive the old engines (lot E1, L31); themes in OLD's
	 * order, one row per box of BOXES: fitWidth, width (-1: not pinned there, the old bar kept its native width),
	 * height, boxLeft, boxTop, boxHeight, fieldLeft, fieldWidth, rise, lineTop, lineRows, markerRow, nameX, numberEnd,
	 * textY, fadeMs, moves.
	 */
	static final int[] BOXES = {200, 330, 600};
	static final String[] NAMES = {"fitWidth", "width", "height", "boxLeft", "boxTop", "boxHeight", "fieldLeft",
		"fieldWidth", "rise", "lineTop", "lineRows", "markerRow", "nameX", "numberEnd", "textY", "fadeMs", "moves"};
	static final int[][][] PINS = {
		{
			{190, -1, 56, 12, 2, 42, 17, 320, 2, 17, 25, 11, 10, 10, 2, 300, 1},
			{320, 354, 56, 12, 2, 42, 17, 320, 2, 17, 25, 11, 10, 10, 2, 300, 1},
			{590, -1, 56, 12, 2, 42, 17, 320, 2, 17, 25, 11, 10, 10, 2, 300, 1},
		},
		{
			{192, -1, 73, 2, 17, 42, 6, 322, 17, 11, 30, -5, 10, 9, 28, 350, 1},
			{322, 334, 73, 2, 17, 42, 6, 322, 17, 11, 30, -5, 10, 9, 28, 350, 1},
			{592, -1, 73, 2, 17, 42, 6, 322, 17, 11, 30, -5, 10, 9, 28, 350, 1},
		},
		{
			{186, 224, 73, 12, 28, 42, 19, 316, 1, 28, 31, 23, 9, 9, 30, 300, 1},
			{316, 354, 73, 12, 28, 42, 19, 316, 1, 28, 31, 23, 9, 9, 30, 300, 1},
			{586, 624, 73, 12, 28, 42, 19, 316, 1, 28, 31, 23, 9, 9, 30, 300, 1},
		},
	};
	/** Per theme: {the box's top, the label's top}. */
	static final int[][][] LABELS = {{{15, 0}, {29, 14}, {100, 85}}, {{10, 66}, {100, 65}}, {{10, 55}, {100, 54}}};
	/** The line marker, row by row: C the mark's colour, K black, a dot nothing; the same for the three themes. */
	static final String[] MARKER = {"KKKKKKKKK", "KCCCCCCCK", ".KCCCCCK.", "..KCCCK..", "...KCK..."};

	/** Every getter of a bar against theme i's pins. */
	static void geometry(StringBuilder bad, int i, PictureBar b)
	{
		for (int k = 0; k < BOXES.length; k++)
		{
			final int d = b.fitWidth(BOXES[k]);
			b.widthFor(d);
			final int[] got = {d, b.width(), b.height(), b.boxLeft(), b.boxTop(), b.boxHeight(), b.fieldLeft(),
				b.fieldWidth(), b.rise(), b.lineTop(), b.lineRows(), b.markerRow(), b.nameX(), b.numberEnd(), b.textY(),
				b.fadeMs(), b.moves() ? 1 : 0};
			for (int n = 0; n < NAMES.length; n++)
			{
				if (PINS[i][k][n] != -1 || n != 1)
				{
					same(bad, OLD[i] + " at box " + BOXES[k] + ": " + NAMES[n], PINS[i][k][n], got[n]);
				}
			}
		}
		for (int[] label : LABELS[i])
		{
			same(bad, OLD[i] + " labelTop " + label[0], label[1], b.labelTop(label[0]));
		}
	}

	/** The line's and the marker's pixels of a bar against theme i's pins, for two colours. */
	static void marks(StringBuilder bad, int i, PictureBar b)
	{
		for (int rgb : new int[]{0xFF3030, 0x40E0D0})
		{
			b.marks(rgb);
			final int rows = PINS[i][0][10];
			final int[] line = new int[2 * rows];
			for (int y = 0; y < rows; y++)
			{
				line[2 * y] = 0xFF000000 | rgb;
				line[2 * y + 1] = 0x73000000;
			}
			final int[] marker = new int[9 * MARKER.length];
			for (int p = 0; p < marker.length; p++)
			{
				final char c = MARKER[p / 9].charAt(p % 9);
				marker[p] = c == 'C' ? 0xFF000000 | rgb : c == 'K' ? 0xFF000000 : 0;
			}
			same(bad, OLD[i] + " mark rows", rows, b.mark().getHeight());
			same(bad, OLD[i] + " mark", java.util.Arrays.toString(line), java.util.Arrays.toString(px(b.mark())));
			same(bad, OLD[i] + " marker", java.util.Arrays.toString(marker), java.util.Arrays.toString(px(b.marker())));
		}
	}

	@Test
	public void seamGeometryEqualsThePins()
	{
		final StringBuilder bad = new StringBuilder();
		for (int i = 0; i < OLD.length; i++)
		{
			geometry(bad, i, engine(OLD[i]));
		}
		assertEquals("", bad.toString());
		// K.3: above, glass is boxY - 15 whenever boxY >= 15; below, the shared rule puts it under the bar
		final EngineBar e = engine("dawn1");
		assertEquals(10 - e.boxTop() + e.height(), e.labelTop(10));
		assertTrue(e.labelTop(10) >= 0);
	}

	/** Collects a mismatch (every one is reported, not only the first). */
	static void same(StringBuilder bad, String what, Object want, Object got)
	{
		if (!want.equals(got))
		{
			bad.append(what).append(": want ").append(want).append(", got ").append(got).append("; ");
		}
	}

	static int[] px(BufferedImage im)
	{
		return im.getRGB(0, 0, im.getWidth(), im.getHeight(), null, 0, im.getWidth());
	}

	@Test
	public void marksEqualThePins()
	{
		final StringBuilder bad = new StringBuilder();
		for (int i = 0; i < OLD.length; i++)
		{
			marks(bad, i, engine(OLD[i]));
		}
		assertEquals("", bad.toString().replaceAll("\\[[^]]*\\]", "[...]"));
	}

	@Test
	public void aMovingFrameReusesItsImage()
	{
		final EngineBar e = engine("inferno1");
		final int a = e.fitWidth(200), b = e.fitWidth(600);
		e.widthFor(a);
		final BufferedImage i1 = e.moving(1000, a / 2, 0, 0, false, 0x2F6BFF, 100, EngineMath.NEVER);
		final int[] p1 = e.pixels();
		e.widthFor(b);
		final BufferedImage i2 = e.moving(1040, b / 2, 0, 0, false, 0x2F6BFF, 100, EngineMath.NEVER);
		assertEquals(e.width(), i2.getWidth());
		e.widthFor(a);
		assertSame(i1, e.moving(1080, a / 2, 0, 0, false, 0x2F6BFF, 100, EngineMath.NEVER));
		assertSame(p1, e.pixels());
		e.widthFor(b);
		assertSame(i2, e.moving(1120, b / 2, 0, 0, false, 0x2F6BFF, 100, EngineMath.NEVER));
	}
}
