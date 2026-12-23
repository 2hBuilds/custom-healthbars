package com.customhealthbars;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Point;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Lot T2 of the health bar themes, B1 to B9: the top boss bar - every theme's plaque covers the box, paints its own
 * pixels and has its lettering places; the plaque shows the game's exact health with the chip from the tracker; the
 * Game theme adds only its strip and keeps the game's text; when the top bar is left alone; the name and the number; the number's text; the values, the skin and the
 * motion made once. The numbers were printed by {@code docs/research/ks_theme_reference.py} or by {@code BarPixels}'
 * rule; reference coordinates already moved by the 15 px of light.
 */
public class CustomHealthbarsBossBarTest
{
	private static final int CHIP = 0x2F6BFF;
	private static final int GROUND = 0xFF202020;
	private static final BarTheme[] TEN = {BarThemes.RUNESTONE, BarThemes.GILDED, BarThemes.DRAGON,
		BarThemes.CROSSHAIR, BarThemes.CANDY_PINK, BarThemes.FROST, BarThemes.GRIM_IRON, BarThemes.NEON_SYNTH,
		BarThemes.ROYAL, BarThemes.MINIMAL};

	private static BarSkin top(BarTheme theme, int width)
	{
		return BarSkin.top(theme, CHIP, width);
	}

	private static String hex(int argb)
	{
		return Integer.toHexString(argb);
	}

	/** The alpha, and each channel {@code (c * a + 127) / 255}: what a premultiplied raster holds. */
	private static int pre(int argb)
	{
		final int a = argb >>> 24;
		return a << 24 | (((argb >> 16) & 255) * a + 127) / 255 << 16 | (((argb >> 8) & 255) * a + 127) / 255 << 8
			| ((argb & 255) * a + 127) / 255;
	}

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

	private static List<Integer> sizes(BarSkin s)
	{
		return List.of(s.width, s.height, s.left, s.top, s.inX, s.inY, s.inner, s.innerHeight);
	}

	private static BufferedImage canvas(int w, int h, int ground)
	{
		final BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
		Arrays.fill(pixelsOf(image), ground);
		return image;
	}

	private static int[] pixelsOf(BufferedImage image)
	{
		return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
	}

	/** The settings the top bar reads, changeable by a test. */
	private static final class Settings implements CustomHealthbarsConfig
	{
		BarThemeChoice theme = BarThemeChoice.RUNESTONE;
		BarNumber number = BarNumber.OFF;
		/** Lot T5: the boss bar's theme and tweaks, the monsters' tweaks, the health bar switch. */
		BossThemeChoice boss = BossThemeChoice.SAME;
		String bossTweaks = "";
		String tweaks = "";
		boolean healthBar = true;

		@Override
		public BarThemeChoice barTheme()
		{
			return theme;
		}

		@Override
		public BossThemeChoice bossTheme()
		{
			return boss;
		}

		@Override
		public String bossTweaks()
		{
			return bossTweaks;
		}

		@Override
		public String barTweaks()
		{
			return tweaks;
		}

		@Override
		public boolean healthBar()
		{
			return healthBar;
		}

		@Override
		public BarNumber barNumber()
		{
			return number;
		}

	}

