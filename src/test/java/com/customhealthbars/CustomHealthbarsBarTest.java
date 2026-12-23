package com.customhealthbars;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.List;
import net.runelite.api.Client;
import org.junit.Test;
import org.mockito.Mockito;
import org.slf4j.LoggerFactory;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Lot 2 of the health bar, T1 to T9: the bar in the Game look - its sections in pixels, finding the game's bar in a
 * frame, the place and the remembered snap, the skin, the painter, the skin cache and the overlay's one bar. The
 * numbers of T1 and T2 were printed by {@code docs/research/ks_bar_reference.py}. Then lot 3, T1 to T10: the bar
 * moves - the chip's shine, the trail, the flash, the beat, the fade-out, "Reduce motion", the layers and the overlay
 * through a hit; every float printed by the same script. Then lot T1, T1 to T16 (they replace lot 4's looks): the
 * themes - every theme covers the game's bar, paints its own pixels, hard frames and rectangular strips, a glow or a
 * shadow, the kill frame and glow, the cover in the overlay, the bar from the ratio alone, the skin cache, the cells,
 * the lit edge, the chip's ramp, the medallion and the engine's rules; their numbers were printed by
 * {@code docs/research/ks_theme_reference.py}; and lot 4's bar from the ratio alone in pixels. Then lot 5, T1
 * to T5: the unsure part in pixels, hatched in the skin, painted between the health and the chip, and no kill. Then
 * the column mark's painting, as the theme reference pictures use it.
 */
public class CustomHealthbarsBarTest
{
	private static final int GREEN = 0xFF00FF00;
	private static final int RED = 0xFFFF0000;
	private static final int BLUE = 0xFF2F6BFF;

	@Test
	public void theEdgeIsTheGamesRatioRule()
	{
		final int[][] cases = {
			{100, 100, 30, 30}, {99, 100, 30, 29}, {72, 100, 30, 21}, {45, 100, 30, 14}, {1, 100, 30, 1},
			{0, 100, 30, 0}, {3, 5, 30, 18}, {72, 100, 34, 24}, {150, 150, 30, 30}, {149, 150, 30, 29},
			{1, 2500, 160, 1}, {2499, 2500, 160, 159}, {-4, 100, 30, 0}, {130, 100, 30, 30},
		};
		for (int[] c : cases)
		{
			assertEquals("edge(" + c[0] + ", " + c[1] + ", " + c[2] + ")", c[3], BarPixels.edge(c[0], c[1], c[2]));
		}
	}

	@Test
	public void healthAndChipInPixels()
	{
		// max, hp, lowSum, width, health, chip
		final int[][] cases = {
			{100, 72, 0, 30, 21, 0}, {100, 72, 27, 30, 21, 7}, {100, 22, 22, 30, 7, 7}, {100, 72, 1, 30, 21, 1},
			{100, 100, 1, 30, 30, 1}, {2500, 2500, 3, 30, 30, 1}, {100, 1, 1, 30, 1, 1}, {100, 72, 27, 32, 23, 9},
			{5, 5, 5, 30, 30, 30},
		};
		for (int[] c : cases)
		{
			final BarValues v = BarValues.of(c[0], c[1], c[2], c[2], 0, false);
			assertEquals(v + " w" + c[3], c[4], BarPixels.health(v, c[3]));
			assertEquals(v + " w" + c[3], c[5], BarPixels.chip(v, c[3]));
		}
	}

	@Test
	public void sectionsNeverOverlapOrOverflow()
	{
		final int[] widths = {30, 34, 46, 160};
		final int[] maxes = {1, 2, 3, 5, 10, 29, 30, 31, 60, 100, 150, 255, 1000, 2500};
		for (int width : widths)
		{
			for (int max : maxes)
			{
				final int step = Math.max(1, max / 23);
				int lastEdge = -1;
				for (int hp = 0; hp <= max; hp += step)
				{
					final int edge = BarPixels.edge(hp, max, width);
					assertTrue("edge rises", edge >= lastEdge);
					lastEdge = edge;
					for (int sure = 0; sure <= hp; sure += step)
					{
						final BarValues v = BarValues.of(max, hp, sure, sure, 0, false);
						final int health = BarPixels.health(v, width);
						final int chip = BarPixels.chip(v, width);
						final String at = v + " w" + width;
						assertTrue(at, 0 <= chip && chip <= health && health <= width);
						if (health > 0)
						{
							assertEquals(at, sure > 0, chip > 0);
						}
						if (sure >= hp)
						{
							assertEquals(at, health, chip);
						}
					}
				}
			}
		}
	}

	/** A frame of {@code w} x {@code h} filled with {@code ground}. */
	private static int[] frame(int w, int h, int ground)
	{
		final int[] pixels = new int[w * h];
		java.util.Arrays.fill(pixels, ground);
		return pixels;
	}

	/** A bar of {@code rows} rows at (x, y): {@code g} greens then reds to {@code width}. */
	private static void bar(int[] pixels, int frameWidth, int x, int y, int width, int g, int rows, int top)
	{
		for (int r = 0; r < rows; r++)
		{
			for (int i = 0; i < width; i++)
			{
				pixels[(y + r) * frameWidth + x + i] = top | (i < g ? 0x00FF00 : 0xFF0000);
			}
		}
	}

	private static final int GROUND = 0xFF3A4A1E;

	private static boolean finds(int[] pixels, int ex, int ey, int width, int[] out)
	{
		return BarFind.near(pixels, 100, 60, ex, ey, width, out);
	}

	@Test
	public void theGamesBarIsFoundInAFrame()
	{
		int[] pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		int[] out = new int[3];
		assertTrue(finds(pixels, 38, 22, 30, out));
		assertEquals(List.of(40, 20, 21), List.of(out[0], out[1], out[2]));

		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0);
		out = new int[3];
		assertTrue("the top byte is not read", finds(pixels, 38, 22, 30, out));
		assertEquals(List.of(40, 20, 21), List.of(out[0], out[1], out[2]));

		for (int g : new int[]{30, 0})
		{
			pixels = frame(100, 60, GROUND);
			bar(pixels, 100, 40, 20, 30, g, 5, 0xFF000000);
			out = new int[3];
			assertTrue("g " + g, finds(pixels, 38, 22, 30, out));
			assertEquals(List.of(40, 20, g), List.of(out[0], out[1], out[2]));
		}

		// two bars: the nearer wins
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		bar(pixels, 100, 40, 34, 30, 21, 5, 0xFF000000);
		out = new int[3];
		assertTrue(finds(pixels, 41, 33, 30, out));
		assertEquals(List.of(40, 34), List.of(out[0], out[1]));
		assertTrue(finds(pixels, 41, 23, 30, out));
		assertEquals(List.of(40, 20), List.of(out[0], out[1]));

		// the tie: both 5 away, the smaller y
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		bar(pixels, 100, 40, 30, 30, 21, 5, 0xFF000000);
		out = new int[3];
		assertTrue(finds(pixels, 40, 25, 30, out));
		assertEquals(List.of(40, 20), List.of(out[0], out[1]));

		// not found, and out untouched
		final int[] untouched = {-7, -8, -9};
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 26, 18, 5, 0xFF000000);
		assertNotFound("26 wide", pixels, 38, 22, untouched);
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 4, 0xFF000000);
		assertNotFound("4 rows", pixels, 38, 22, untouched);
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 6, 0xFF000000);
		assertNotFound("6 rows", pixels, 38, 22, untouched);
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		pixels[22 * 100 + 40 + 25] = GREEN;
		assertNotFound("green, red, green", pixels, 38, 22, untouched);
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		for (int r = 0; r < 5; r++)
		{
			pixels[(20 + r) * 100 + 39] = GREEN;
		}
		assertNotFound("a 31st green before it", pixels, 38, 22, untouched);
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		for (int r = 0; r < 5; r++)
		{
			pixels[(20 + r) * 100 + 70] = GREEN;
		}
		assertNotFound("a green pixel right after the bar", pixels, 38, 22, untouched);
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		assertNotFound("9 px to the left", pixels, 31, 20, untouched);
		assertNotFound("21 px below", pixels, 40, 41, untouched);

		// at the frame's right and bottom edges
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 70, 55, 30, 21, 5, 0xFF000000);
		out = new int[3];
		assertTrue(finds(pixels, 70, 55, 30, out));
		assertEquals(List.of(70, 55, 21), List.of(out[0], out[1], out[2]));

		assertFalse(BarFind.near(null, 100, 60, 38, 22, 30, out));
		pixels = frame(100, 60, GROUND);
		bar(pixels, 100, 40, 20, 30, 21, 5, 0xFF000000);
		assertFalse(BarFind.near(pixels, 100, 60, 38, 22, 0, out));
	}

	private static final int YELLOW = 0xFFDBD300;
	private static final int DARK = 0xFF2D2B00;

	/** A second bar of 5 rows at (x, y), as over a Void Flare: {@code full} columns of {@code first}, then {@code second}. */
	private static void second(int[] pixels, int frameWidth, int x, int y, int width, int full, int first, int second)
	{
		for (int r = 0; r < 5; r++)
		{
			for (int i = 0; i < width; i++)
			{
				pixels[(y + r) * frameWidth + x + i] = i < full ? first : second;
			}
		}
	}

	private static List<Integer> stacked(int[] pixels, int cx, int ey)
	{
		final int[] out = {-9, -9, -9, -9};
		final boolean found = BarFind.stacked(pixels, 100, 60, cx, ey, out);
		assertEquals("left alone when not found", !found, out[0] == -9);
		return found ? List.of(out[0], out[1], out[2], out[3]) : null;
	}

	@Test
	public void aHealthBarAboveASecondBarIsFoundAtItsOwnWidth()
	{
		for (int gap = 0; gap <= 5; gap++)
		{
			for (int full : new int[]{0, 1, 17, 39, 40})
			{
				final int[] pixels = frame(100, 60, GROUND);
				bar(pixels, 100, 30, 15, 40, 16, 5, 0xFF000000);
				second(pixels, 100, 30, 20 + gap, 40, full, YELLOW, DARK);
				assertEquals("gap " + gap + " full " + full, gap >= 1 && gap <= 3 ? List.of(30, 15, 40, 16) : null,
					stacked(pixels, 50, 22));
			}
		}
	}

	@Test
	public void onlyAHealthBarOnASecondBarCountsAsStacked()
	{
		final int[] alone = frame(100, 60, GROUND);
		bar(alone, 100, 30, 15, 40, 40, 5, 0xFF000000);
		assertEquals("alone", null, stacked(alone, 50, 15));
		final int[] two = alone.clone();
		bar(two, 100, 30, 22, 40, 12, 5, 0xFF000000);
		assertEquals("two monsters' health bars", null, stacked(two, 50, 15));
		final int[] narrow = alone.clone();
		second(narrow, 100, 30, 22, 39, 12, YELLOW, DARK);
		assertEquals("another width", null, stacked(narrow, 50, 15));
		final int[] four = alone.clone();
		second(four, 100, 30, 22, 40, 12, YELLOW, DARK);
		java.util.Arrays.fill(four, 26 * 100, 27 * 100, GROUND);
		assertEquals("four rows", null, stacked(four, 50, 15));
		final int[] good = alone.clone();
		second(good, 100, 30, 22, 40, 12, YELLOW, DARK);
		assertEquals(List.of(30, 15, 40, 40), stacked(good, 50, 15));
		assertEquals("8 across", List.of(30, 15, 40, 40), stacked(good, 58, 15));
		assertEquals("9 across", null, stacked(good, 59, 15));
		assertEquals("20 down", List.of(30, 15, 40, 40), stacked(good, 50, 35));
		assertEquals("21 down", null, stacked(good, 50, 36));
		assertEquals("off the frame", null, stacked(good, -1, 15));
		assertEquals("off the frame", null, stacked(good, 100, 15));
		assertFalse(BarFind.stacked(null, 100, 60, 50, 15, new int[4]));
		assertFalse(BarFind.stacked(good, 100, 60, 50, 15, new int[3]));
	}

	/**
	 * A Void Flare at Yama, 2026-12-23: its health bar (40 wide) stands above a yellow bar, and the game's ratio and scale
	 * (12 of 30) are the yellow one's. Ours was drawn 30 wide, on the yellow bar.
	 */
	@Test
	public void aBarAboveASecondBarIsCoveredAtItsOwnPlaceAndWidth()
	{
		final int[] ground = frame(200, 100, 0xFF202020);
		final BarOverlay overlay = overlay(BarThemeChoice.CANDY_PINK);
		final BarSpot spot = new BarSpot(null, state(100, of(140, 140, 84, 84, 0, false)));
		final int[] both = ground.clone();
		bar(both, 200, 80, 40, 40, 40, 5, 0xFF000000);
		second(both, 200, 80, 47, 40, 16, YELLOW, DARK);
		overlay.place(both, 200, 100, spot, 12, 30, 100, 50, 1000, false);
		assertEquals(List.of(80, 40, 40), List.of(spot.x, spot.y, spot.width));
		assertTrue(spot.draw && spot.measured);
		assertEquals("the 40 and its frame", 42, spot.skin.width);
		// something drawn over the yellow bar: ours stays where it was
		overlay.place(ground.clone(), 200, 100, spot, 13, 30, 100, 50, 1010, false);
		assertEquals(List.of(80, 40, 40), List.of(spot.x, spot.y, spot.width));
		// the game's own numbers, as the frame asks first: the second bar's 30 is not taken for the width
		overlay.awake(spot, 30, 13, 1010, false);
		assertEquals(40, spot.width);
		// another monster is still guessed at the usual place, not above a second bar
		final BarSpot other = new BarSpot(null, state(101, of(100, 73, 0, 0, 0, false)));
		overlay.place(ground.clone(), 200, 100, other, 22, 30, 100, 50, 1010, false);
		assertEquals(List.of(85, 48), List.of(other.x, other.y));
		// the yellow bar goes, the health bar hidden for a frame: guessed at the usual place, no longer higher up
		final BarSpot gone = new BarSpot(null, state(100, of(140, 140, 84, 84, 0, false)));
		overlay.place(both.clone(), 200, 100, gone, 12, 30, 100, 50, 1010, false);
		overlay.place(ground.clone(), 200, 100, gone, 16, 40, 100, 50, 1015, false);
		assertEquals(List.of(80, 48), List.of(gone.x, gone.y));
		// the yellow bar goes: the health bar is back at the usual place
		final int[] one = ground.clone();
		bar(one, 200, 80, 47, 40, 16, 5, 0xFF000000);
		overlay.place(one, 200, 100, spot, 16, 40, 100, 50, 1020, false);
		assertEquals(List.of(80, 47, 40), List.of(spot.x, spot.y, spot.width));
		assertFalse(spot.measured);
	}

	/** With no hitpoints known, the health drawn is the green bar's, not the second bar's level. */
	@Test
	public void aStackedBarsHealthIsReadFromItsGreen()
	{
		final int[] both = frame(200, 100, 0xFF202020);
		bar(both, 200, 80, 40, 40, 40, 5, 0xFF000000);
		second(both, 200, 80, 47, 40, 4, YELLOW, DARK);
		final BarSpot spot = new BarSpot(null, state(100, null));
		overlay(BarThemeChoice.CANDY_PINK).place(both, 200, 100, spot, 3, 30, 100, 50, 1000, false);
		assertEquals(spot.skin.inner, spot.frame.health);
	}

	private static void assertNotFound(String what, int[] pixels, int ex, int ey, int[] untouched)
	{
		final int[] out = untouched.clone();
		assertFalse(what, finds(pixels, ex, ey, 30, out));
		assertEquals(what, List.of(untouched[0], untouched[1], untouched[2]), List.of(out[0], out[1], out[2]));
	}

	private static DamageTracker.State state(int npcId, BarValues bar)
	{
		final DamageTracker.State state = new DamageTracker.State(1L, npcId, 100, 0, new HealPeriods());
		state.bar = bar;
		return state;
	}

	private static List<Integer> offset(BarSpot spot, BarPlace.Latest latest)
	{
		return List.of(BarPlace.dx(spot, latest), BarPlace.dy(spot, latest));
	}

	@Test
	public void aBarIsPlacedFromItsAnchorAndTheSnapIsRemembered()
	{
		assertEquals(85, BarPlace.left(100, 30));
		assertEquals(85, BarPlace.left(100, 31));
		assertEquals(48, BarPlace.top(50));
		final BarSpot one = new BarSpot(null, state(100, null));
		final BarSpot two = new BarSpot(null, state(100, null));
		final BarPlace.Latest latest = new BarPlace.Latest();
		assertEquals(List.of(0, 0), offset(one, latest));
		assertEquals(List.of(0, 0), offset(two, latest));
		assertTrue(BarPlace.found(one, latest, 1, -2));
		assertEquals(List.of(1, -2), offset(one, latest));
		assertFalse(BarPlace.found(one, latest, 1, -2));
		assertEquals("the latest of all", List.of(1, -2), offset(two, latest));
		assertTrue(BarPlace.found(two, latest, 0, 0));
		assertEquals(List.of(0, 0), offset(two, latest));
		assertEquals(List.of(1, -2), offset(one, latest));
		assertTrue(BarPlace.lost(one));
		assertFalse(BarPlace.lost(one));
		assertEquals(List.of(1, -2), offset(one, latest));
		assertEquals(List.of(0, 0), offset(new BarSpot(null, state(100, null)), latest));
	}

	private static void assertEvery(BufferedImage image, int argb)
	{
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				assertEquals("(" + x + ", " + y + ")", Integer.toHexString(argb), Integer.toHexString(image.getRGB(x, y)));
			}
		}
	}

	@Test
	public void theGameLookSkinIsTheGamesOwnColours()
	{
		final BarSkin skin = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		for (BufferedImage image : new BufferedImage[]{skin.frame, skin.health, skin.chip})
		{
			assertEquals(30, image.getWidth());
			assertEquals(5, image.getHeight());
			assertEquals(BufferedImage.TYPE_INT_ARGB_PRE, image.getType());
		}
		assertEvery(skin.frame, RED);
		assertEvery(skin.health, GREEN);
		assertEvery(skin.chip, BLUE);
		final BarSkin wide = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 40, 5, BarSize.GAME);
		for (BufferedImage image : new BufferedImage[]{wide.frame, wide.health, wide.chip})
		{
			assertEquals(40, image.getWidth());
			assertEquals(5, image.getHeight());
		}
	}

	private static final int GROUND_7 = 0xFF102030;

	private static BufferedImage canvas(int w, int h, int ground)
	{
		final BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
		java.util.Arrays.fill(((DataBufferInt) image.getRaster().getDataBuffer()).getData(), ground);
		return image;
	}

	/** Every pixel of the image: the bar's rows read as {@code spans} (from x, to x, colour), the rest the ground. */
	private static void assertBar(BufferedImage image, int ground, int top, int[]... spans)
	{
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				int expected = ground;
				if (y >= top && y < top + 5)
				{
					for (int[] span : spans)
					{
						if (x >= span[0] && x <= span[1])
						{
							expected = span[2];
						}
					}
				}
				assertEquals("(" + x + ", " + y + ")", Integer.toHexString(expected),
					Integer.toHexString(image.getRGB(x, y)));
			}
		}
	}

	/** Lot 3's frame fields at rest: no trail, shine, flash or beat, the bar fully shown. */
	private static void still(BarFrame f)
	{
		f.trail = 0;
		f.shine = 0f;
		f.flash = 0f;
		f.beat = -1f;
		f.alpha = 1f;
	}

	private static void paint(BarSkin skin, int health, int chip, int[]... spans)
	{
		final BufferedImage image = canvas(60, 20, GROUND_7);
		final Graphics2D g = image.createGraphics();
		final Composite composite = g.getComposite();
		final Shape clip = g.getClip();
		final AffineTransform transform = g.getTransform();
		final BarFrame f = new BarFrame();
		f.health = health;
		f.chip = chip;
		still(f);
		BarPaint.draw(g, skin, 10, 5, f);
		assertEquals(composite, g.getComposite());
		assertTrue(Objects.equals(clip, g.getClip()));
		assertEquals(transform, g.getTransform());
		g.dispose();
		assertBar(image, GROUND_7, 5, spans);
	}

	@Test
	public void aBarIsPaintedFromItsSections()
	{
		final BarSkin skin = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		paint(skin, 21, 7, new int[]{10, 23, GREEN}, new int[]{24, 30, BLUE}, new int[]{31, 39, RED});
		paint(skin, 21, 21, new int[]{10, 30, BLUE}, new int[]{31, 39, RED});
		paint(skin, 0, 0, new int[]{10, 39, RED});
		paint(skin, 30, 0, new int[]{10, 39, GREEN});

		// each strip is drawn from its own columns: a marker in each shows where it landed
		final BarSkin marked = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		marked.chip.setRGB(20, 2, 0xFFFFFFFF);
		marked.health.setRGB(3, 2, 0xFF000000);
		final BufferedImage image = canvas(60, 20, GROUND_7);
		final Graphics2D g = image.createGraphics();
		final BarFrame f = new BarFrame();
		f.health = 21;
		f.chip = 7;
		still(f);
		BarPaint.draw(g, marked, 10, 5, f);
		g.dispose();
		for (int y = 5; y < 10; y++)
		{
			for (int x = 10; x < 40; x++)
			{
				int expected = x <= 23 ? GREEN : x <= 30 ? BLUE : RED;
				if (x == 30 && y == 7)
				{
					expected = 0xFFFFFFFF;
				}
				if (x == 13 && y == 7)
				{
					expected = 0xFF000000;
				}
				assertEquals("(" + x + ", " + y + ")", Integer.toHexString(expected),
					Integer.toHexString(image.getRGB(x, y)));
			}
		}
	}

	@Test
	public void theSkinCacheBuildsOnce()
	{
		final BarSkins skins = new BarSkins();
		final BarSkin first = skins.get(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		assertSame(first, skins.get(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME));
		assertNotSame(first, skins.get(BarThemes.GAME, 0xFF00FF, 30, 5, BarSize.GAME));
		assertNotSame(first, skins.get(BarThemes.GAME, 0x2F6BFF, 40, 5, BarSize.GAME));
		skins.clear();
		assertNotSame(first, skins.get(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME));
	}

	private static int[] pixelsOf(BufferedImage image)
	{
		return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
	}

	private static void draw(BarOverlay overlay, BufferedImage image, BarSpot spot, int ratio, int scale, int ax, int ay)
	{
		draw(overlay, image, spot, ratio, scale, ax, ay, 1000, true);
	}

	private static void draw(BarOverlay overlay, BufferedImage image, BarSpot spot, int ratio, int scale, int ax, int ay,
		long now, boolean still)
	{
		final Graphics2D g = image.createGraphics();
		overlay.place(pixelsOf(image), image.getWidth(), image.getHeight(), spot, ratio, scale, ax, ay, now, still);
		overlay.paint(g, spot);
		g.dispose();
	}

	private static List<String> lines(ListAppender<ILoggingEvent> appender)
	{
		return appender.list.stream().map(ILoggingEvent::getFormattedMessage).filter(m -> m.startsWith("bar place"))
			.collect(Collectors.toList());
	}

	@Test
	public void theOverlayDrawsOnTheGamesBarOrWhereItWillBe()
	{
		final Logger logger = (Logger) LoggerFactory.getLogger(BarOverlay.class);
		logger.setLevel(Level.DEBUG);
		final ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		logger.addAppender(appender);
		try
		{
			final BarOverlay overlay = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(),
				new CustomHealthbarsConfig()
				{
				});
			final int ground = 0xFF202020;
			final BarSpot spot = new BarSpot(null, state(100, BarValues.of(100, 73, 27, 27, 0, false)));

			BufferedImage image = canvas(200, 100, ground);
			bar(pixelsOf(image), 200, 86, 47, 30, 22, 5, 0xFF000000);
			draw(overlay, image, spot, 22, 30, 100, 50);
			assertBar(image, ground, 47, new int[]{86, 99, GREEN}, new int[]{100, 107, BLUE},
				new int[]{108, 115, RED});
			// the same draw again, on the next frame (the game draws its bar anew), logs nothing more
			image = canvas(200, 100, ground);
			bar(pixelsOf(image), 200, 86, 47, 30, 22, 5, 0xFF000000);
			draw(overlay, image, spot, 22, 30, 100, 50);
			assertEquals(List.of("bar place: npc 100 found true dx 1 dy -1"), lines(appender));

			// no bar in the frame: the estimate (105, 58) plus the remembered 1, -1, the remembered width
			image = canvas(200, 100, ground);
			draw(overlay, image, spot, -1, -1, 120, 60);
			assertBar(image, ground, 57, new int[]{106, 119, GREEN}, new int[]{120, 127, BLUE},
				new int[]{128, 135, RED});
			assertEquals(List.of("bar place: npc 100 found true dx 1 dy -1",
				"bar place: npc 100 found false dx 1 dy -1"), lines(appender));

			// nothing to add, or no values: nothing is drawn
			image = canvas(200, 100, ground);
			draw(overlay, image, new BarSpot(null, state(100, BarValues.of(100, 73, 0, 0, 0, false))), -1, -1, 120, 60);
			assertBar(image, ground, 0);
			draw(overlay, image, new BarSpot(null, state(100, null)), -1, -1, 120, 60);
			assertBar(image, ground, 0);

			// the width: the game's scale 40 is drawn, and remembered when the game shows no bar
			final BarOverlay fresh = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(),
				new CustomHealthbarsConfig()
				{
				});
			final BarSpot wide = new BarSpot(null, state(100, BarValues.of(100, 73, 27, 27, 0, false)));
			image = canvas(200, 100, ground);
			draw(fresh, image, wide, 22, 40, 100, 50);
			assertBar(image, ground, 48, new int[]{80, 97, GREEN}, new int[]{98, 108, BLUE}, new int[]{109, 119, RED});
			assertEquals(40, wide.width);
			image = canvas(200, 100, ground);
			draw(fresh, image, wide, -1, -1, 100, 50);
			assertBar(image, ground, 48, new int[]{80, 97, GREEN}, new int[]{98, 108, BLUE}, new int[]{109, 119, RED});
		}
		finally
		{
			logger.detachAppender(appender);
		}
	}

	// ---------------------------------------------------------------- lot 3: the bar moves

	private static final float NEAR = 0.0005f;

	private static BarValues of(int max, int hp, int lowSum, int highSum, int unsureSum, boolean slated)
	{
		return BarValues.of(max, hp, lowSum, highSum, unsureSum, slated);
	}

	/** T1's three looks: nothing at 0, a chip of 27 at 1000, the hit landed at 1600. */
	private static BarMotion hit()
	{
		final BarMotion m = new BarMotion();
		m.see(of(100, 72, 0, 0, 0, false), false, 0);
		m.see(of(100, 72, 27, 27, 0, false), false, 1000);
		m.see(of(100, 45, 0, 0, 0, false), false, 1600);
		return m;
	}

	@Test
	public void theChipShinesAndTheTrailHoldsThenDrains()
	{
		final BarMotion m = new BarMotion();
		m.see(of(100, 72, 0, 0, 0, false), false, 0);
		m.see(of(100, 72, 27, 27, 0, false), false, 1000);
		final long[] shineAt = {1000, 1020, 1060, 1120, 1300};
		final float[] shine = {0.5f, 0.3472f, 0.125f, 0f, 0f};
		for (int i = 0; i < shineAt.length; i++)
		{
			assertEquals("chipShine(" + shineAt[i] + ")", shine[i], m.chipShine(shineAt[i]), NEAR);
		}
		m.see(of(100, 45, 0, 0, 0, false), false, 1600);
		final long[] trailAt = {1600, 1700, 1950, 2000, 2100, 2250, 2300};
		final float[] trail = {27f, 27f, 27f, 15.625f, 3.375f, 0f, 0f};
		for (int i = 0; i < trailAt.length; i++)
		{
			assertEquals("trailLeft(" + trailAt[i] + ")", trail[i], m.trailLeft(trailAt[i]), NEAR);
		}
		assertEquals(0.6f, m.flash(1600), NEAR);
		assertEquals(0.216f, m.flash(1700), NEAR);
		assertEquals(0f, m.flash(1850), NEAR);
	}

	@Test
	public void damageOnDamagePilesIntoOneTrail()
	{
		final BarMotion m = hit();
		m.see(of(100, 42, 0, 0, 0, false), false, 1700);
		assertEquals(30f, m.trailLeft(1700), NEAR);
		assertEquals("not the player's own: no new flash", 0.216f, m.flash(1700), NEAR);
		m.see(of(100, 43, 0, 0, 0, false), false, 1800);
		assertEquals("a heal leaves the trail", 30f, m.trailLeft(1800), NEAR);
		assertEquals("the hold started again at 1700", 30f, m.trailLeft(2050), NEAR);
		assertEquals(17.3611f, m.trailLeft(2100), NEAR);
		assertEquals(0f, m.trailLeft(2350), NEAR);
	}

	@Test
	public void aChipThatGrowsDoesNotShineAgain()
	{
		final BarMotion m = new BarMotion();
		m.see(of(100, 72, 27, 27, 0, false), false, 1000);
		m.see(of(100, 72, 40, 40, 0, false), false, 1060);
		assertEquals(0.125f, m.chipShine(1060), NEAR);
		m.see(of(100, 72, 0, 0, 0, false), false, 2000);
		m.see(of(100, 72, 5, 5, 0, false), false, 3000);
		assertEquals(0.5f, m.chipShine(3000), NEAR);
	}

	@Test
	public void theKillShotBeats()
	{
		final BarMotion m = new BarMotion();
		assertEquals(-1f, m.beat(0), NEAR);
		m.see(of(100, 22, 22, 22, 0, true), false, 600);
		final long[] at = {600, 850, 1100, 1350, 1600};
		final float[] beat = {1f, 0.5f, 0f, 0.5f, 1f};
		for (int i = 0; i < at.length; i++)
		{
			assertEquals("beat(" + at[i] + ")", beat[i], m.beat(at[i]), NEAR);
		}
		m.see(of(100, 22, 22, 22, 0, false), false, 1700);
		assertEquals(-1f, m.beat(1700), NEAR);
		m.see(of(100, 22, 22, 22, 0, true), false, 2000);
		assertEquals(1f, m.beat(2000), NEAR);
	}

	@Test
	public void theBarFadesOutWhenItHasNothingToSay()
	{
		final BarMotion m = new BarMotion();
		assertFalse(m.see(of(100, 72, 0, 0, 0, false), false, 0));
		assertEquals(0f, m.barAlpha(0), NEAR);
		assertTrue(m.see(of(100, 72, 27, 27, 0, false), false, 1000));
		assertEquals(1f, m.barAlpha(1000), NEAR);
		assertTrue(m.see(of(100, 45, 0, 0, 0, false), false, 1600));
		assertFalse(m.see(of(100, 45, 0, 0, 0, false), false, 2400));
		final long[] at = {2400, 2525, 2650, 2700};
		final float[] alpha = {1f, 0.125f, 0f, 0f};
		for (int i = 0; i < at.length; i++)
		{
			assertEquals("barAlpha(" + at[i] + ")", alpha[i], m.barAlpha(at[i]), NEAR);
		}
		assertTrue(m.see(of(100, 45, 5, 5, 0, false), false, 3000));
		assertEquals(1f, m.barAlpha(3000), NEAR);
		assertTrue("a held kill", new BarMotion().see(of(100, 22, 22, 22, 0, false), false, 0));
	}

	@Test
	public void theTrailInPixels()
	{
		final BarValues v = of(100, 45, 0, 0, 0, false);
		assertEquals(7, BarPixels.trail(v, 27f, 30));
		assertEquals(4, BarPixels.trail(v, 15.625f, 30));
		assertEquals(1, BarPixels.trail(v, 3.375f, 30));
		assertEquals(0, BarPixels.trail(v, 0f, 30));
		assertEquals(0, BarPixels.trail(v, -1f, 30));
		assertEquals("cut at the max", 3, BarPixels.trail(of(100, 90, 0, 0, 0, false), 27f, 30));
		assertEquals(7, BarPixels.trail(of(100, 0, 0, 0, 0, false), 22f, 30));
	}

	@Test
	public void reduceMotionSnaps()
	{
		final BarMotion m = hit();
		final BarFrame f = new BarFrame();
		m.fill(f, of(100, 45, 0, 0, 0, false), false, 30, 1600, true);
		assertEquals(0, f.trail);
		assertEquals(0f, f.shine, NEAR);
		assertEquals(0f, f.flash, NEAR);
		assertEquals(-1f, f.beat, NEAR);
		assertEquals("nothing to say", 0f, f.alpha, NEAR);
		m.fill(f, of(100, 22, 22, 22, 0, true), false, 30, 1600, true);
		assertEquals(0.5f, f.beat, NEAR);
		assertEquals(1f, f.alpha, NEAR);

		final BarMotion moving = hit();
		moving.fill(f, of(100, 45, 0, 0, 0, false), false, 30, 1600, false);
		assertEquals(7, f.trail);
		assertEquals(0.6f, f.flash, NEAR);
		assertEquals(1f, f.alpha, NEAR);
		assertEquals(14, f.health);
		assertEquals(0, f.chip);
	}

	@Test
	public void theSkinsTrailIsAPaleChip()
	{
		final BarSkin skin = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		for (BufferedImage image : new BufferedImage[]{skin.trail, skin.white})
		{
			assertEquals(30, image.getWidth());
			assertEquals(5, image.getHeight());
			assertEquals(BufferedImage.TYPE_INT_ARGB_PRE, image.getType());
		}
		assertEvery(skin.trail, 0xFFABC3FF);
		assertEvery(skin.white, 0xFFFFFFFF);
	}

	/** Every pixel of the image, each channel within 2: the bar's rows read as {@code spans}, the rest the ground. */
	private static void assertNearBar(BufferedImage image, int ground, int top, int[]... spans)
	{
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				int expected = ground;
				if (y >= top && y < top + 5)
				{
					for (int[] span : spans)
					{
						if (x >= span[0] && x <= span[1])
						{
							expected = span[2];
						}
					}
				}
				assertNear("(" + x + ", " + y + ")", expected, image.getRGB(x, y));
			}
		}
	}

	/** The bar's rows at x {@code from} to {@code to}, each channel within 2 of {@code rgb}. */
	private static void assertSpan(BufferedImage image, int top, int from, int to, int rgb)
	{
		for (int y = top; y < top + 5; y++)
		{
			for (int x = from; x <= to; x++)
			{
				assertNear("(" + x + ", " + y + ")", rgb, image.getRGB(x, y));
			}
		}
	}

	private static void assertNear(String at, int expected, int actual)
	{
		for (int shift = 0; shift <= 16; shift += 8)
		{
			final int e = (expected >> shift) & 0xFF;
			final int a = (actual >> shift) & 0xFF;
			assertTrue(at + " expected " + Integer.toHexString(expected) + " was " + Integer.toHexString(actual),
				Math.abs(e - a) <= 2);
		}
	}

	private static int rgb(int r, int g, int b)
	{
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private static BarFrame layers(int health, int chip, int trail, float shine, float flash, float beat, float alpha)
	{
		final BarFrame f = new BarFrame();
		f.health = health;
		f.chip = chip;
		f.trail = trail;
		f.shine = shine;
		f.flash = flash;
		f.beat = beat;
		f.alpha = alpha;
		return f;
	}

	/** The frame drawn at (10, 5) on the 60 x 20 ground; the graphics' composite is checked to be put back. */
	private static BufferedImage painted(BarSkin skin, BarFrame f)
	{
		final BufferedImage image = canvas(60, 20, GROUND_7);
		final Graphics2D g = image.createGraphics();
		final Composite composite = g.getComposite();
		BarPaint.draw(g, skin, 10, 5, f);
		assertSame(composite, g.getComposite());
		g.dispose();
		return image;
	}

	@Test
	public void theLayersArePaintedInOrder()
	{
		final BarSkin skin = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		final int pale = 0xFFABC3FF;
		final int white = 0xFFFFFFFF;
		// (a) the trail right of the health
		assertNearBar(painted(skin, layers(14, 0, 7, 0f, 0f, -1f, 1f)), GROUND_7, 5,
			new int[]{10, 23, GREEN}, new int[]{24, 30, pale}, new int[]{31, 39, RED});
		// (b) the flash over the trail only
		assertNearBar(painted(skin, layers(14, 0, 7, 0f, 1f, -1f, 1f)), GROUND_7, 5,
			new int[]{10, 23, GREEN}, new int[]{24, 30, white}, new int[]{31, 39, RED});
		// (c) the shine over the chip only
		assertNearBar(painted(skin, layers(21, 7, 0, 0.5f, 0f, -1f, 1f)), GROUND_7, 5,
			new int[]{10, 23, GREEN}, new int[]{24, 30, rgb(151, 181, 255)}, new int[]{31, 39, RED});
		// (d) the beat over the whole inside
		assertNearBar(painted(skin, layers(7, 7, 0, 0f, 0f, 1f, 1f)), GROUND_7, 5,
			new int[]{10, 16, rgb(99, 144, 255)}, new int[]{17, 39, rgb(255, 64, 64)});
		// (e) the whole bar at half, layer by layer
		final BufferedImage half = painted(skin, layers(14, 0, 7, 0f, 0f, -1f, 0.5f));
		assertSpan(half, 5, 31, 39, rgb(136, 16, 24));
		assertSpan(half, 5, 10, 23, rgb(68, 136, 12));
		// (f) alpha 0: nothing
		assertNearBar(painted(skin, layers(14, 0, 7, 1f, 1f, 1f, 0f)), GROUND_7, 0);
		// (g) a trail cut at the bar's inner width
		assertNearBar(painted(skin, layers(21, 0, 20, 0f, 0f, -1f, 1f)), GROUND_7, 5,
			new int[]{10, 30, GREEN}, new int[]{31, 39, pale});
	}

	@Test
	public void theOverlayMovesTheBarThroughAHit()
	{
		final int ground = 0xFF202020;
		final int pale = 0xFFABC3FF;
		for (boolean still : new boolean[]{false, true})
		{
			final BarOverlay overlay = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(),
				new CustomHealthbarsConfig()
				{
				});
			final DamageTracker.State state = state(100, BarValues.of(100, 73, 27, 27, 0, false));
			final BarSpot spot = new BarSpot(null, state);
			final String at = still ? "still" : "moving";

			// (1) the chip appears, with its shine (none when still)
			BufferedImage image = canvas(200, 100, ground);
			draw(overlay, image, spot, -1, -1, 100, 50, 1000, still);
			assertNearBar(image, ground, 48, new int[]{85, 98, GREEN},
				new int[]{99, 106, still ? BLUE : rgb(151, 181, 255)}, new int[]{107, 114, RED});
			// (2) the shine is gone
			image = canvas(200, 100, ground);
			draw(overlay, image, spot, -1, -1, 100, 50, 1200, still);
			assertNearBar(image, ground, 48, new int[]{85, 98, GREEN}, new int[]{99, 106, BLUE},
				new int[]{107, 114, RED});

			// (3) the hit lands: the trail (none when still)
			state.bar = BarValues.of(100, 46, 0, 0, 0, false);
			image = canvas(200, 100, ground);
			draw(overlay, image, spot, -1, -1, 100, 50, 1600, still);
			if (still)
			{
				assertNearBar(image, ground, 0);
			}
			image = canvas(200, 100, ground);
			draw(overlay, image, spot, -1, -1, 100, 50, 1900, still);
			if (still)
			{
				assertNearBar(image, ground, 0);
			}
			else
			{
				assertNearBar(image, ground, 48, new int[]{85, 98, GREEN}, new int[]{99, 106, pale},
					new int[]{107, 114, RED});
			}

			// (4) the trail is gone and the bar fades out
			for (long now : new long[]{2300, 2400})
			{
				image = canvas(200, 100, ground);
				draw(overlay, image, spot, -1, -1, 100, 50, now, still);
				if (still)
				{
					assertNearBar(image, ground, 0);
				}
			}
			image = canvas(200, 100, ground);
			draw(overlay, image, spot, -1, -1, 100, 50, 2700, still);
			assertTrue(at, java.util.Arrays.stream(pixelsOf(image)).allMatch(p -> p == ground));
		}
	}

	// ---------------------------------------------------------------- lot T1: the themes

	private static final BarTheme[] TEN = {BarThemes.RUNESTONE, BarThemes.GILDED, BarThemes.DRAGON,
		BarThemes.CROSSHAIR, BarThemes.CANDY_PINK, BarThemes.FROST, BarThemes.GRIM_IRON, BarThemes.NEON_SYNTH,
		BarThemes.ROYAL, BarThemes.MINIMAL};

	private static BarSkin skin(BarTheme theme, BarSize size)
	{
		return BarSkin.build(theme, 0x2F6BFF, 30, 5, size);
	}

	private static String hex(int argb)
	{
		return Integer.toHexString(argb);
	}

	private static int alpha(BufferedImage image, int x, int y)
	{
		return image.getRGB(x, y) >>> 24;
	}

	private static int red(int argb)
	{
		return (argb >> 16) & 0xFF;
	}

	private static int green(int argb)
	{
		return (argb >> 8) & 0xFF;
	}

	private static int blue(int argb)
	{
		return argb & 0xFF;
	}

	/** The alpha, and each channel {@code (c * a + 127) / 255}: what a premultiplied raster holds. */
	private static int pre(int argb)
	{
		final int a = argb >>> 24;
		return a << 24 | (red(argb) * a + 127) / 255 << 16 | (green(argb) * a + 127) / 255 << 8
			| (blue(argb) * a + 127) / 255;
	}

	/** The raster's own int at (x, y): premultiplied. */
	private static int raw(BufferedImage image, int x, int y)
	{
		return ((int[]) image.getRaster().getDataElements(x, y, null))[0];
	}

	private static void assertPixel(String at, int argb, BufferedImage image, int x, int y)
	{
		assertEquals(at + " (" + x + ", " + y + ")", hex(argb), hex(image.getRGB(x, y)));
	}

	private static void assertRaw(String at, int value, BufferedImage image, int x, int y)
	{
		assertEquals(at + " raw (" + x + ", " + y + ")", hex(value), hex(raw(image, x, y)));
	}

	/** Each channel of {@code actual} within {@code within} of {@code expected}. */
	private static void assertWithin(String at, int expected, int actual, int within)
	{
		for (int shift = 0; shift <= 16; shift += 8)
		{
			final int e = (expected >> shift) & 0xFF;
			final int a = (actual >> shift) & 0xFF;
			assertTrue(at + " expected " + hex(expected) + " was " + hex(actual), Math.abs(e - a) <= within);
		}
	}

	private static List<Integer> sizes(BarSkin s)
	{
		return List.of(s.width, s.height, s.left, s.top, s.inX, s.inY, s.inner, s.innerHeight);
	}

	@Test
	public void everyThemeCoversTheGamesBar()
	{
		for (BarThemeChoice choice : BarThemeChoice.values())
		{
			for (BarSize size : BarSize.values())
			{
				for (int gameWidth : new int[]{30, 60, 120, 160})
				{
					final BarSkin skin = BarSkin.build(choice.theme, 0x2F6BFF, gameWidth, 5, size);
					final String at = choice + " " + size + " " + gameWidth;
					for (BufferedImage image : new BufferedImage[]{skin.frame, skin.frameKill})
					{
						assertEquals(at, skin.width, image.getWidth());
						assertEquals(at, skin.height, image.getHeight());
						for (int y = skin.top; y < skin.top + 5; y++)
						{
							for (int x = skin.left; x < skin.left + gameWidth; x++)
							{
								assertEquals(at + " (" + x + ", " + y + ")", 255, alpha(image, x, y));
							}
						}
					}
					if (choice == BarThemeChoice.GAME)
					{
						assertEquals(at, List.of(gameWidth, 5, 0, 0, 0, 0, gameWidth, 5, 0),
							List.of(skin.width, skin.height, skin.left, skin.top, skin.inX, skin.inY, skin.inner,
								skin.innerHeight, skin.pad));
					}
					else
					{
						assertEquals(at, 8, skin.pad);
					}
				}
			}
		}
		final int[][] runestone = {{32, 7, 1, 1, 1, 1, 30, 5}, {40, 11, 5, 3, 2, 2, 36, 7}, {50, 13, 10, 4, 2, 2, 46, 9}};
		final int[][] gilded = {{38, 7, 4, 1, 4, 1, 30, 5}, {50, 11, 10, 3, 7, 2, 36, 7}, {62, 13, 16, 4, 8, 2, 46, 9}};
		final int[][] dragon = {{38, 7, 4, 1, 4, 1, 30, 5}, {50, 11, 10, 3, 7, 2, 36, 7}, {68, 17, 22, 6, 17, 4, 43, 9}};
		final int[][] killShot = {{38, 7, 4, 1, 4, 1, 30, 5}, {50, 11, 10, 3, 7, 2, 36, 7}, {65, 17, 19, 6, 17, 4, 40, 9}};
		final int[][] candy = {{32, 7, 1, 1, 1, 1, 30, 5}, {40, 11, 5, 3, 2, 2, 36, 7}, {59, 17, 19, 6, 17, 4, 40, 9}};
		final int[][] neon = {{38, 7, 4, 1, 4, 1, 30, 5}, {46, 9, 8, 2, 5, 1, 36, 7}, {58, 11, 14, 3, 6, 1, 46, 9}};
		final int[][] minimal = {{30, 5, 0, 0, 0, 0, 30, 5}, {36, 7, 3, 1, 0, 0, 36, 7}, {46, 9, 8, 2, 0, 0, 46, 9}};
		final int[][][] table = {runestone, gilded, dragon, killShot, candy, candy, candy, neon, dragon, minimal};
		for (int t = 0; t < TEN.length; t++)
		{
			for (int s = 0; s < 3; s++)
			{
				final BarSize size = BarSize.values()[s];
				final List<Integer> want = new java.util.ArrayList<>();
				for (int v : table[t][s])
				{
					want.add(v);
				}
				assertEquals(TEN[t].name + " " + size, want, sizes(skin(TEN[t], size)));
			}
		}
		final int[][] wide = {{60, 98, 73}, {120, 158, 133}, {160, 198, 173}};
		for (int[] w : wide)
		{
			assertEquals("Dragon Large " + w[0], List.of(w[1], 17, 22, 6, 17, 4, w[2], 9),
				sizes(BarSkin.build(BarThemes.DRAGON, 0x2F6BFF, w[0], 5, BarSize.LARGE)));
		}
	}

	@Test
	public void aThemePaintsItsOwnPixels()
	{
		final BarSkin rune = skin(BarThemes.RUNESTONE, BarSize.MEDIUM);
		assertPixel("Runestone frame", 0xFF1A1612, rune.frame, 5, 3);
		assertPixel("Runestone frame", 0xFF120F0B, rune.frame, 20, 0);
		assertPixel("Runestone frame", 0xFF080604, rune.frame, 2, 2);
		assertPixel("Runestone frameKill", 0xFFAAD2FF, rune.frameKill, 20, 0);
		assertPixel("Runestone health", 0xFFC8F79A, rune.health, 0, 0);
		assertPixel("Runestone health", 0xFF124A0E, rune.health, 0, 6);
		assertPixel("Runestone health", 0xFF124A0E, rune.health, 35, 6);
		assertPixel("Runestone chip", 0xFFC3D2E9, rune.chip, 0, 0);
		assertPixel("Runestone chip", 0xFF0E297F, rune.chip, 35, 6);
		assertPixel("Runestone trail", 0xFFEFF6FF, rune.trail, 0, 0);
		assertPixel("Runestone trail", 0xFFA3AED0, rune.trail, 0, 6);

		final BarSkin dragon = skin(BarThemes.DRAGON, BarSize.MEDIUM);
		assertPixel("Dragon health", 0xFFFFE99B, dragon.health, 0, 0);
		assertPixel("Dragon health", 0xFF8D422A, dragon.health, 0, 6);
		assertPixel("Dragon health", 0xFFCCB27A, dragon.health, 35, 0);
		assertPixel("Dragon health", 0xFF6A0E08, dragon.health, 35, 6);
		assertPixel("Dragon frame", 0xFF0A0101, dragon.frame, 25, 0);
		assertPixel("Dragon frame", 0xFF060101, dragon.frame, 7, 2);

		final BarSkin neon = skin(BarThemes.NEON_SYNTH, BarSize.MEDIUM);
		assertPixel("Neon Synth health", 0xFFFFDCF8, neon.health, 0, 0);
		assertPixel("Neon Synth health", 0xFFE6D8FF, neon.health, 35, 0);
		assertPixel("Neon Synth health", 0xFF780E64, neon.health, 0, 6);
		assertPixel("Neon Synth health", 0xFF300E78, neon.health, 35, 6);
		assertPixel("Neon Synth chip", 0xFFD2E9E9, neon.chip, 0, 0);
		assertPixel("Neon Synth frame", 0xFFFF4FD8, neon.frame, 23, 0);
		assertPixel("Neon Synth frame", 0xFF0C0518, neon.frame, 8, 2);
		assertPixel("Neon Synth frame", 0xFF04020A, neon.frame, 5, 1);

		final BarSkin candy = skin(BarThemes.CANDY_PINK, BarSize.MEDIUM);
		assertPixel("Candy Pink health", 0xFFFFF2FB, candy.health, 0, 0);
		assertPixel("Candy Pink health", 0xFF8A1466, candy.health, 0, 6);
		assertPixel("Candy Pink health", 0xFF99337A, candy.health, 35, 6);
		assertPixel("Candy Pink chip", 0xFFD2DFE9, candy.chip, 0, 0);
		assertPixel("Candy Pink chip", 0xFF11378F, candy.chip, 0, 6);
		assertPixel("Candy Pink trail", 0xFFA5B4D7, candy.trail, 0, 6);

		final BarSkin minimal = skin(BarThemes.MINIMAL, BarSize.MEDIUM);
		assertPixel("Minimal frame", 0xFF24272F, minimal.frame, 3, 1);
		assertPixel("Minimal health", 0xFFFFFFFF, minimal.health, 0, 0);
		assertPixel("Minimal health", 0xFFBAC2D2, minimal.health, 0, 6);
		assertNull(minimal.lead);
		assertNull(minimal.tipFill);
		assertNull(minimal.tipChip);

		assertRaw("lead", pre(0x36FFFFFF), rune.lead, 0, 0);
		assertRaw("lead", pre(0x99FFFFFF), rune.lead, 1, 0);
		final int[] fill = {0x802FA51F, 0x402FA51F, 0x1A2FA51F};
		final int[] chip = {0x802F6BFF, 0x402F6BFF, 0x1A2F6BFF};
		for (int k = 0; k < 3; k++)
		{
			assertRaw("tipFill", pre(fill[k]), rune.tipFill, k, 0);
			assertRaw("tipChip", pre(chip[k]), rune.tipChip, k, 0);
		}
		assertRaw("chipDark", 0x66000000, rune.chipDark, 0, 0);
		assertRaw("mark", 0xFFFFE9A8, rune.mark, 0, 0);
		assertRaw("mark", 0x73000000, rune.mark, 1, 0);
		assertRaw("Minimal mark", 0xFFFF5A5A, minimal.mark, 0, 0);
		assertRaw("Minimal mark", 0x73000000, minimal.mark, 1, 0);

		final BarSkin game = skin(BarThemes.GAME, BarSize.MEDIUM);
		assertEquals(1, game.mark.getWidth());
		assertEvery(game.mark, 0xFFFFFFFF);
		assertNull(game.chipDark);
		assertNull(game.lead);
		assertNull(game.over);
		assertNull(game.under);
	}

	@Test
	public void theFrameIsHardPixelsAndTheStripsAreRectangles()
	{
		for (BarTheme theme : TEN)
		{
			for (BarSize size : BarSize.values())
			{
				final BarSkin skin = skin(theme, size);
				final String at = theme.name + " " + size;
				for (BufferedImage image : new BufferedImage[]{skin.frame, skin.frameKill})
				{
					for (int y = 0; y < image.getHeight(); y++)
					{
						for (int x = 0; x < image.getWidth(); x++)
						{
							final int a = alpha(image, x, y);
							assertTrue(at + " (" + x + ", " + y + ") alpha " + a, a == 0 || a == 255);
						}
					}
				}
				for (BufferedImage strip : new BufferedImage[]{skin.health, skin.chip, skin.unsure, skin.trail, skin.white})
				{
					assertEquals(at, List.of(skin.inner, skin.innerHeight), List.of(strip.getWidth(), strip.getHeight()));
					for (int y = 0; y < strip.getHeight(); y++)
					{
						for (int x = 0; x < strip.getWidth(); x++)
						{
							assertEquals(at + " (" + x + ", " + y + ")", 255, alpha(strip, x, y));
						}
					}
				}
			}
		}
		final BarSkin candy = skin(BarThemes.CANDY_PINK, BarSize.GAME);
		assertEquals("clear", 0, alpha(candy.frame, 0, 0));
		assertPixel("Candy Pink frame", 0xFFFF8ADF, candy.frame, 1, 0);
		assertPixel("Candy Pink frame", 0xFFFF8ADF, candy.frame, 0, 1);
		assertPixel("Candy Pink frame", 0xFFFF8ADF, candy.frame, 16, 6);
		assertPixel("Candy Pink frame", 0xFF2C0A24, candy.frame, 1, 1);
	}

	@Test
	public void theLightIsAGlowOrAShadow()
	{
		for (BarTheme theme : TEN)
		{
			for (BarSize size : BarSize.values())
			{
				final BarSkin skin = skin(theme, size);
				final String at = theme.name + " " + size;
				for (BufferedImage light : new BufferedImage[]{skin.under, skin.underKill})
				{
					final int w = skin.width + 16;
					final int h = skin.height + 16;
					assertEquals(at, List.of(w, h), List.of(light.getWidth(), light.getHeight()));
					for (int x = 0; x < w; x++)
					{
						assertEquals(at + " top " + x, 0, raw(light, x, 0));
						assertEquals(at + " bottom " + x, 0, raw(light, x, h - 1));
					}
					for (int y = 0; y < h; y++)
					{
						assertEquals(at + " left " + y, 0, raw(light, 0, y));
						assertEquals(at + " right " + y, 0, raw(light, w - 1, y));
					}
				}
			}
		}
		final BarSkin candy = skin(BarThemes.CANDY_PINK, BarSize.GAME);
		final int[] xs = {7, 5, 2};
		final int[] under = {157, 37, 3};
		final int[] kill = {164, 39, 3};
		for (int i = 0; i < 3; i++)
		{
			assertEquals("under x " + xs[i], under[i], alpha(candy.under, xs[i], 11));
			assertEquals("underKill x " + xs[i], kill[i], alpha(candy.underKill, xs[i], 11));
		}
		final BarSkin rune = skin(BarThemes.RUNESTONE, BarSize.MEDIUM);
		assertRaw("Runestone under", 0x5B000000, rune.under, 10, 8);
		for (int y = 0; y < rune.under.getHeight(); y++)
		{
			for (int x = 0; x < rune.under.getWidth(); x++)
			{
				assertEquals("a shadow is black (" + x + ", " + y + ")", 0, raw(rune.under, x, y) & 0xFFFFFF);
			}
		}
		assertRaw("Runestone underKill", 0xFF5AA0FF, rune.underKill, 10, 8);
		assertRaw("Dragon under", pre(0xA3BF4316), skin(BarThemes.DRAGON, BarSize.MEDIUM).under, 15, 8);
		final BarSkin game = skin(BarThemes.GAME, BarSize.GAME);
		assertNull(game.under);
		assertNull(game.underKill);
		assertEquals(0, game.pad);
	}

	/** Candy Pink at Game size, its frame's corner at (20, 15) on 80 x 40 of {@link #GROUND_7}: health 7, chip 7. */
	private static BufferedImage glowing(boolean kill, float beat)
	{
		final BufferedImage image = canvas(80, 40, GROUND_7);
		final Graphics2D g = image.createGraphics();
		final BarFrame f = layers(7, 7, 0, 0f, 0f, beat, 1f);
		f.kill = kill;
		BarPaint.draw(g, skin(BarThemes.CANDY_PINK, BarSize.GAME), 20, 15, f);
		g.dispose();
		return image;
	}

	@Test
	public void aKillShotSwapsTheFrameAndTheGlow()
	{
		final BufferedImage high = glowing(true, 1f);
		final BufferedImage low = glowing(true, 0f);
		final BufferedImage plain = glowing(false, 1f);
		final int out = plain.getRGB(18, 18);
		final int lit = high.getRGB(18, 18);
		assertTrue("a kill: bluer " + hex(lit) + " than " + hex(out), blue(lit) > blue(out) && red(lit) < red(out));
		final int dim = low.getRGB(18, 18);
		for (int shift = 0; shift <= 16; shift += 8)
		{
			final int ground = (GROUND_7 >> shift) & 0xFF;
			final double full = ((lit >> shift) & 0xFF) - ground;
			final double part = ((dim >> shift) & 0xFF) - ground;
			assertEquals("beat 0 at 0.55 of beat 1, shift " + shift, 0.55 * full, part, 4);
		}
		assertTrue("not a kill: the glow is pink " + hex(out),
			red(out) - red(GROUND_7) > blue(out) - blue(GROUND_7));
		final BarSkin candy = skin(BarThemes.CANDY_PINK, BarSize.GAME);
		for (BufferedImage image : new BufferedImage[]{high, low})
		{
			assertPixel("the kill frame", 0xFFAAD2FF, image, 36, 15);
			for (int r = 0; r <= 4; r++)
			{
				for (int c = 0; c <= 5; c++)
				{
					assertPixel("no white beat with a theme", candy.chip.getRGB(c, r), image, 21 + c, 16 + r);
				}
			}
		}
		final BarFrame f = layers(7, 7, 0, 0f, 0f, 1f, 1f);
		f.kill = true;
		assertNearBar(painted(BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME), f), GROUND_7, 5,
			new int[]{10, 16, rgb(99, 144, 255)}, new int[]{17, 39, rgb(255, 64, 64)});
	}

	private static CustomHealthbarsConfig theming(BarThemeChoice choice)
	{
		return new CustomHealthbarsConfig()
		{
			@Override
			public BarThemeChoice barTheme()
			{
				return choice;
			}
		};
	}

	private static BarOverlay overlay(BarThemeChoice choice)
	{
		return new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), theming(choice));
	}

	/** The 200 x 100 frame of {@code 0xFF202020} holding the game's bar at (86, 47), {@code green} of 30 green. */
	private static BufferedImage withGamesBar(int green)
	{
		final BufferedImage image = canvas(200, 100, 0xFF202020);
		bar(pixelsOf(image), 200, 86, 47, 30, green, 5, 0xFF000000);
		return image;
	}

	private static void assertNoGameColour(BufferedImage image)
	{
		for (int p : pixelsOf(image))
		{
			final int rgb = p & 0xFFFFFF;
			assertTrue("a game bar pixel " + hex(p), rgb != 0x00FF00 && rgb != 0xFF0000);
		}
	}

	@Test
	public void aThemeCoversTheGamesBarWheneverItShows()
	{
		final int ground = 0xFF202020;
		BufferedImage image = withGamesBar(22);
		draw(overlay(BarThemeChoice.CANDY_PINK), image, new BarSpot(null, state(100, of(100, 73, 0, 0, 0, false))), 22,
			30, 100, 50, 1000, false);
		assertNoGameColour(image);
		assertTrue("our corner", image.getRGB(85, 46) != ground);

		image = withGamesBar(22);
		final int[] before = pixelsOf(image).clone();
		draw(overlay(BarThemeChoice.GAME), image, new BarSpot(null, state(100, of(100, 73, 0, 0, 0, false))), 22, 30,
			100, 50, 1000, false);
		assertTrue("the Game theme adds nothing", java.util.Arrays.equals(before, pixelsOf(image)));

		image = canvas(200, 100, ground);
		draw(overlay(BarThemeChoice.CANDY_PINK), image, new BarSpot(null, state(100, of(100, 73, 0, 0, 0, false))), -1,
			-1, 100, 50, 1000, false);
		assertTrue("no game bar, nothing to say", java.util.Arrays.stream(pixelsOf(image)).allMatch(p -> p == ground));
	}

	@Test
	public void anUnknownMaxGetsABarFromTheRatio()
	{
		BufferedImage image = withGamesBar(21);
		draw(overlay(BarThemeChoice.CANDY_PINK), image, new BarSpot(null, state(100, null)), 21, 30, 100, 50, 1000,
			false);
		final BarSkin candy = skin(BarThemes.CANDY_PINK, BarSize.GAME);
		for (int r = 0; r <= 4; r++)
		{
			for (int c = 0; c <= 19; c++)
			{
				assertPixel("health", candy.health.getRGB(c, r), image, 86 + c, 47 + r);
			}
			for (int c = 22; c <= 29; c++)
			{
				assertPixel("trough", 0xFF2C0A24, image, 86 + c, 47 + r);
			}
		}
		assertNoGameColour(image);

		image = withGamesBar(21);
		final int[] before = pixelsOf(image).clone();
		draw(overlay(BarThemeChoice.GAME), image, new BarSpot(null, state(100, null)), 21, 30, 100, 50, 1000, false);
		assertTrue("the Game theme draws no ratio-only bar", java.util.Arrays.equals(before, pixelsOf(image)));
	}

	/**
	 * The lead's test after lot T1's break-it (two swaps no test saw): at Medium a theme's frame image reaches further
	 * left of the game's bar than its bar rectangle does (Dragon: {@code left} 10, {@code inX} 7), so the frame's
	 * place and a label's place each have their own offset. At Game size the two are equal and a swap shows nowhere.
	 */
	@Test
	public void aLargerThemeSitsWhereItsFrameAndItsBarSay()
	{
		final CustomHealthbarsConfig config = new CustomHealthbarsConfig()
		{
			@Override
			public BarThemeChoice barTheme()
			{
				return BarThemeChoice.DRAGON;
			}

			@Override
			public BarSize barSize()
			{
				return BarSize.MEDIUM;
			}
		};
		final BarOverlay overlay = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), config);
		final BarSkin dragon = skin(BarThemes.DRAGON, BarSize.MEDIUM);
		assertEquals(List.of(10, 3, 7, 2, 36), List.of(dragon.left, dragon.top, dragon.inX, dragon.inY, dragon.inner));

		// the frame: the game's bar at (86, 47), so the frame image's corner at (76, 44) and the bar's rectangle at
		// (83, 46); ratio 21 of 30 on 36 columns is 25 of health, the lit edge on column 24, the tip on 25
		BufferedImage image = withGamesBar(21);
		draw(overlay, image, new BarSpot(null, state(100, null)), 21, 30, 100, 50, 1000, false);
		for (int r = 0; r < 7; r++)
		{
			for (int c = 0; c <= 23; c++)
			{
				assertPixel("health " + c + ", " + r, dragon.health.getRGB(c, r), image, 83 + c, 46 + r);
			}
			for (int c = 26; c <= 35; c++)
			{
				assertPixel("trough " + c + ", " + r, r == 0 ? 0xFF060101 : 0xFF160303, image, 83 + c, 46 + r);
			}
		}
		assertNoGameColour(image);
	}

	@Test
	public void theSkinCacheFollowsThemeSizeAndColour()
	{
		final BarSkins skins = new BarSkins();
		final BarSkin first = skins.get(BarThemes.DRAGON, 0x2F6BFF, 30, 5, BarSize.GAME);
		assertSame(first, skins.get(BarThemes.DRAGON, 0x2F6BFF, 30, 5, BarSize.GAME));
		assertNotSame(first, skins.get(BarThemes.FROST, 0x2F6BFF, 30, 5, BarSize.GAME));
		assertNotSame(first, skins.get(BarThemes.DRAGON, 0xFF0000, 30, 5, BarSize.GAME));
		assertNotSame(first, skins.get(BarThemes.DRAGON, 0x2F6BFF, 40, 5, BarSize.GAME));
		assertNotSame(first, skins.get(BarThemes.DRAGON, 0x2F6BFF, 30, 5, BarSize.MEDIUM));
		skins.clear();
		assertNotSame(first, skins.get(BarThemes.DRAGON, 0x2F6BFF, 30, 5, BarSize.GAME));

		final BarSkins bounded = new BarSkins();
		final BarSkin a = bounded.get(BarThemes.RUNESTONE, 0x2F6BFF, 30, 5, BarSize.GAME);
		for (int width = 31; width <= 78; width++)
		{
			bounded.get(BarThemes.RUNESTONE, 0x2F6BFF, width, 5, BarSize.GAME);
		}
		assertNotSame("48 more forget it", a, bounded.get(BarThemes.RUNESTONE, 0x2F6BFF, 30, 5, BarSize.GAME));
	}

	@Test
	public void theCellsArePaintedOverTheFill()
	{
		final BarSkin rune = skin(BarThemes.RUNESTONE, BarSize.MEDIUM);
		assertNotNull(rune.over);
		for (int x : new int[]{9, 18, 27})
		{
			assertRaw("a cell's mark", pre(0x731A1612), rune.over, x, 3);
		}
		assertRaw("no mark", 0, rune.over, 10, 3);
		final BufferedImage image = canvas(60, 20, GROUND_7);
		final Graphics2D g = image.createGraphics();
		BarPaint.draw(g, rune, 10, 5, layers(36, 0, 0, 0f, 0f, -1f, 1f));
		g.dispose();
		assertWithin("(21, 10)", 0xFF266519, image.getRGB(21, 10), 2);
		assertPixel("the fill", 0xFF2FA51F, image, 20, 10);
		assertPixel("the fill", 0xFF2FA51F, image, 22, 10);
		assertNull(skin(BarThemes.DRAGON, BarSize.MEDIUM).over);
		// the lead, after lot T1's read: no cells on a bar narrower than two columns a cell (they would crowd the fill)
		assertNull(BarSkin.build(BarThemes.RUNESTONE, 0x2F6BFF, 3, 5, BarSize.GAME).over);
		assertNotNull(BarSkin.build(BarThemes.RUNESTONE, 0x2F6BFF, 8, 5, BarSize.GAME).over);
	}

	@Test
	public void theGameThemeStaysQuietWithoutValues()
	{
		assertFalse(overlay(BarThemeChoice.GAME).awake(new BarSpot(null, state(100, null)), 30, 21, 1000, false));
		assertTrue(overlay(BarThemeChoice.DRAGON).awake(new BarSpot(null, state(100, null)), 30, 21, 1000, false));
	}

	private static BufferedImage twoGameBars()
	{
		final BufferedImage image = canvas(200, 100, 0xFF202020);
		bar(pixelsOf(image), 200, 86, 47, 30, 22, 5, 0xFF000000);
		bar(pixelsOf(image), 200, 86, 55, 30, 22, 5, 0xFF000000);
		return image;
	}

	@Test
	public void aGlowNeverHidesTheNextMonstersBar()
	{
		final BarOverlay overlay = overlay(BarThemeChoice.CANDY_PINK);
		BufferedImage image = twoGameBars();
		final BarSpot a = new BarSpot(null, state(100, of(100, 73, 0, 0, 0, false)));
		final BarSpot b = new BarSpot(null, state(100, of(100, 73, 0, 0, 0, false)));
		overlay.place(pixelsOf(image), 200, 100, a, 22, 30, 100, 50, 1000, false);
		overlay.place(pixelsOf(image), 200, 100, b, 22, 30, 100, 58, 1000, false);
		Graphics2D g = image.createGraphics();
		overlay.paint(g, a);
		overlay.paint(g, b);
		g.dispose();
		assertTrue(a.found);
		assertTrue(b.found);
		assertNoGameColour(image);

		// why the order matters: once A is painted, B's game bar is tinted and is no longer found
		image = twoGameBars();
		final BarSpot c = new BarSpot(null, state(100, of(100, 73, 0, 0, 0, false)));
		overlay.place(pixelsOf(image), 200, 100, c, 22, 30, 100, 50, 1000, false);
		g = image.createGraphics();
		overlay.paint(g, c);
		g.dispose();
		assertFalse("B's bar tinted by A's glow", BarFind.near(pixelsOf(image), 200, 100, BarPlace.left(100, 30),
			BarPlace.top(58), 30, new int[3]));
	}

	/**
	 * Runestone Large (inner 46, cells at 11, 23, 34), its frame's corner at (10, 4) on 80 x 24 of {@link #GROUND_7};
	 * the bar's columns on its row 4, each at (12 + c, 10), checked within 2: {@code want} as (column, colour).
	 */
	private static void assertColumns(String at, BarFrame f, int[][] want)
	{
		final BufferedImage image = canvas(80, 24, GROUND_7);
		final Graphics2D g = image.createGraphics();
		BarPaint.draw(g, skin(BarThemes.RUNESTONE, BarSize.LARGE), 10, 4, f);
		g.dispose();
		for (int[] w : want)
		{
			assertWithin(at + " column " + w[0], w[1], image.getRGB(12 + w[0], 10), 2);
		}
	}

	@Test
	public void theLitEdgeTheDarkColumnAndTheColumnMarkLandOnTheirColumns()
	{
		final BarFrame marked = layers(26, 6, 0, 0f, 0f, -1f, 1f);
		marked.lines = 1;
		marked.lineAt[0] = 8;
		assertColumns("a chip and a column mark", marked, new int[][]{{7, 0xFF2FA51F}, {8, 0xFFFFE9A8}, {9, 0xFF1A5B11},
			{10, 0xFF2FA51F}, {19, 0xFF2FA51F}, {20, 0xFF1A3B8E}, {21, 0xFF2C64EF}, {24, 0xFF5986F6}, {25, 0xFFABC2FB},
			{26, 0xFF254189}, {27, 0xFF1F2B4D}, {28, 0xFF1C1F2A}, {29, 0xFF1A1612}});
		assertColumns("a trail", layers(26, 0, 5, 0f, 0f, -1f, 1f), new int[][]{{24, 0xFF5BB84E}, {25, 0xFFACDBA5},
			{26, 0xFF6FB68F}, {27, 0xFF90BEC7}, {28, 0xFFA3C4E8}, {29, 0xFFB0C7FF}, {30, 0xFFB0C7FF}, {31, 0xFF1A1612}});
		assertColumns("no health", layers(0, 0, 0, 0f, 0f, -1f, 1f), new int[][]{{0, 0xFF1A1612}, {1, 0xFF1A1612},
			{2, 0xFF1A1612}, {3, 0xFF1A1612}, {4, 0xFF1A1612}, {43, 0xFF1A1612}, {44, 0xFF1A1612}, {45, 0xFF1A1612}});
		assertColumns("one column", layers(1, 0, 0, 0f, 0f, -1f, 1f), new int[][]{{0, 0xFFACDBA5}, {1, 0xFF255E19},
			{2, 0xFF1F3A15}, {3, 0xFF1C2513}, {4, 0xFF1A1612}});
		assertColumns("full", layers(46, 0, 0, 0f, 0f, -1f, 1f), new int[][]{{43, 0xFF2FA51F}, {44, 0xFF5BB84E},
			{45, 0xFFACDBA5}});
	}

	@Test
	public void theChipIsTheThemesOwnOrFromTheMarkerColour()
	{
		final BarSkin red = BarSkin.build(BarThemes.RUNESTONE, 0xFF0000, 30, 5, BarSize.MEDIUM);
		assertPixel("chip", 0xFFE9AEAE, red.chip, 0, 0);
		assertPixel("chip", 0xFF610000, red.chip, 0, 6);
		assertPixel("chip", 0xFF640000, red.chip, 35, 6);
		assertPixel("trail", 0xFFFFE7E7, red.trail, 0, 0);
		assertPixel("trail", 0xFFC59E9E, red.trail, 0, 6);
		assertPixel("unsure", 0xFFFFBFBF, red.unsure, 0, 0);
		final int[] tip = {0x80FF0000, 0x40FF0000, 0x1AFF0000};
		for (int k = 0; k < 3; k++)
		{
			assertRaw("tipChip", pre(tip[k]), red.tipChip, k, 0);
		}
		final BarSkin blue = skin(BarThemes.RUNESTONE, BarSize.MEDIUM);
		for (BufferedImage[] pair : new BufferedImage[][]{{red.health, blue.health}, {red.frame, blue.frame}})
		{
			assertEquals(pair[1].getWidth(), pair[0].getWidth());
			assertEquals(pair[1].getHeight(), pair[0].getHeight());
			for (int y = 0; y < pair[0].getHeight(); y++)
			{
				for (int x = 0; x < pair[0].getWidth(); x++)
				{
					assertEquals("(" + x + ", " + y + ")", hex(pair[1].getRGB(x, y)), hex(pair[0].getRGB(x, y)));
				}
			}
		}
		final BarSkin candy = BarSkin.build(BarThemes.CANDY_PINK, 0xFF0000, 30, 5, BarSize.MEDIUM);
		assertPixel("Candy Pink chip", 0xFFD2DFE9, candy.chip, 0, 0);
		assertPixel("Candy Pink chip", 0xFF11378F, candy.chip, 0, 6);
		assertPixel("Candy Pink trail", 0xFFA5B4D7, candy.trail, 0, 6);
		assertEvery(BarSkin.build(BarThemes.GAME, 0xFF0000, 30, 5, BarSize.GAME).chip, 0xFFFF0000);
	}

	@Test
	public void aMedallionNeverHidesTheFirstPixelOfHealth()
	{
		final BarSkin dragon = skin(BarThemes.DRAGON, BarSize.LARGE);
		assertPixel("Dragon frame", 0xFF2A1A02, dragon.frame, 16, 8);
		assertPixel("Dragon frame", 0xFF6E4608, dragon.frame, 15, 8);
		final BufferedImage image = canvas(100, 30, GROUND_7);
		final Graphics2D g = image.createGraphics();
		BarPaint.draw(g, dragon, 10, 4, layers(1, 0, 0, 0f, 0f, -1f, 1f));
		g.dispose();
		assertWithin("(27, 12)", 0xFFFBCAB2, image.getRGB(27, 12), 2);
		assertWithin("(28, 12)", 0xFF83290F, image.getRGB(28, 12), 2);
		assertWithin("(29, 12)", 0xFF4D1609, image.getRGB(29, 12), 2);
		assertWithin("(30, 12)", 0xFF2C0B05, image.getRGB(30, 12), 2);
		assertWithin("(32, 12)", 0xFF160303, image.getRGB(32, 12), 2);
		final BarTheme[] medals = {BarThemes.DRAGON, BarThemes.CROSSHAIR, BarThemes.CANDY_PINK, BarThemes.FROST,
			BarThemes.GRIM_IRON, BarThemes.ROYAL};
		for (BarTheme theme : medals)
		{
			final boolean pointed = theme == BarThemes.DRAGON || theme == BarThemes.ROYAL;
			for (int gameWidth : new int[]{30, 60})
			{
				final BarSkin skin = BarSkin.build(theme, 0x2F6BFF, gameWidth, 5, BarSize.LARGE);
				final String at = theme.name + " " + gameWidth;
				assertEquals(at, 17, skin.inX);
				assertEquals(at, (pointed ? 13 : 10) + gameWidth, skin.inner);
				for (int y = skin.inY; y < skin.inY + skin.innerHeight; y++)
				{
					for (int x = skin.inX; x < skin.inX + skin.inner; x++)
					{
						final int want = y == skin.inY ? theme.trough[1] : theme.trough[0];
						assertPixel(at, 0xFF000000 | want, skin.frame, x, y);
					}
				}
			}
		}
	}

	@Test
	public void theArtRules()
	{
		assertEquals(128, BarArt.mixc(0, 255, 1, 2));
		assertEquals(128, BarArt.mixc(255, 0, 1, 2));
		assertEquals(10, BarArt.mixc(10, 20, 0, 5));
		assertEquals(20, BarArt.mixc(10, 20, 5, 5));
		assertEquals(20, BarArt.mixc(10, 20, 9, 5));
		assertEquals(167, BarArt.mixc(200, 100, 1, 3));
		assertEquals(28115, BarArt.hash16(0, 0, 1));
		assertEquals(17120, BarArt.hash16(5, 7, 11));
		assertEquals(7921, BarArt.hash16(123, 456, 9));
		assertEquals(19413, BarArt.hash16(-3, -2, 5));
		assertEquals(38681, BarArt.hash16(40, 0, 16));
		assertEquals(BarArt.hash16(0, 0, 5) * 4096 / 65535, BarArt.noise12(0, 0, 5, 5));
		final int[][] kernels = {BarArt.K26, BarArt.K104, BarArt.K15, BarArt.K12};
		final int[][] want = {{628, 584, 468, 323, 193, 99, 44, 17, 6}, {1570, 990, 247, 25, 1},
			{1092, 872, 448, 147, 31, 4}, {1362, 962, 340, 60, 5}};
		for (int k = 0; k < kernels.length; k++)
		{
			assertTrue("kernel " + k, java.util.Arrays.equals(want[k], kernels[k]));
			int sum = kernels[k][0];
			for (int i = 1; i < kernels[k].length; i++)
			{
				sum += 2 * kernels[k][i];
			}
			assertEquals("kernel " + k, 4096, sum);
		}
		assertTrue(java.util.Arrays.equals(new int[]{0xFFBFBF, 0xFF5959, 0xFF0000, 0xA60000, 0x660000},
			BarArt.rampFrom(0xFF0000)));
		assertTrue(java.util.Arrays.equals(new int[]{0xCBDAFF, 0x789FFF, 0x2F6BFF, 0x1F46A6, 0x132B66},
			BarArt.rampFrom(0x2F6BFF)));
	}

	/** A theme's data, as Dragon's. */
	private static BarTheme.Spec spec()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Test";
		s.sil = "point";
		s.ext = 15;
		s.plate = new int[]{0x8A1812, 0x420907, 0xD2402E, 0x1E0403, 0x0A0101};
		s.medalArt = "flame";
		s.medalRing = new int[]{0xFFE38A, 0xB07A12, 0xFFF6C8, 0x6E4608, 0x2A1A02};
		s.medalDisc = 0x1C0504;
		s.medalIcon = 0xFFA63A;
		s.trough = new int[]{0x160303, 0x060101};
		s.fill = new int[]{0xFFE9A0, 0xFFA234, 0xF04E1A, 0xB8200E, 0x6A0E08};
		s.tex = "molten";
		s.glow = 0xFF5A1E;
		s.glowS = 45;
		s.sline = 0x2A0605;
		s.sbl = 2;
		s.splate = new int[]{0xB82A1C, 0x5E0E0A, 0xF0604A, 0x2A0605, 0x0A0101};
		return s;
	}

	@Test
	public void aThemeIsComparedByValue()
	{
		final BarTheme a = new BarTheme(spec());
		final BarTheme b = new BarTheme(spec());
		assertNotSame(a, b);
		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
		for (int k = 0; k < 5; k++)
		{
			final BarTheme.Spec s = spec();
			if (k == 0)
			{
				s.fill[2] = 0xF04E1B;
			}
			else if (k == 1)
			{
				s.glow = 0xFF5A1F;
			}
			else if (k == 2)
			{
				s.medalArt = "star";
			}
			else if (k == 3)
			{
				s.sbl = 1;
			}
			else
			{
				s.tex = "veins";
			}
			assertFalse("change " + k, a.equals(new BarTheme(s)));
		}
		final BarSkins skins = new BarSkins();
		assertSame(skins.get(a, 0x2F6BFF, 30, 5, BarSize.MEDIUM), skins.get(b, 0x2F6BFF, 30, 5, BarSize.MEDIUM));
	}

	@Test
	public void theRatioAloneInPixels()
	{
		final int[][] cases = {
			{30, 30, 30, 30}, {21, 30, 30, 21}, {1, 30, 30, 1}, {0, 30, 30, 0}, {21, 30, 34, 23}, {1, 160, 30, 1},
			{-1, -1, 30, 0}, {31, 30, 30, 30},
		};
		for (int[] c : cases)
		{
			assertEquals("fromRatio(" + c[0] + ", " + c[1] + ", " + c[2] + ")", c[3],
				BarPixels.fromRatio(c[0], c[1], c[2]));
		}
	}

	// ---------------------------------------------------------------- lot 5: the unsure part, hatched

	@Test
	public void theUnsurePartInPixels()
	{
		// max, hp, sure, unsure, health, chip, unsure px (width 30)
		final int[][] cases = {
			{100, 72, 27, 4, 21, 7, 2}, {100, 72, 0, 40, 21, 0, 11}, {100, 72, 10, 62, 21, 3, 18},
			{100, 72, 1, 1, 21, 1, 1}, {100, 2, 1, 1, 1, 1, 0}, {100, 72, 27, 0, 21, 7, 0}, {5, 5, 0, 5, 30, 0, 30},
		};
		for (int[] c : cases)
		{
			final BarValues v = BarValues.of(c[0], c[1], c[2], c[2] + c[3], 0, false);
			assertEquals(v.toString(), List.of(c[4], c[5], c[6]),
				List.of(BarPixels.health(v, 30), BarPixels.chip(v, 30), BarPixels.unsure(v, 30)));
		}
	}

	@Test
	public void threeSectionsNeverOverlapOrOverflow()
	{
		final int[] widths = {30, 34, 46, 160};
		final int[] maxes = {1, 2, 3, 5, 10, 29, 30, 31, 60, 100, 150, 255, 1000, 2500};
		for (int width : widths)
		{
			for (int max : maxes)
			{
				final int step = Math.max(1, max / 23);
				for (int hp = 0; hp <= max; hp += step)
				{
					for (int sure = 0; sure <= hp; sure += step)
					{
						for (int unsure = 0; unsure <= hp - sure; unsure += step)
						{
							final BarValues v = BarValues.of(max, hp, sure, sure + unsure, 0, false);
							final int health = BarPixels.health(v, width);
							final int chip = BarPixels.chip(v, width);
							final int maybe = BarPixels.unsure(v, width);
							final String at = v + " w" + width;
							assertTrue(at, 0 <= maybe && chip + maybe <= health && health <= width);
							if (health - chip > 0 && unsure > 0)
							{
								assertTrue(at, maybe >= 1);
							}
						}
					}
				}
			}
		}
	}

	@Test
	public void theUnsureStripIsHatched()
	{
		final BarSkin game = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		assertEquals(30, game.unsure.getWidth());
		assertEquals(5, game.unsure.getHeight());
		for (int[] p : new int[][]{{0, 0}, {1, 0}, {0, 1}, {3, 1}, {4, 0}})
		{
			assertEquals("(" + p[0] + ", " + p[1] + ")", hex(BLUE), hex(game.unsure.getRGB(p[0], p[1])));
		}
		for (int[] p : new int[][]{{2, 0}, {3, 0}, {1, 1}, {2, 1}})
		{
			assertEquals("(" + p[0] + ", " + p[1] + ")", hex(GREEN), hex(game.unsure.getRGB(p[0], p[1])));
		}
		final BarSkin candy = BarSkin.build(BarThemes.CANDY_PINK, 0x2F6BFF, 30, 5, BarSize.MEDIUM);
		assertEquals(36, candy.unsure.getWidth());
		assertEquals(7, candy.unsure.getHeight());
		assertEquals(hex(0xFFE6F4FF), hex(candy.unsure.getRGB(0, 0)));
		assertEquals(hex(0xFF123A96), hex(candy.unsure.getRGB(35, 6)));
		assertEquals(hex(candy.health.getRGB(35, 0)), hex(candy.unsure.getRGB(35, 0)));
		assertEquals(hex(candy.health.getRGB(0, 6)), hex(candy.unsure.getRGB(0, 6)));
		assertEquals(hex(0xFF8A1466), hex(candy.health.getRGB(0, 6)));
	}

	@Test
	public void theUnsurePartIsPaintedBetweenHealthAndChip()
	{
		final BarSkin skin = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		for (float shine : new float[]{0f, 1f})
		{
			final BarFrame f = layers(21, 6, 0, shine, 0f, -1f, 1f);
			f.unsure = 2;
			final BufferedImage image = painted(skin, f);
			final int[] at23 = {BLUE, GREEN, GREEN, BLUE, BLUE};
			final int[] at24 = {GREEN, GREEN, BLUE, BLUE, GREEN};
			for (int y = 5; y < 10; y++)
			{
				for (int x = 10; x < 40; x++)
				{
					int expected = x <= 22 ? GREEN : x == 23 ? at23[y - 5] : x == 24 ? at24[y - 5] : x <= 30 ? BLUE : RED;
					if (shine == 1f && x >= 23 && x <= 30)
					{
						expected = 0xFFFFFFFF;
					}
					assertEquals("shine " + shine + " (" + x + ", " + y + ")", hex(expected), hex(image.getRGB(x, y)));
				}
			}
		}
	}

	@Test
	public void aBarHatchedFromEndToEndIsNoKill()
	{
		final BarOverlay overlay = overlay(BarThemeChoice.GAME);
		final BarSpot spot = new BarSpot(null, state(100, BarValues.of(100, 72, 0, 0, 100, false)));
		final int ground = 0xFF202020;
		final BufferedImage image = canvas(200, 100, ground);
		draw(overlay, image, spot, -1, -1, 100, 50, 1000, true);
		for (int y = 48; y < 53; y++)
		{
			for (int c = 0; c < 30; c++)
			{
				final int expected = c > 20 ? RED : ((c + y - 48) / 2) % 2 == 0 ? BLUE : GREEN;
				assertEquals("column " + c + " row " + (y - 48), hex(expected), hex(image.getRGB(85 + c, y)));
			}
		}
		assertFalse(spot.frame.kill);
		assertEquals(-1f, spot.frame.beat, 0f);
	}

	// ---------------------------------------------------------------- lot 6: the HP number

	private static BarOverlay numbering(BarNumber[] mode)
	{
		return new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), new CustomHealthbarsConfig()
		{
			@Override
			public BarNumber barNumber()
			{
				return mode[0];
			}
		});
	}

	/** How many pixels of the box {@code [x0, x1) x [y0, y1)} are exactly this colour. */
	private static int count(BufferedImage image, int x0, int y0, int x1, int y1, int argb)
	{
		int n = 0;
		for (int y = y0; y < y1; y++)
		{
			for (int x = x0; x < x1; x++)
			{
				if (image.getRGB(x, y) == argb)
				{
					n++;
				}
			}
		}
		return n;
	}

	@Test
	public void theNumberText()
	{
		final BarValues v = BarValues.of(120, 86, 0, 0, 0, false);
		assertNull(BarText.of(v, BarNumber.OFF));
		assertEquals("86", BarText.of(v, BarNumber.HP));
		assertEquals("86/120", BarText.of(v, BarNumber.HP_AND_MAX));
		assertEquals("71%", BarText.of(v, BarNumber.PERCENT));
		assertEquals("86 (71%)", BarText.of(v, BarNumber.HP_AND_PERCENT));
		for (BarNumber mode : BarNumber.values())
		{
			assertNull(mode.name(), BarText.of(null, mode));
		}
		assertEquals("0", BarText.of(BarValues.of(120, 0, 0, 0, 0, false), BarNumber.HP));
		assertEquals("72%", BarText.of(BarValues.of(100, 72, 0, 0, 0, false), BarNumber.PERCENT));
		assertEquals("1%", BarText.of(BarValues.of(2500, 1, 0, 0, 0, false), BarNumber.PERCENT));
		assertEquals("99%", BarText.of(BarValues.of(2500, 2499, 0, 0, 0, false), BarNumber.PERCENT));
		assertEquals("100%", BarText.of(BarValues.of(100, 100, 0, 0, 0, false), BarNumber.PERCENT));
		assertEquals("0%", BarText.of(BarValues.of(100, 0, 0, 0, 0, false), BarNumber.PERCENT));
	}

	@Test
	public void theNumberIsDrawnBesideTheBar()
	{
		final BarNumber[] mode = {BarNumber.HP};
		final BarOverlay overlay = numbering(mode);
		final int ground = 0xFF202020;
		final BarSpot spot = new BarSpot(null, state(100, BarValues.of(120, 86, 27, 27, 0, false)));
		BufferedImage image = canvas(200, 100, ground);
		draw(overlay, image, spot, -1, -1, 100, 50);
		assertTrue(count(image, 118, 44, 140, 58, 0xFFFFFFFF) >= 8);
		assertTrue(count(image, 118, 44, 140, 58, 0xFF000000) >= 8);
		for (int y = 0; y < 100; y++)
		{
			for (int x = 0; x < 118; x++)
			{
				if (x >= 83 && x < 118 && y >= 46 && y < 55)
				{
					continue;
				}
				assertEquals("outside the bar (" + x + ", " + y + ")", hex(ground), hex(image.getRGB(x, y)));
			}
		}

		mode[0] = BarNumber.OFF;
		image = canvas(200, 100, ground);
		draw(overlay, image, spot, -1, -1, 100, 50);
		assertEquals(0, count(image, 118, 44, 140, 58, 0xFFFFFFFF));
		assertEquals(0, count(image, 118, 44, 140, 58, 0xFF000000));

		mode[0] = BarNumber.HP;
		image = canvas(200, 100, ground);
		draw(overlay, image, new BarSpot(null, state(100, null)), -1, -1, 100, 50);
		assertEquals(0, count(image, 118, 44, 140, 58, 0xFFFFFFFF));
		assertEquals(0, count(image, 118, 44, 140, 58, 0xFF000000));
	}

	@Test
	public void theNumberLeavesTheGraphicsAsItFoundIt()
	{
		final java.awt.Font font = net.runelite.client.ui.FontManager.getRunescapeSmallFont();
		for (float alpha : new float[]{1f, 0.5f})
		{
			final BufferedImage image = canvas(60, 20, 0xFF202020);
			final Graphics2D g = image.createGraphics();
			final java.awt.Font fontBefore = new java.awt.Font(java.awt.Font.SERIF, java.awt.Font.ITALIC, 17);
			final java.awt.Color colourBefore = new java.awt.Color(12, 200, 99);
			final Composite compositeBefore = java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.8f);
			g.setFont(fontBefore);
			g.setColor(colourBefore);
			g.setComposite(compositeBefore);
			BarPaint.number(g, "86", font, 5, 5, alpha);
			assertSame(fontBefore, g.getFont());
			assertSame(colourBefore, g.getColor());
			assertSame(compositeBefore, g.getComposite());
			g.dispose();
		}
		final BufferedImage image = canvas(60, 20, 0xFF202020);
		final int[] before = pixelsOf(image).clone();
		final Graphics2D g = image.createGraphics();
		BarPaint.number(g, "86", font, 5, 5, 0f);
		g.dispose();
		assertTrue(java.util.Arrays.equals(before, pixelsOf(image)));
	}

	@Test
	public void theNumberTextIsBuiltOncePerValue()
	{
		final BarNumber[] mode = {BarNumber.HP};
		final BarOverlay overlay = numbering(mode);
		final BarSpot spot = new BarSpot(null, state(100, BarValues.of(120, 86, 27, 27, 0, false)));
		draw(overlay, canvas(200, 100, 0xFF202020), spot, -1, -1, 100, 50);
		final String first = spot.text;
		assertEquals("86", first);
		draw(overlay, canvas(200, 100, 0xFF202020), spot, -1, -1, 100, 50);
		assertSame(first, spot.text);
		spot.state.bar = BarValues.of(120, 85, 27, 27, 0, false);
		draw(overlay, canvas(200, 100, 0xFF202020), spot, -1, -1, 100, 50);
		assertEquals("85", spot.text);
		final String second = spot.text;
		mode[0] = BarNumber.HP_AND_MAX;
		draw(overlay, canvas(200, 100, 0xFF202020), spot, -1, -1, 100, 50);
		assertNotSame(second, spot.text);
		assertEquals("85/120", spot.text);
	}

	@Test
	public void columnMarksArePaintedOverTheBar()
	{
		final BarSkin skin = BarSkin.build(BarThemes.GAME, 0x2F6BFF, 30, 5, BarSize.GAME);
		for (float alpha : new float[]{1f, 0.5f})
		{
			final BufferedImage plain = painted(skin, layers(21, 0, 0, 0f, 0f, -1f, alpha));
			final BarFrame f = layers(21, 0, 0, 0f, 0f, -1f, alpha);
			f.lines = 2;
			f.lineAt[0] = 14;
			f.lineAt[1] = 11;
			final BufferedImage marked = painted(skin, f);
			for (int y = 0; y < 20; y++)
			{
				for (int x = 0; x < 60; x++)
				{
					final String at = "alpha " + alpha + " (" + x + ", " + y + ")";
					if ((x == 24 || x == 21) && y >= 5 && y <= 9)
					{
						final int under = plain.getRGB(x, y);
						if (alpha == 1f)
						{
							assertEquals(at, hex(0xFFFFFFFF), hex(marked.getRGB(x, y)));
						}
						else
						{
							assertNear(at, rgb((red(under) + 255) / 2, (green(under) + 255) / 2, (blue(under) + 255) / 2),
								marked.getRGB(x, y));
						}
					}
					else
					{
						assertEquals(at, hex(plain.getRGB(x, y)), hex(marked.getRGB(x, y)));
					}
				}
			}
		}
		final BarFrame none = layers(21, 0, 0, 0f, 0f, -1f, 1f);
		none.lineAt[0] = 14;
		assertEquals(0, count(painted(skin, none), 0, 0, 60, 20, 0xFFFFFFFF));
	}
}
