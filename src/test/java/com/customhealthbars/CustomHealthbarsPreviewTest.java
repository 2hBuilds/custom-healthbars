package com.customhealthbars;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import net.runelite.api.Client;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * The panel card's pictures and the sample bars on the game screen, drawn by the plugin's own bar code. The numbers
 * are the plan page's (lot T3), found from the engine's geometry; {@code chip} is the damage colour.
 */
public class CustomHealthbarsPreviewTest
{
	private static final int CHIP = 0x2F6BFF;
	private static final BarThemeChoice[] ALL = BarThemeChoice.values();

	private static String hex(int argb)
	{
		return Integer.toHexString(argb);
	}

	/** The 2 x 2 block at (x, y): all four pixels equal, and which colour. */
	private static int block(BufferedImage image, int x, int y)
	{
		final int first = image.getRGB(2 * x, 2 * y);
		assertEquals("block (" + x + ", " + y + ") right", hex(first), hex(image.getRGB(2 * x + 1, 2 * y)));
		assertEquals("block (" + x + ", " + y + ") under", hex(first), hex(image.getRGB(2 * x, 2 * y + 1)));
		assertEquals("block (" + x + ", " + y + ") corner", hex(first), hex(image.getRGB(2 * x + 1, 2 * y + 1)));
		return first;
	}

	private static final BarValues STATE = BarValues.of(2500, 1827, 180, 180, 0, false);