	private static BossBarOverlay overlay(Settings settings)
	{
		return new BossBarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), settings);
	}

	/** The hud at Yama: box (40, 30) 330 x 42, inner (45, 50) 320 x 17, 1827 of 2500 with 180 on its way. */
	private static BossHud yama()
	{
		final BossHud hud = new BossHud();
		hud.boxX = 40;
		hud.boxY = 30;
		hud.boxW = 330;
		hud.boxH = 42;
		hud.innerX = 45;
		hud.innerY = 50;
		hud.innerW = 320;
		hud.innerH = 17;
		hud.hp = 1827;
		hud.max = 2500;
		hud.tracked = BarValues.of(2500, 1827, 180, 180, 0, false);
		hud.name = "Yama";
		return hud;
	}

	/** {@code show} on the image, still, at 1000 ms. */
	private static void show(BossBarOverlay overlay, BufferedImage image, BossHud hud, boolean withPixels)
	{
		final Graphics2D g = image.createGraphics();
		overlay.show(g, withPixels ? pixelsOf(image) : null, image.getWidth(), image.getHeight(), hud, 1000L, true);
		g.dispose();
	}

	private static BufferedImage shown(BossBarOverlay overlay, BossHud hud)
	{
		final BufferedImage image = canvas(480, 120, GROUND);
		show(overlay, image, hud, true);
		return image;
	}

	/** How many pixels of the box {@code [x0, x1] x [y0, y1]} (both ends included) are exactly this colour. */
	private static int count(BufferedImage image, int x0, int y0, int x1, int y1, int argb)
	{
		int n = 0;
		for (int y = Math.max(0, y0); y <= Math.min(image.getHeight() - 1, y1); y++)
		{
			for (int x = Math.max(0, x0); x <= Math.min(image.getWidth() - 1, x1); x++)
			{
				if (image.getRGB(x, y) == argb)
				{
					n++;
				}
			}
		}
		return n;
	}

	private static int stringWidth(Font font, String text)
	{
		final Graphics2D g = canvas(4, 4, GROUND).createGraphics();
		final int w = g.getFontMetrics(font).stringWidth(text);
		g.dispose();
		return w;
	}

	@Test
	public void theTopSkinCoversTheBox()
	{
		final int[] widths = {200, 250, 330, 400};
		for (BarTheme theme : TEN)
		{
			for (int w : widths)
			{
				final BarSkin s = top(theme, w);
				final String at = theme.name + " w" + w;
				for (BufferedImage frame : new BufferedImage[]{s.frame, s.frameKill})
				{
					assertEquals(at, s.width, frame.getWidth());
					assertEquals(at, s.height, frame.getHeight());
					for (int y = s.top; y < s.top + 42; y++)
					{
						for (int x = s.left; x < s.left + w; x++)
						{
							assertEquals(at + " (" + x + ", " + y + ")", 255, frame.getRGB(x, y) >>> 24);
						}
					}
				}
				assertEquals(at, 15, s.pad);
				assertTrue(at, s.boss);
				for (int other : widths)
				{
					assertEquals(at + " for " + other, other == w, s.isForTop(theme, CHIP, other));
				}
				assertFalse(at, s.isFor(theme, CHIP, w, 5, BarSize.GAME));
			}
		}
		final Object[][] want = {
			{BarThemes.RUNESTONE, List.of(334, 46, 2, 2, 7, 22, 320, 17), List.of(204, 46, 2, 2, 7, 22, 190, 17)},
			{BarThemes.GILDED, List.of(354, 54, 12, 10, 17, 30, 320, 17), List.of(224, 54, 12, 10, 17, 30, 190, 17)},
			{BarThemes.DRAGON, List.of(370, 46, 23, 2, 44, 22, 304, 17), List.of(240, 46, 23, 2, 44, 22, 174, 17)},
			{BarThemes.CROSSHAIR, List.of(359, 46, 15, 2, 44, 22, 296, 17), List.of(229, 46, 15, 2, 44, 22, 166, 17)},
			{BarThemes.CANDY_PINK, List.of(349, 48, 16, 3, 44, 23, 297, 17), List.of(219, 48, 16, 3, 44, 23, 167, 17)},
			{BarThemes.FROST, List.of(349, 48, 16, 3, 44, 23, 297, 17), List.of(219, 48, 16, 3, 44, 23, 167, 17)},
			{BarThemes.GRIM_IRON, List.of(364, 46, 17, 2, 46, 22, 296, 17), List.of(234, 46, 17, 2, 46, 22, 166, 17)},
			{BarThemes.NEON_SYNTH, List.of(356, 46, 13, 2, 18, 22, 320, 17), List.of(226, 46, 13, 2, 18, 22, 190, 17)},
			{BarThemes.ROYAL, List.of(368, 46, 23, 2, 44, 22, 304, 17), List.of(238, 46, 23, 2, 44, 22, 174, 17)},
			{BarThemes.MINIMAL, List.of(330, 42, 0, 0, 5, 20, 320, 17), List.of(200, 42, 0, 0, 5, 20, 190, 17)},
		};
		for (Object[] row : want)
		{
			final BarTheme theme = (BarTheme) row[0];
			assertEquals(theme.name + " 330", row[1], sizes(top(theme, 330)));
			assertEquals(theme.name + " 200", row[2], sizes(top(theme, 200)));
		}
		assertEquals(List.of(290, 46, 23, 2, 44, 22, 224, 17), sizes(top(BarThemes.DRAGON, 250)));
		assertEquals(List.of(440, 46, 23, 2, 44, 22, 374, 17), sizes(top(BarThemes.DRAGON, 400)));

		final BarSkin game = top(BarThemes.GAME, 320);
		assertEquals(List.of(320, 17, 0, 0, 0, 0, 320, 17), sizes(game));
		assertEquals(0, game.pad);
		for (int y = 0; y < 17; y++)
		{
			for (int x = 0; x < 320; x++)
			{
				assertPixel("Game frame", 0xFFC80000, game.frame, x, y);
				assertPixel("Game health", 0xFF00C800, game.health, x, y);
				assertPixel("Game chip", 0xFF2F6BFF, game.chip, x, y);
			}
		}
		assertNull(game.under);
		assertNull(game.marker);
		assertNull(game.lead);
		assertNull(game.over);
	}

	@Test
	public void aTopThemePaintsItsOwnPixels()
	{
		final BarSkin rune = top(BarThemes.RUNESTONE, 330);
		assertPixel("Runestone frame", 0xFF978C7A, rune.frame, 2, 2);
		assertPixel("Runestone frame", 0xFF2A251F, rune.frame, 7, 21);
		assertPixel("Runestone frame", 0xFF080604, rune.frame, 7, 22);
		assertPixel("Runestone frame", 0xFF110E0B, rune.frame, 7, 23);
		assertPixel("Runestone frame", 0xFF1A1612, rune.frame, 7, 24);
		assertPixel("Runestone health", 0xFFC8F79A, rune.health, 0, 0);
		assertPixel("Runestone health", 0xFF2FA51F, rune.health, 0, 8);
		assertPixel("Runestone health", 0xFF124A0E, rune.health, 319, 16);
		assertPixel("Runestone chip", 0xFF2D67F5, rune.chip, 0, 8);
		assertPixel("Runestone trail", 0xFFB0C7FF, rune.trail, 0, 8);
		assertNull("Runestone over", rune.over);
		assertRaw("Runestone lead", pre(0x43FFFFFF), rune.lead, 0, 0);
		assertRaw("Runestone lead", pre(0xBFFFFFFF), rune.lead, 1, 0);
		assertRaw("Runestone tipFill", pre(0x802FA51F), rune.tipFill, 0, 0);
		assertRaw("Runestone tipFill", pre(0x402FA51F), rune.tipFill, 1, 0);
		assertRaw("Runestone tipFill", pre(0x1A2FA51F), rune.tipFill, 2, 0);
		assertRaw("Runestone mark", 0xFFFFE9A8, rune.mark, 0, 0);
		assertRaw("Runestone mark", 0x73000000, rune.mark, 1, 0);
		for (int x = 0; x < 9; x++)
		{
			assertPixel("Runestone marker row 0", 0xFF000000, rune.marker, x, 0);
			assertPixel("Runestone marker row 1", x == 0 || x == 8 ? 0xFF000000 : 0xFFFFE9A8, rune.marker, x, 1);
			final int row4 = x == 4 ? 0xFFFFE9A8 : x == 3 || x == 5 ? 0xFF000000 : 0;
			if (row4 == 0)
			{
				assertEquals("Runestone marker row 4 (" + x + ")", 0, rune.marker.getRGB(x, 4) >>> 24);
			}
			else
			{
				assertPixel("Runestone marker row 4", row4, rune.marker, x, 4);
			}
		}
		assertRaw("Runestone under", 0x06000000, rune.under, 14, 14);
		assertRaw("Runestone underKill", pre(0x62508EE2), rune.underKill, 14, 14);

		final BarSkin gilded = top(BarThemes.GILDED, 330);
		assertPixel("Gilded frame", 0xFFFFE9A0, gilded.frame, 12, 10);
		assertPixel("Gilded frame", 0xFF2A0206, gilded.frame, 177, 10);
		assertPixel("Gilded health", 0xFFC81E22, gilded.health, 0, 8);
		assertPixel("Gilded over", 0xFFC8921C, gilded.over, 31, 8);
		assertPixel("Gilded over", 0xFF5E3C06, gilded.over, 32, 8);
		assertPixel("Gilded over", 0xFFC8921C, gilded.over, 63, 8);
		assertPixel("Gilded over", 0xFF5E3C06, gilded.over, 64, 8);
		assertEquals("Gilded over (33, 8)", 0, gilded.over.getRGB(33, 8) >>> 24);

		final BarSkin dragon = top(BarThemes.DRAGON, 330);
		assertPixel("Dragon frame", 0xFFD2402E, dragon.frame, 23, 2);
		assertPixel("Dragon frame", 0xFF060101, dragon.frame, 44, 22);
		assertPixel("Dragon frame", 0xFF0E0202, dragon.frame, 44, 23);
		assertPixel("Dragon frame", 0xFF160303, dragon.frame, 44, 24);
		assertPixel("Dragon health", 0xFFFFE99D, dragon.health, 0, 0);
		assertPixel("Dragon health", 0xFFD94517, dragon.health, 0, 8);
		assertPixel("Dragon health", 0xFFB98153, dragon.health, 303, 16);
		assertRaw("Dragon under", pre(0x48CA4718), dragon.under, 35, 14);
		assertRaw("Dragon underKill", pre(0x8A5496EE), dragon.underKill, 35, 14);

		final BarSkin neon = top(BarThemes.NEON_SYNTH, 330);
		assertPixel("Neon Synth health", 0xFFFFDCF8, neon.health, 0, 0);
		assertPixel("Neon Synth health", 0xFFFF3CC8, neon.health, 0, 8);
		assertPixel("Neon Synth health", 0xFF300E78, neon.health, 319, 16);
		assertPixel("Neon Synth chip", 0xFF3BE3FC, neon.chip, 0, 8);
		assertRaw("Neon Synth over", pre(0xD90C0518), neon.over, 20, 8);

		final BarSkin minimal = top(BarThemes.MINIMAL, 330);
		assertPixel("Minimal frame", 0xFF0A0B0E, minimal.frame, 0, 0);
		assertPixel("Minimal frameKill", 0xFFAAD2FF, minimal.frameKill, 165, 0);
		assertRaw("Minimal over", pre(0xD924272F), minimal.over, 16, 8);
		assertNull("Minimal lead", minimal.lead);
		assertRaw("Minimal mark", 0xFFFF5A5A, minimal.mark, 0, 0);
		assertRaw("Minimal mark", 0x73000000, minimal.mark, 1, 0);

		final Object[][] places = {
			{rune, List.of(8, 4, 167, 23, 0)},
			{gilded, List.of(177, 12, 177, 31, 8)},
			{dragon, List.of(45, 4, 196, 23, 0)},
			{neon, List.of(19, 4, 337, 4, 0)},
			{minimal, List.of(6, 2, 324, 2, 0)},
		};
		for (Object[] row : places)
		{
			final BarSkin s = (BarSkin) row[0];
			assertEquals(s.theme.name, row[1], List.of(s.nameX, s.nameY, s.numberX, s.numberY, s.plateTop));
		}
	}

	/**
	 * The bar's column c on row r is the pixel (61 + c, 50 + r) and equals the strip's pixel, except where the HP
	 * number (white with a black outline, centred on x 213) is drawn over it.
	 */
	private static void assertStrip(String at, BufferedImage image, BufferedImage strip, int from, int to)
	{
		final int w = stringWidth(FontManager.getRunescapeFont(), "1827 / 2500");
		for (int r = 0; r <= 16; r++)
		{
			for (int c = from; c <= to; c++)
			{
				final int x = 61 + c;
				final int got = image.getRGB(x, 50 + r);
				final int want = strip.getRGB(c, r);
				if (got != want)
				{
					final boolean number = (got == 0xFFFFFFFF || got == 0xFF000000) && x >= 213 - w / 2 - 1
						&& x <= 213 - w / 2 + w;
					assertTrue(at + " column " + c + " row " + r + ": " + hex(got) + " for " + hex(want), number);
				}
			}
		}
	}

	@Test
	public void theTopBarShowsTheGamesHealthAndTheChip()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.DRAGON;
		BossBarOverlay overlay = overlay(settings);
		final BarSkin dragon = top(BarThemes.DRAGON, 330);
		BossHud hud = yama();
		BufferedImage image = shown(overlay, hud);
		final BarFrame f = frameOf(overlay, hud);
		assertEquals(222, f.health);
		assertEquals(22, f.chip);
		assertFalse(f.kill);
		assertEquals(1f, f.alpha, 0f);
		assertStrip("health", image, dragon.health, 0, 198);
		assertStrip("chip", image, dragon.chip, 201, 219);
		for (int c = 226; c <= 303; c++)
		{
			for (int r = 0; r <= 16; r++)
			{
				assertPixel("trough", r == 0 ? 0xFF060101 : r == 1 ? 0xFF0E0202 : 0xFF160303, image, 61 + c, 50 + r);
			}
		}
		assertPixel("the frame", 0xFFD2402E, image, 17 + 23, 28 + 2);
		assertPixel("the plate's top edge", 0xFF0A0101, image, 17 + 121, 28);

		overlay = overlay(settings);
		hud = yama();
		hud.tracked = null;
		image = shown(overlay, hud);
		assertEquals(0, frameOf(overlay, hud).chip);
		assertStrip("no tracked", image, dragon.health, 0, 219);

		// a slated monster: everything left is on its way
		overlay = overlay(settings);
		hud = yama();
		hud.tracked = BarValues.of(2500, 1827, 1827, 1827, 0, true);
		image = shown(overlay, hud);
		final BarFrame k = frameOf(overlay, hud);
		assertEquals(222, k.chip);
		assertTrue(k.kill);
		assertPixel("the kill edge", 0xFFAAD2FF, image, 17 + 121, 28);
		assertPixel("the kill's chip", dragon.chip.getRGB(100, 8), image, 61 + 100, 58);

		overlay = overlay(settings);
		hud = yama();
		hud.boxH = 41;
		image = shown(overlay, hud);
		assertArrayEquals(canvas(480, 120, GROUND).getRGB(0, 0, 480, 120, null, 0, 480),
			image.getRGB(0, 0, 480, 120, null, 0, 480));
	}

	/** The frame the overlay filled at its last show. */
	private static BarFrame frameOf(BossBarOverlay overlay, BossHud hud)
	{
		return overlay.frame;
	}

	/** A canvas holding the game's top bar in INNER's rectangle, with five pixels of its text. */
	private static BufferedImage withGamesTopBar()
	{
		final BufferedImage image = canvas(480, 120, GROUND);
		for (int r = 0; r < 17; r++)
		{
			for (int c = 0; c < 320; c++)
			{
				final int rgb = c < 234 ? 0x00C800 : c <= 240 ? 0x009000 : 0xC80000;
				image.setRGB(45 + c, 50 + r, 0xFF000000 | rgb);
			}
		}
		image.setRGB(150, 55, 0xFFEAEAEA);
		image.setRGB(151, 55, 0xFFEAEAEA);
		image.setRGB(230, 56, 0xFFEAEAEA);
		image.setRGB(151, 56, 0xFF000000);
		image.setRGB(231, 57, 0xFF000000);
		return image;
	}

	@Test
	public void theGameThemeAddsItsStripAndKeepsTheGamesText()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.GAME;
		BossBarOverlay overlay = overlay(settings);
		BossHud hud = yama();
		final BufferedImage before = withGamesTopBar();
		BufferedImage image = withGamesTopBar();
		show(overlay, image, hud, true);
		final BarFrame f = frameOf(overlay, hud);
		assertEquals(234, f.health);
		assertEquals(23, f.chip);
		for (int y = 0; y < 120; y++)
		{
			for (int x = 0; x < 480; x++)
			{
				final boolean text = (x == 150 && y == 55) || (x == 151 && y == 55) || (x == 230 && y == 56)
					|| (x == 151 && y == 56) || (x == 231 && y == 57);
				final int want;
				if (y < 50 || y > 66 || x < 45 || x > 364 || text)
				{
					want = before.getRGB(x, y);
				}
				else
				{
					want = x <= 255 ? 0xFF00C800 : x <= 278 ? 0xFF2F6BFF : 0xFFC80000;
				}
				assertPixel("Game", want, image, x, y);
			}
		}

		for (int k = 0; k < 3; k++)
		{
			overlay = overlay(settings);
			hud = yama();
			if (k == 0)
			{
				hud.tracked = null;
			}
			else if (k == 1)
			{
				hud.innerH = 16;
			}
			image = withGamesTopBar();
			show(overlay, image, hud, k != 2);
			assertArrayEquals("case " + k, before.getRGB(0, 0, 480, 120, null, 0, 480),
				image.getRGB(0, 0, 480, 120, null, 0, 480));
		}
	}

	@Test
	public void theTopBarIsLeftAloneWhen()
	{
		assertTrue(BossHud.shows(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertFalse("healthBar", BossHud.shows(false, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		// the second argument is the world's guard since lot T5 (not Guards.worldBlocked), no longer whether the plugin
		// is active
		assertFalse("worldAllowed", BossHud.shows(true, false, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertFalse("boss", BossHud.shows(true, true, 0, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertFalse("base", BossHud.shows(true, true, 1, 0, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertFalse("compact", BossHud.shows(true, true, 1, 2500, 1, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertFalse("percentage", BossHud.shows(true, true, 1, 2500, 0, 1, 0, 0, 0, 0, 0, true, true, false, false));
		assertFalse("lower", BossHud.shows(true, true, 1, 2500, 0, 0, 5, 0, 0, 0, 0, true, true, false, false));
		assertFalse("upper", BossHud.shows(true, true, 1, 2500, 0, 0, 0, 5, 0, 0, 0, true, true, false, false));
		assertFalse("hp1", BossHud.shows(true, true, 1, 2500, 0, 0, 0, 0, 5, 0, 0, true, true, false, false));
		assertFalse("hp2", BossHud.shows(true, true, 1, 2500, 0, 0, 0, 0, 0, 5, 0, true, true, false, false));
		assertFalse("extraBase", BossHud.shows(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 100, true, true, false, false));
		assertFalse("boxShown", BossHud.shows(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, false, true, false, false));
		assertFalse("innerShown", BossHud.shows(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, false, false, false));
		assertFalse("thresholdShown", BossHud.shows(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, true, false));
		assertFalse("extraShown", BossHud.shows(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, true));
	}

	@Test
	public void theTopBarsNameAndNumber()
	{
		final Settings settings = new Settings();
		BossHud hud = yama();
		BufferedImage image = shown(overlay(settings), hud);
		final int inBox = count(image, 46, 32, 46 + 34, 46, 0xFFFF981F);
		assertTrue("the name is drawn", inBox > 0);
		assertEquals("the name stays in its box", inBox, count(image, 0, 0, 479, 119, 0xFFFF981F));
		assertTrue("the number is drawn", count(image, 205 - 36, 51, 205 + 36, 66, 0xFFFFFFFF) > 0);

		settings.theme = BarThemeChoice.NEON_SYNTH;
		image = shown(overlay(settings), yama());
		assertTrue("Neon Synth's number", count(image, 303, 32, 364, 44, 0xFFFFB0F4) >= 8);

		settings.theme = BarThemeChoice.RUNESTONE;
		hud = yama();
		hud.name = null;
		image = shown(overlay(settings), hud);
		assertEquals(0, count(image, 0, 0, 479, 119, 0xFFFF981F));

		final Font font = FontManager.getRunescapeBoldFont();
		final BufferedImage paper = canvas(60, 20, GROUND);
		final Graphics2D g = paper.createGraphics();
		final Font fontBefore = new Font(Font.SERIF, Font.ITALIC, 17);
		final Color colourBefore = new Color(12, 200, 99);
		final Composite compositeBefore = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.8f);
		g.setFont(fontBefore);
		g.setColor(colourBefore);
		g.setComposite(compositeBefore);
		BarPaint.lettering(g, "Yama", font, 5, 2, Color.WHITE, Color.BLACK, true, 1f);
		assertSame(fontBefore, g.getFont());
		assertSame(colourBefore, g.getColor());
		assertSame(compositeBefore, g.getComposite());
		g.dispose();
		final BufferedImage blank = canvas(60, 20, GROUND);
		final int[] untouched = pixelsOf(blank).clone();
		final Graphics2D h = blank.createGraphics();
		BarPaint.lettering(h, "Yama", font, 5, 2, Color.WHITE, Color.BLACK, true, 0f);
		h.dispose();
		assertArrayEquals(untouched, pixelsOf(blank));
	}

	@Test
	public void theTopNumberText()
	{
		final BarValues v = BarValues.of(2500, 1827, 0, 0, 0, false);
		assertEquals("1827 / 2500", BarText.top(v, BarNumber.OFF));
		assertEquals("1827", BarText.top(v, BarNumber.HP));
		assertEquals("1827 / 2500", BarText.top(v, BarNumber.HP_AND_MAX));
		assertEquals("73%", BarText.top(v, BarNumber.PERCENT));
		assertEquals("1827 (73%)", BarText.top(v, BarNumber.HP_AND_PERCENT));
		for (BarNumber mode : BarNumber.values())
		{
			assertNull(mode.name(), BarText.top(null, mode));
		}
	}

	@Test
	public void theTopBarsValuesAreMadeOnce()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.DRAGON;
		final BossBarOverlay overlay = overlay(settings);
		final BossHud hud = yama();
		shown(overlay, hud);
		final BarValues values = overlay.values;
		final BarSkin skin = overlay.skin;
		final BarMotion motion = overlay.motion;
		shown(overlay, hud);
		assertSame(values, overlay.values);
		assertSame(skin, overlay.skin);

		hud.hp = 1800;
		shown(overlay, hud);
		assertNotSame(values, overlay.values);
		assertSame(skin, overlay.skin);
		assertSame(motion, overlay.motion);

		hud.boxW = 200;
		shown(overlay, hud);
		assertNotSame(skin, overlay.skin);
		assertEquals(174, overlay.skin.inner);

		hud.max = 3000;
		shown(overlay, hud);
		assertNotSame(motion, overlay.motion);

		overlay.reset();
		assertNull(overlay.skin);
	}

	private static void showAt(BossBarOverlay overlay, BufferedImage image, BossHud hud, long now, boolean still)
	{
		final Graphics2D g = image.createGraphics();
		overlay.show(g, pixelsOf(image), image.getWidth(), image.getHeight(), hud, now, still);
		g.dispose();
	}

	private static BossHud tracked(BossHud hud, int npcId, int hp, BarValues tracked)
	{
		hud.npcId = npcId;
		hud.hp = hp;
		hud.tracked = tracked;
		return hud;
	}

	@Test
	public void theTopBarIsLeftAloneForAnOddBox()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.DRAGON;
		final int[] fresh = canvas(480, 120, GROUND).getRGB(0, 0, 480, 120, null, 0, 480);
		for (int w : new int[]{30, 149})
		{
			final BossHud hud = yama();
			hud.boxW = w;
			final BufferedImage image = shown(overlay(settings), hud);
			assertArrayEquals("boxW " + w, fresh, image.getRGB(0, 0, 480, 120, null, 0, 480));
		}
		final BossHud wide = yama();
		wide.boxW = 150;
		final BufferedImage drawn = shown(overlay(settings), wide);
		assertFalse("boxW 150", Arrays.equals(fresh, drawn.getRGB(0, 0, 480, 120, null, 0, 480)));

		settings.theme = BarThemeChoice.GAME;
		final BufferedImage before = withGamesTopBar();
		for (int w : new int[]{0, 19})
		{
			final BossHud hud = yama();
			hud.innerW = w;
			final BufferedImage image = withGamesTopBar();
			show(overlay(settings), image, hud, true);
			assertArrayEquals("innerW " + w, before.getRGB(0, 0, 480, 120, null, 0, 480),
				image.getRGB(0, 0, 480, 120, null, 0, 480));
		}
	}

	@Test
	public void aNewBossStartsAFreshMotion()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.DRAGON;
		final BarValues first = BarValues.of(2500, 250, 30, 30, 0, false);
		BossBarOverlay overlay = overlay(settings);
		BufferedImage image = canvas(480, 120, GROUND);
		BossHud hud = tracked(yama(), 1, 250, first);
		hud.max = 2500;
		showAt(overlay, image, hud, 1000L, false);
		tracked(hud, 2, 100, null);
		showAt(overlay, image, hud, 1100L, false);
		assertEquals("another boss: trail", 0, overlay.frame.trail);
		assertEquals("another boss: flash", 0f, overlay.frame.flash, 0f);

		overlay = overlay(settings);
		hud = tracked(yama(), 1, 250, first);
		showAt(overlay, image, hud, 1000L, false);
		tracked(hud, 1, 100, null);
		showAt(overlay, image, hud, 3100L, false);
		assertEquals("after a pause: trail", 0, overlay.frame.trail);
		assertEquals("after a pause: flash", 0f, overlay.frame.flash, 0f);

		overlay = overlay(settings);
		hud = tracked(yama(), 1, 250, first);
		showAt(overlay, image, hud, 1000L, false);
		tracked(hud, 1, 220, null);
		showAt(overlay, image, hud, 1100L, false);
		assertTrue("the same boss: trail " + overlay.frame.trail, overlay.frame.trail > 0);
	}

	@Test
	public void aKillShotNeedsTheGamesExactHp()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.DRAGON;
		BossBarOverlay overlay = overlay(settings);
		BossHud hud = yama();
		hud.hp = 45;
		hud.tracked = BarValues.of(2500, 40, 40, 40, 0, true);
		shown(overlay, hud);
		assertFalse(overlay.frame.kill);
		assertTrue("chip " + overlay.frame.chip + " health " + overlay.frame.health,
			overlay.frame.chip < overlay.frame.health);

		overlay = overlay(settings);
		hud = yama();
		hud.hp = 45;
		hud.tracked = BarValues.of(2500, 45, 45, 45, 0, true);
		shown(overlay, hud);
		assertTrue(overlay.frame.kill);
		assertEquals(overlay.frame.health, overlay.frame.chip);
	}

	@Test
	public void theTrackedMonsterIsTheOneAttacked()
	{
		final NPC a = Mockito.mock(NPC.class);
		final NPC b = Mockito.mock(NPC.class);
		final BarValues barA = BarValues.of(100, 50, 50, 50, 0, true);
		final BarValues barB = BarValues.of(100, 80, 0, 0, 0, false);
		final BarSpot spotA = new BarSpot(a, boundState(7, barA));
		final BarSpot spotB = new BarSpot(b, boundState(7, barB));
		assertSame(barA, BossHud.tracked(List.of(spotA), 7, null));
		assertSame(barA, BossHud.tracked(List.of(spotA), 7, b));
		assertSame(barB, BossHud.tracked(List.of(spotA, spotB), 7, b));
		assertSame(barA, BossHud.tracked(List.of(spotA, spotB), 7, a));
		assertNull(BossHud.tracked(List.of(spotA, spotB), 7, null));
		assertNull(BossHud.tracked(List.of(spotA, spotB), 7, Mockito.mock(NPC.class)));
		assertNull(BossHud.tracked(List.of(spotA, spotB), 8, b));
		final BarSpot none = new BarSpot(b, boundState(7, null));
		assertNull(BossHud.tracked(List.of(none), 7, b));
		assertSame(barA, BossHud.tracked(List.of(spotA, none), 7, b));
	}

	private static DamageTracker.State boundState(int npcId, BarValues bar)
	{
		final DamageTracker.State state = new DamageTracker.State(1L, npcId, 100, 0, new HealPeriods());
		state.bar = bar;
		return state;
	}

	@Test
	public void anOutlineSurroundsTheText()
	{
		final Font font = FontManager.getRunescapeFont();
		for (boolean outline : new boolean[]{true, false})
		{
			final BufferedImage paper = canvas(60, 30, GROUND);
			final Graphics2D g = paper.createGraphics();
			BarPaint.lettering(g, "1", font, 20, 8, Color.WHITE, Color.BLACK, outline, 1f);
			g.dispose();
			int fx = -1;
			int fy = -1;
			for (int y = 0; y < 30 && fx < 0; y++)
			{
				for (int x = 0; x < 60; x++)
				{
					if (paper.getRGB(x, y) == 0xFFFFFFFF)
					{
						fx = x;
						fy = y;
						break;
					}
				}
			}
			assertTrue("a white pixel", fx >= 1 && fy >= 1);
			if (outline)
			{
				assertPixel("left", 0xFF000000, paper, fx - 1, fy);
				assertPixel("above", 0xFF000000, paper, fx, fy - 1);
				assertPixel("above left", 0xFF000000, paper, fx - 1, fy - 1);
			}
			else
			{
				assertPixel("left", GROUND, paper, fx - 1, fy);
				assertPixel("above", GROUND, paper, fx, fy - 1);
				assertPixel("above left", GROUND, paper, fx - 1, fy - 1);
				boolean shadow = false;
				for (int y = 0; y < 29; y++)
				{
					for (int x = 0; x < 59; x++)
					{
						if (paper.getRGB(x, y) == 0xFFFFFFFF && paper.getRGB(x + 1, y + 1) == 0xFF000000)
						{
							shadow = true;
						}
					}
				}
				assertTrue("a shadow right and down of a white pixel", shadow);
			}
		}
	}

	@Test
	public void aCentredNameIsCentred()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.GILDED;
		final BarSkin s = top(BarThemes.GILDED, 330);
		assertEquals(28, 40 - s.left);
		assertEquals(20, 30 - s.top);
		assertEquals(177, s.nameX);
		final BufferedImage image = shown(overlay(settings), yama());
		int n = 0;
		for (int y = 0; y < 120; y++)
		{
			for (int x = 0; x < 480; x++)
			{
				if (image.getRGB(x, y) == 0xFFFFD766)
				{
					n++;
					assertTrue("(" + x + ", " + y + ")", x >= 188 && x <= 222 && y >= 32 && y <= 47);
				}
			}
		}
		assertTrue("name pixels " + n, n >= 20);
	}

	@Test
	public void aNumberAtTheRightEndsAtItsPlace()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.NEON_SYNTH;
		final BarSkin s = top(BarThemes.NEON_SYNTH, 330);
		assertEquals(27, 40 - s.left);
		assertEquals(28, 30 - s.top);
		assertEquals(337, s.numberX);
		final BufferedImage image = shown(overlay(settings), yama());
		int right = -1;
		for (int y = 32; y <= 44; y++)
		{
			for (int x = 0; x < 480; x++)
			{
				if (image.getRGB(x, y) == 0xFFFFB0F4)
				{
					right = Math.max(right, x);
				}
			}
		}
		assertTrue("right end " + right, right >= 361 && right <= 364);
	}

	/** Lot T5, X4: the boss bar's choices, and which theme and tweaks each takes. */
	@Test
	public void theBossThemeChoices()
	{
		final String[] names = {"Same as monsters", "Game", "Runestone", "Gilded", "Dragon", "Crosshair", "Candy Pink",
			"Frost", "Grim Iron", "Neon Synth", "Royal", "Minimal"};
		final BossThemeChoice[] all = BossThemeChoice.values();
		assertEquals(15, all.length);
		for (int i = 0; i < names.length; i++)
		{
			assertEquals(names[i], all[i].toString());
		}
		for (int k = 0; k <= 10; k++)
		{
			assertSame(BarThemeChoice.values()[k], all[k + 1].choice);
		}
		assertNull(BossThemeChoice.SAME.choice);
		assertSame(BarThemeChoice.DRAGON, BossThemeChoice.SAME.themeFor(BarThemeChoice.DRAGON));
		assertSame(BarThemeChoice.FROST, BossThemeChoice.FROST.themeFor(BarThemeChoice.DRAGON));
		assertEquals("a", BossThemeChoice.SAME.tweaksFor("a", "b"));
		assertEquals("b", BossThemeChoice.GAME.tweaksFor("a", "b"));
	}

	/** The rows 50 to 66 of the Game strip: health to x 255, then {@code chip} to 278, then empty; the text kept. */
	private static void assertGameStrip(String at, BufferedImage image, int chip)
	{
		for (int y = 50; y <= 66; y++)
		{
			for (int x = 45; x <= 364; x++)
			{
				final boolean text = (x == 150 && y == 55) || (x == 151 && y == 55) || (x == 230 && y == 56)
					|| (x == 151 && y == 56) || (x == 231 && y == 57);
				if (text)
				{
					continue;
				}
				assertPixel(at, x <= 255 ? 0xFF00C800 : x <= 278 ? chip : 0xFFC80000, image, x, y);
			}
		}
		assertPixel(at + " text", 0xFFEAEAEA, image, 150, 55);
		assertPixel(at + " text", 0xFFEAEAEA, image, 151, 55);
		assertPixel(at + " text", 0xFFEAEAEA, image, 230, 56);
		assertPixel(at + " text", 0xFF000000, image, 151, 56);
		assertPixel(at + " text", 0xFF000000, image, 231, 57);
	}

	/** Lot T5, X5: the top bar draws the boss bar's look: the monsters' for Same as monsters, else its own. */
	@Test
	public void theTopBarTakesTheBossLook()
	{
		final Settings settings = new Settings();
		settings.tweaks = "fill=FF4FBE";
		BossBarOverlay overlay = overlay(settings);
		assertEquals(BarTweaks.parse("fill=FF4FBE").apply(BarThemes.RUNESTONE), overlay.look());
		BufferedImage image = shown(overlay, yama());
		assertEquals(List.of(334, 46, 2, 2, 7, 22, 320, 17), sizes(overlay.skin));
		assertPixel("Runestone frame", 0xFF978C7A, image, 40, 30);

		settings.boss = BossThemeChoice.DRAGON;
		settings.bossTweaks = "emblem=none";
		overlay = overlay(settings);
		shown(overlay, yama());
		final BarSkin dragon = overlay.skin;
		assertEquals(List.of(364, 46, 17, 2, 22, 22, 320, 17), sizes(dragon));
		final BarTheme look = overlay.look();
		shown(overlay, yama());
		assertSame(dragon, overlay.skin);
		assertSame(look, overlay.look());
		settings.bossTweaks = new String("emblem=none");
		assertSame(look, overlay.look());

		settings.boss = BossThemeChoice.SAME;
		settings.theme = BarThemeChoice.DRAGON;
		settings.tweaks = "";
		overlay = overlay(settings);
		shown(overlay, yama());
		assertEquals("Boss bar tweaks unread", List.of(370, 46, 23, 2, 44, 22, 304, 17), sizes(overlay.skin));

		settings.boss = BossThemeChoice.GAME;
		overlay = overlay(settings);
		image = withGamesTopBar();
		show(overlay, image, yama(), true);
		assertEquals(234, overlay.frame.health);
		assertEquals(23, overlay.frame.chip);
		assertGameStrip("Game boss", image, 0xFF2F6BFF);

		settings.boss = BossThemeChoice.RUNESTONE;
		settings.bossTweaks = "";
		settings.theme = BarThemeChoice.GAME;
		image = shown(overlay(settings), yama());
		assertPixel("Runestone boss on Game monsters", 0xFF978C7A, image, 40, 30);
	}

	/** Lot T5, X6: the chip takes the boss look's damage colour, and only that look's. */
	@Test
	public void theTopBarUsesTheLooksDamageColour()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.DRAGON;
		settings.tweaks = "damage=FF8800";
		BossBarOverlay overlay = overlay(settings);
		BufferedImage image = shown(overlay, yama());
		assertPixel("Dragon chip", 0xFFFC8700, overlay.skin.chip, 0, 8);
		assertEquals("drawn", hex(overlay.skin.chip.getRGB(201, 8)), hex(image.getRGB(61 + 201, 58)));

		settings.boss = BossThemeChoice.DRAGON;
		settings.bossTweaks = "";
		overlay = overlay(settings);
		shown(overlay, yama());
		assertPixel("the monsters' damage does not leak", 0xFF2E6AFC, overlay.skin.chip, 0, 8);

		settings.boss = BossThemeChoice.NEON_SYNTH;
		settings.bossTweaks = "damage=FF8800";
		overlay = overlay(settings);
		shown(overlay, yama());
		assertPixel("Neon Synth chip", 0xFFFC8600, overlay.skin.chip, 0, 8);

		settings.boss = BossThemeChoice.GAME;
		overlay = overlay(settings);
		image = withGamesTopBar();
		show(overlay, image, yama(), true);
		assertGameStrip("Game boss with damage", image, 0xFFFF8800);
	}

	/** Lot T5, X7: the Game strip has nothing of ours while the plugin is not active; a theme always has. */
	@Test
	public void nothingOfOursOnAPlainGameBar()
	{
		assertTrue(BossHud.ours(false, false));
		assertTrue(BossHud.ours(false, true));
		assertTrue(BossHud.ours(true, true));
		assertFalse(BossHud.ours(true, false));
	}

	private static Widget widget(int x, int y, int w, int h)
	{
		final Widget widget = Mockito.mock(Widget.class);
		Mockito.when(widget.getCanvasLocation()).thenReturn(new Point(x, y));
		Mockito.when(widget.getWidth()).thenReturn(w);
		Mockito.when(widget.getHeight()).thenReturn(h);
		Mockito.when(widget.isHidden()).thenReturn(false);
		return widget;
	}

	/** A client at Yama whose drawn frame is {@code image}'s pixels. */
	private static Client yamaClient(BufferedImage image)
	{
		final Client client = Mockito.mock(Client.class);
		final Widget box = widget(40, 30, 330, 42);
		final Widget inner = widget(45, 50, 320, 17);
		final Widget name = Mockito.mock(Widget.class);
		Mockito.when(name.getText()).thenReturn("Yama");
		Mockito.when(client.getWidget(InterfaceID.HpbarHud.HP)).thenReturn(box);
		Mockito.when(client.getWidget(InterfaceID.HpbarHud.INNER)).thenReturn(inner);
		Mockito.when(client.getWidget(InterfaceID.HpbarHud.CREATURE_NAME)).thenReturn(name);
		Mockito.when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
		Mockito.when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(2500);
		Mockito.when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(1827);
		Mockito.when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(7);
		Mockito.when(client.getLocalPlayer()).thenReturn(null);
		final BufferProvider buffer = Mockito.mock(BufferProvider.class);
		Mockito.when(buffer.getPixels()).thenReturn(pixelsOf(image));
		Mockito.when(buffer.getWidth()).thenReturn(480);
		Mockito.when(buffer.getHeight()).thenReturn(120);
		Mockito.when(client.getBufferProvider()).thenReturn(buffer);
		return client;
	}

	/** A plugin that answers the guards as told, tracks Yama (NPC 7). */
	private static CustomHealthbarsPlugin stubPlugin(boolean allowed, boolean active)
	{
		final List<BarSpot> bars = List.of(new BarSpot(null, boundState(7, BarValues.of(2500, 1827, 180, 180, 0, false))));
		return new CustomHealthbarsPlugin()
		{
			@Override
			boolean active()
			{
				return active;
			}

			@Override
			boolean worldAllowed()
			{
				return allowed;
			}

			@Override
			List<BarSpot> bars()
			{
				return bars;
			}
		};
	}

	/** {@code render} of a fresh overlay on a fresh canvas holding the game's top bar; the canvas. */
	private static BufferedImage rendered(Settings settings, CustomHealthbarsPlugin plugin, BossBarOverlay[] made)
	{
		final BufferedImage image = withGamesTopBar();
		made[0] = new BossBarOverlay(yamaClient(image), plugin, settings);
		final Graphics2D g = image.createGraphics();
		made[0].render(g);
		g.dispose();
		return image;
	}

	private static void assertUnchanged(String at, BufferedImage image)
	{
		assertArrayEquals(at, withGamesTopBar().getRGB(0, 0, 480, 120, null, 0, 480),
			image.getRGB(0, 0, 480, 120, null, 0, 480));
	}

	/** A plain Game bar that is not ours is turned away before any widget's place or the name is read. */
	@Test
	public void aPlainGameBarCostsNoFrameWork()
	{
		final Settings settings = new Settings();
		settings.theme = BarThemeChoice.GAME;
		final BufferedImage image = withGamesTopBar();
		final Client client = yamaClient(image);
		final Widget box = client.getWidget(InterfaceID.HpbarHud.HP);
		final Widget inner = client.getWidget(InterfaceID.HpbarHud.INNER);
		final BossBarOverlay overlay = new BossBarOverlay(client, stubPlugin(true, false), settings);
		final Graphics2D g = image.createGraphics();
		assertNull(overlay.render(g));
		g.dispose();
		Mockito.verify(box, Mockito.never()).getCanvasLocation();
		Mockito.verify(inner, Mockito.never()).getCanvasLocation();
		Mockito.verify(client, Mockito.never()).getWidget(InterfaceID.HpbarHud.CREATURE_NAME);
	}

	/** Lot T5, X8: the top bar shows the theme without the tracker; only the world's guard and the switch stop it. */
	@Test
	public void theTopBarNoLongerNeedsTheTracker()
	{
		final Settings settings = new Settings();
		final BossBarOverlay[] made = new BossBarOverlay[1];

		rendered(settings, stubPlugin(true, true), made);
		assertEquals("(a)", 234, made[0].frame.health);
		assertEquals("(a)", 23, made[0].frame.chip);

		BufferedImage image = rendered(settings, stubPlugin(true, false), made);
		final BarFrame f = made[0].frame;
		assertEquals("(b)", 234, f.health);
		assertEquals("(b)", 0, f.chip);
		assertEquals("(b)", 0, f.unsure);
		assertFalse("(b)", f.kill);
		assertTrue("(b) the name", count(image, 46, 32, 80, 46, 0xFFFF981F) > 0);

		for (boolean active : new boolean[]{true, false})
		{
			image = rendered(settings, stubPlugin(false, active), made);
			assertEquals("(c)", 0, made[0].frame.health);
			assertUnchanged("(c) " + active, image);
		}

		settings.healthBar = false;
		image = rendered(settings, stubPlugin(true, true), made);
		assertEquals("(d)", 0, made[0].frame.health);
		assertUnchanged("(d)", image);
		settings.healthBar = true;

		settings.theme = BarThemeChoice.GAME;
		image = rendered(settings, stubPlugin(true, false), made);
		assertEquals("(e)", 0, made[0].frame.health);
		assertUnchanged("(e)", image);

		image = rendered(settings, stubPlugin(true, false), made);
		assertEquals("(f)", 0, made[0].frame.health);
		assertUnchanged("(f)", image);

		rendered(settings, stubPlugin(true, true), made);
		assertEquals("(g)", 234, made[0].frame.health);
		assertEquals("(g)", 23, made[0].frame.chip);

		settings.boss = BossThemeChoice.DRAGON;
		rendered(settings, stubPlugin(true, false), made);
		assertEquals("(h)", 222, made[0].frame.health);
		assertEquals("(h)", 0, made[0].frame.chip);
	}
}