	private static BossBarOverlay overlay(BarThemeChoice choice)
	{
		return new BossBarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), new CustomHealthbarsConfig()
		{
			@Override
			public BarThemeChoice barTheme()
			{
				return choice;
			}
		});
	}

	/** The picture themes are loaded with the client's Gson, as startUp does. */
	@Before
	public void engine()
	{
		Engine.use(EngineThemeTest.GSON);
	}

	@Test
	public void aTileIsTheThemesBarTwiceAsLarge()
	{
		final int[][] sizes = {{76, 26}, {80, 30}, {92, 30}, {92, 30}, {92, 30}, {80, 30}, {80, 30}, {80, 30}, {92, 30},
			{92, 30}, {76, 26}, {96, 22}, {91, 26}, {96, 26}};
		// Game, Runestone, Gilded, Dragon, Crosshair, Candy Pink, Frost, Grim Iron, Neon Synth, Royal, Minimal; lot G3b:
		// Stained glass (its boss tile: the 330 picture at a quarter with the pad; the monster tab's is monsterTile); lot
		// S3b: Starry sky (its boss tile); lot E4: Inferno (its boss tile)
		for (int i = 0; i < ALL.length; i++)
		{
			final BufferedImage tile = BarPreview.tile(ALL[i].theme, CHIP);
			assertEquals(ALL[i] + " wide", sizes[i][0], tile.getWidth());
			assertEquals(ALL[i] + " high", sizes[i][1], tile.getHeight());
		}
		final BarSkin dragon = BarSkin.build(BarThemes.DRAGON, CHIP, 30, 5, BarSize.GAME);
		final BufferedImage tile = BarPreview.tile(BarThemes.DRAGON, CHIP);
		for (int r = 0; r <= 4; r++)
		{
			for (int c = 0; c <= 13; c++)
			{
				assertEquals("health " + c + "," + r, hex(dragon.health.getRGB(c, r)), hex(block(tile, 8 + c, 5 + r)));
			}
			for (int c = 15; c <= 19; c++)
			{
				assertEquals("chip " + c + "," + r, hex(dragon.chip.getRGB(c, r)), hex(block(tile, 8 + c, 5 + r)));
			}
		}
		final BufferedImage game = BarPreview.tile(BarThemes.GAME, CHIP);
		assertEquals("FF00FF00", hex(block(game, 4 + 5, 4 + 2)).toUpperCase());
		assertEquals("FF2F6BFF", hex(block(game, 4 + 16, 6)).toUpperCase());
		assertEquals("FFFF0000", hex(block(game, 4 + 25, 6)).toUpperCase());
		assertEquals("FF282828", hex(block(game, 0, 0)).toUpperCase());
	}

	/** The Boss bar tab's picture: a hit on its way and a kill shot, each a plaque of its own. */
	@Test
	public void theBossPreviewShowsTwoStates()
	{
		final BufferedImage image = BarPreview.bosses(overlay(BarThemeChoice.GAME), BarThemes.GAME, CHIP);
		assertEquals(193, image.getWidth());
		assertEquals(2 * 84, image.getHeight());
		final int[] blue = new int[2];
		final int[] green = new int[2];
		for (int k = 0; k < 2; k++)
		{
			for (int x = 0; x < 193; x++)
			{
				final int p = image.getRGB(x, 84 * k + 26 + 20 + 7);
				blue[k] += (p & 255) > 200 ? 1 : 0;
				green[k] += (p >> 8 & 255) > 150 && (p & 255) < 100 ? 1 : 0;
			}
		}
		assertTrue("the hit's part " + blue[0], blue[0] > 25 && green[0] > 50);
		assertTrue("the kill shot is all of the health: " + blue[1], blue[1] > 35 && green[1] == 0);
	}

	@Test
	public void thePreviewShowsTwoStates()
	{
		final BufferedImage dragon = BarPreview.states(BarThemes.DRAGON, CHIP, BarSize.LARGE);
		assertEquals(168, dragon.getWidth());
		assertEquals(132, dragon.getHeight());
		assertEquals("three times as large where it fits", 168, BarPreview.states(BarThemes.CANDY_PINK, CHIP, BarSize.MEDIUM).getWidth());
		assertEquals(162, BarPreview.states(BarThemes.CANDY_PINK, CHIP, BarSize.MEDIUM).getHeight());
		final BufferedImage game = BarPreview.states(BarThemes.GAME, CHIP, BarSize.GAME);
		assertEquals(138, game.getWidth());
		assertEquals(126, game.getHeight());

		final BarSkin skin = BarSkin.build(BarThemes.DRAGON, CHIP, 30, 5, BarSize.LARGE);
		assertEquals(17, skin.inX);
		for (int k = 0; k < 2; k++)
		{
			final int want = k == 1 ? skin.chip.getRGB(0, 4) : skin.health.getRGB(0, 4);
			assertEquals("cell " + k, hex(want), hex(block(dragon, 8 + 17, 33 * k + 8 + 4 + 4)));
		}
		final int kill = 0xFFAAD2FF;
		for (int y = 0; y < dragon.getHeight(); y++)
		{
			boolean seen = false;
			for (int x = 0; x < dragon.getWidth(); x++)
			{
				seen |= dragon.getRGB(x, y) == kill;
			}
			assertTrue("the kill edge only from row 66 (row " + y + ")", y >= 66 || !seen);
		}
		boolean second = false;
		for (int y = 66; y < 132; y++)
		{
			for (int x = 0; x < 168; x++)
			{
				second |= dragon.getRGB(x, y) == kill;
			}
		}
		assertTrue("the kill edge in the second cell", second);

		assertFalse(Arrays.equals(game.getRGB(0, 0, 138, 63, null, 0, 138), game.getRGB(0, 63, 138, 63, null, 0, 138)));
	}

	@Test
	public void thePlaquePreviewFitsTheCard()
	{
		for (BarThemeChoice choice : ALL)
		{
			final BossBarOverlay overlay = overlay(choice);
			final BufferedImage one = BarPreview.plaque(overlay, choice.theme, CHIP, STATE);
			final BufferedImage two = BarPreview.plaque(overlay, choice.theme, CHIP, STATE);
			assertEquals(choice + " wide", 193, one.getWidth());
			assertEquals(choice + " high", 84, one.getHeight());
			assertArrayEquals(choice + " twice", one.getRGB(0, 0, 193, 84, null, 0, 193),
				two.getRGB(0, 0, 193, 84, null, 0, 193));
		}
		final BufferedImage dragon = BarPreview.plaque(overlay(BarThemeChoice.DRAGON), BarThemes.DRAGON, CHIP, STATE);
		assertEquals("FFD2402E", hex(dragon.getRGB(24, 26)).toUpperCase());
		boolean name = false;
		for (int y = 0; y < 84; y++)
		{
			for (int x = 0; x < 193; x++)
			{
				name |= dragon.getRGB(x, y) == 0xFFFFD08A;
			}
		}
		assertTrue("the name's colour", name);
		final BufferedImage rune = BarPreview.plaque(overlay(BarThemeChoice.RUNESTONE), BarThemes.RUNESTONE, CHIP, STATE);
		assertEquals("FF978C7A", hex(rune.getRGB(21, 26)).toUpperCase());
		final BufferedImage game = BarPreview.plaque(overlay(BarThemeChoice.GAME), BarThemes.GAME, CHIP, STATE);
		assertEquals("FF00C800", hex(game.getRGB(26, 54)).toUpperCase());
		assertEquals("FF2F6BFF", hex(game.getRGB(26 + 95, 54)).toUpperCase());
		assertEquals("FFC80000", hex(game.getRGB(26 + 120, 54)).toUpperCase());
		assertEquals("FF282828", hex(game.getRGB(26, 45)).toUpperCase());
	}

	/** The sample bars of a theme and size, with "Reduce motion" off. */
	private static BarOverlay bars(BarThemeChoice theme, BarSize size)
	{
		return new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), new CustomHealthbarsConfig()
		{
			@Override
			public BarThemeChoice barTheme()
			{
				return theme;
			}

			@Override
			public BarSize barSize()
			{
				return size;
			}
		});
	}

	@Test
	public void theDemoDrawsAPlaqueAndThreeBars()
	{
		final BarOverlay bars = bars(BarThemeChoice.DRAGON, BarSize.MEDIUM);
		final int[] box = {95, 87, 330};
		final BufferedImage canvas = canvas();
		Graphics2D g = canvas.createGraphics();
		bars.demo.draw(g, bars, box, 0, 480, 1000L, true);
		g.dispose();
		final BarSkin top = BarSkin.top(BarThemes.DRAGON, CHIP, 330);
		for (int c = 0; c < 10; c++)
		{
			assertEquals("column " + c, hex(top.health.getRGB(c, 8)), hex(canvas.getRGB(116 + c, 115)));
		}
		final BarSkin skin = bars.demo.spots[0].skin;
		for (int k = 0; k < 3; k++)
		{
			// the sample monsters: 30 wide, centred on the box, 90 under its top and 30 apart
			final BarSpot spot = bars.demo.spots[k];
			assertEquals(245, spot.x);
			assertEquals(177 + 30 * k, spot.y);
			assertEquals("bar " + k, hex(skin.health.getRGB(0, 3)),
				hex(canvas.getRGB(spot.x - skin.left + skin.inX, spot.y - skin.top + skin.inY + 3)));
		}
		g = canvas.createGraphics();
		bars.demo.draw(g, bars, box, 0, 480, 1040L, true);
		g.dispose();
		assertSame("the skin is kept", skin, bars.demo.spots[0].skin);

		// the Game theme: the sample of the game's own strip and bars, in the game's colours
		final BarOverlay game = bars(BarThemeChoice.GAME, BarSize.GAME);
		final BufferedImage plain = canvas();
		g = plain.createGraphics();
		game.demo.draw(g, game, box, 0, 480, 1000L, true);
		g.dispose();
		assertEquals("FF00C800", hex(plain.getRGB(101, 108)).toUpperCase());
		assertEquals("FF00C800", hex(plain.getRGB(245, 179)).toUpperCase());
		assertEquals("FFC80000", hex(plain.getRGB(274, 179)).toUpperCase());
	}

	/** The places measured in the recordings, and the two widths taken between them. */
	@Test
	public void theSampleBossBarStandsWhereTheGamesWould()
	{
		assertArrayEquals(new int[]{160, 29, 200}, BarDemo.place(false, 765));
		assertArrayEquals(new int[]{157, 25, 200}, BarDemo.place(true, 765));
		assertArrayEquals(new int[]{358, 25, 330}, BarDemo.place(true, 1298));
		assertArrayEquals(new int[]{370, 25, 330}, BarDemo.place(true, 1321));
		assertArrayEquals(new int[]{224, 25, 200}, BarDemo.place(true, 899));
		assertArrayEquals(new int[]{159, 25, 330}, BarDemo.place(true, 900));
	}

	@Test
	public void theLoopReachesItsFiveStatesAndStartsAgain()
	{
		final BarOverlay bars = bars(BarThemeChoice.DRAGON, BarSize.MEDIUM);
		final BufferedImage canvas = canvas();
		final Graphics2D g = canvas.createGraphics();
		final long[] at = {0, 2000, 3500, 5500, 8000, 10_000};
		final int[] state = {BarDemo.IDLE, BarDemo.COMING, BarDemo.LANDED, BarDemo.KILL, BarDemo.END, BarDemo.IDLE};
		for (int i = 0; i < at.length; i++)
		{
			bars.demo.draw(g, bars, new int[]{75, 25, 330}, 0, 480, 700L + at[i], false);
			assertEquals("at " + at[i], state[i], bars.demo.state);
			final BarValues v = bars.demo.spots[0].state.bar;
			assertEquals("at " + at[i], state[i] == BarDemo.COMING ? 30 : state[i] == BarDemo.KILL ? 42 : 0, v.sure);
			assertEquals("at " + at[i], state[i] == BarDemo.KILL, v.kill);
		}
		assertEquals(72, bars.demo.spots[0].state.bar.hp);
		// switched off and on again, the loop starts from idle
		bars.demo.draw(g, bars, new int[]{75, 25, 330}, 0, 480, 4000L, false);
		bars.demo.stop();
		bars.demo.draw(g, bars, new int[]{75, 25, 330}, 0, 480, 7000L, false);
		g.dispose();
		assertEquals(BarDemo.IDLE, bars.demo.state);
	}

	/** The middle monster's coming hit is partly unsure, the others' is not; the boss bar is gone before the next round. */
	@Test
	public void theLoopShowsAnUnsureHitAndEndsWithNoBossBar()
	{
		final BarOverlay bars = bars(BarThemeChoice.GAME, BarSize.GAME);
		final int[] box = {75, 25, 330};
		final Graphics2D none = canvas().createGraphics();
		bars.demo.draw(none, bars, box, 0, 480, 0L, false);
		bars.demo.draw(none, bars, box, 0, 480, 2500L, false);
		none.dispose();
		assertEquals(0, bars.demo.spots[0].state.bar.unsure);
		assertTrue(bars.demo.spots[1].state.bar.unsure > 0);
		assertEquals(0, bars.demo.spots[2].state.bar.unsure);
		for (long t : new long[]{8900L, 9500L})
		{
			final BufferedImage shot = canvas();
			final Graphics2D g = shot.createGraphics();
			bars.demo.draw(g, bars, box, 0, 480, t, false);
			g.dispose();
			assertEquals("at " + t, t < 9000L, !same(shot.getSubimage(0, 0, 480, 80), canvas().getSubimage(0, 0, 480, 80)));
		}
	}

	/** Two moments just after the hit lands: they differ while the trail drains, and not with "Reduce motion". */
	@Test
	public void reduceMotionChangesTheStatesWithoutAnimation()
	{
		for (boolean still : new boolean[]{false, true})
		{
			final BarOverlay bars = bars(BarThemeChoice.DRAGON, BarSize.MEDIUM);
			final long[] at = {0, 2000, 3500, 3900};
			final BufferedImage[] shots = new BufferedImage[at.length];
			for (int i = 0; i < at.length; i++)
			{
				shots[i] = canvas();
				final Graphics2D g = shots[i].createGraphics();
				bars.demo.draw(g, bars, new int[]{75, 25, 330}, 0, 480, at[i], still);
				g.dispose();
			}
			assertFalse("still " + still + ": the states change", same(shots[1], shots[2]));
			assertEquals("still " + still, still, same(shots[2], shots[3]));
		}
	}

	private static boolean same(BufferedImage a, BufferedImage b)
	{
		return Arrays.equals(a.getRGB(0, 0, a.getWidth(), a.getHeight(), null, 0, a.getWidth()),
			b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth()));
	}

	@Test
	public void thePlaquePreviewIsCentredOnItsFrame()
	{
		final BossBarOverlay overlay = overlay(BarThemeChoice.DRAGON);
		final BufferedImage image = BarPreview.plaque(overlay, BarThemes.DRAGON, CHIP, STATE);
		final BarSkin top = BarSkin.top(BarThemes.DRAGON, CHIP, 150);
		for (int c = 0; c < 10; c++)
		{
			assertEquals("column " + c, hex(top.health.getRGB(c, 8)), hex(image.getRGB(45 + c, 54)));
		}
		assertTrue(overlay.skin.isForTop(BarThemes.DRAGON, CHIP, 150));
	}

	@Test
	public void twoPreviewsOnOneOverlayDoNotLeak()
	{
		final BarThemeChoice[] choice = {BarThemeChoice.DRAGON};
		final BossBarOverlay shared = new BossBarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(),
			new CustomHealthbarsConfig()
			{
				@Override
				public BarThemeChoice barTheme()
				{
					return choice[0];
				}
			});
		BarPreview.plaque(shared, BarThemes.DRAGON, CHIP, STATE);
		choice[0] = BarThemeChoice.NEON_SYNTH;
		final BufferedImage second = BarPreview.plaque(shared, BarThemes.NEON_SYNTH, CHIP, STATE);
		final BufferedImage fresh = BarPreview.plaque(overlay(BarThemeChoice.NEON_SYNTH), BarThemes.NEON_SYNTH, CHIP, STATE);
		assertArrayEquals(fresh.getRGB(0, 0, 193, 84, null, 0, 193), second.getRGB(0, 0, 193, 84, null, 0, 193));
	}

	/** Lot T5, X9 (R2): the tiles and the states picture carry the damage colour. */
	@Test
	public void theTilesAndStatesUseTheDamageColour()
	{
		final BarTheme orange = BarTweaks.NONE.withDamage(0xFF8800).apply(BarThemes.RUNESTONE);
		final BarSkin s = BarSkin.build(orange, 0xFF8800, 30, 5, BarSize.GAME);
		assertEquals("FFEC7E00", hex(s.chip.getRGB(0, 2)).toUpperCase());
		final BufferedImage tile = BarPreview.tile(orange, 0xFF8800);
		for (int c = 16; c <= 19; c++)
		{
			for (int r = 0; r <= 4; r++)
			{
				assertEquals("chip " + c + "," + r, hex(s.chip.getRGB(c, r)), hex(block(tile, 4 + s.inX + c, 4 + s.inY + r)));
			}
		}
		assertEquals("FFFF8800", hex(block(BarPreview.tile(BarThemes.GAME, 0xFF8800), 4 + 16, 6)).toUpperCase());
		final BufferedImage states = BarPreview.states(BarTweaks.parse("damage=FF8800").apply(BarThemes.DRAGON), 0xFF8800,
			BarSize.LARGE);
		assertEquals("FFF18000", hex(block(states, 8 + 17, 33 + 8 + 4 + 4)).toUpperCase());
	}

	/** Lot T5, X10: "Test bars" draws its plaque in the boss bar's look, its bars in the monsters'. */
	@Test
	public void theDemoDrawsTheBossLook()
	{
		final int[] box = {95, 87, 330};
		final BarOverlay dragonBoss = looks(BarThemeChoice.GAME, BossThemeChoice.DRAGON);
		BufferedImage canvas = canvas();
		Graphics2D g = canvas.createGraphics();
		dragonBoss.demo.draw(g, dragonBoss, box, 0, 480, 1000L, true);
		g.dispose();
		assertEquals(hex(BarSkin.top(BarThemes.DRAGON, CHIP, 330).health.getRGB(0, 8)), hex(canvas.getRGB(116, 115)));
		assertEquals("FF00C800", hex(canvas.getRGB(245, 179)).toUpperCase());

		final BarOverlay gameBoss = looks(BarThemeChoice.DRAGON, BossThemeChoice.GAME);
		canvas = canvas();
		g = canvas.createGraphics();
		gameBoss.demo.draw(g, gameBoss, box, 0, 480, 1000L, true);
		g.dispose();
		assertEquals("the game's own strip", "FF00C800", hex(canvas.getRGB(101, 108)).toUpperCase());
		assertEquals("no plaque", "ff202020", hex(canvas.getRGB(96, 90)));
		final BarSpot spot = gameBoss.demo.spots[0];
		assertEquals(hex(spot.skin.health.getRGB(0, 3)),
			hex(canvas.getRGB(spot.x - spot.skin.left + spot.skin.inX, spot.y - spot.skin.top + spot.skin.inY + 3)));
	}

	private static BarOverlay looks(BarThemeChoice monsters, BossThemeChoice boss)
	{
		return new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), new CustomHealthbarsConfig()
		{
			@Override
			public BarThemeChoice barTheme()
			{
				return monsters;
			}

			@Override
			public BossThemeChoice bossTheme()
			{
				return boss;
			}
		});
	}

	private static BufferedImage canvas()
	{
		final BufferedImage image = new BufferedImage(480, 300, BufferedImage.TYPE_INT_ARGB_PRE);
		final Graphics2D g = image.createGraphics();
		g.setColor(new java.awt.Color(0x202020));
		g.fillRect(0, 0, 480, 300);
		g.dispose();
		return image;
	}
}
