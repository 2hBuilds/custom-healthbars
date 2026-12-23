package com.customhealthbars;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import net.runelite.api.Client;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static com.customhealthbars.EnginePlugTest.DAMAGE;
import static com.customhealthbars.EnginePlugTest.MONSTER;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Lot E2: the plug between the engine and the monster bars' overlay, for the glass and the Starry sky. */
public class EnginePlugMonsterTest
{
	@Before
	public void engine()
	{
		Engine.use(EngineThemeTest.GSON);
	}

	private static BarOverlay monsters(EnginePlugTest.Settings s)
	{
		return new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), s);
	}

	// ---- 9: monster bars ----------------------------------------------------------------------------------------------

	static SmallArt small(BarThemeChoice c, int w, int ih)
	{
		final SmallArt art = SmallArt.of(c.theme.picture, w, ih, DAMAGE);
		assertNotNull(c + " " + w + "x" + ih, art);
		return art;
	}

	/** A fresh painter's still picture of a state. */
	static int[] still(SmallArt art, int health, int chip, int unsure, boolean kill)
	{
		final SmallBar bar = art.bar();
		bar.frame(0L, health, chip, unsure, kill, 100, EngineMath.NEVER, true);
		return bar.pixels().clone();
	}

	/** A fresh painter's moving picture at an art time, with no hit recorded. */
	private static int[] moving(SmallArt art, long t, int health)
	{
		final SmallBar bar = art.bar();
		bar.frame(t, health, 0, 0, false, 100, EngineMath.NEVER, false);
		return bar.pixels().clone();
	}

	private static BarSpot monster(int hp)
	{
		final DamageTracker.State state = new DamageTracker.State(1L, 100, 100, 0, new HealPeriods());
		state.bar = BarValues.of(100, hp, 0, 0, 0, false);
		return new BarSpot(null, state);
	}

	/** One frame of a spot through the overlay: awake (the game shows its bar of scale), placed, painted. */
	private static void paint(BarOverlay overlay, Graphics2D g, BarSpot spot, int scale, long now, boolean still)
	{
		assertTrue(overlay.awake(spot, scale, 20, now, still));
		spot.x = 60;
		spot.y = 40;
		spot.draw = true;
		overlay.paint(g, spot);
	}

	private static EnginePlugTest.Settings monsterSettings(BarThemeChoice c)
	{
		final EnginePlugTest.Settings s = new EnginePlugTest.Settings();
		s.theme = c;
		s.size = BarSize.MEDIUM;
		return s;
	}

	private static Graphics2D board()
	{
		return new BufferedImage(300, 120, BufferedImage.TYPE_INT_ARGB_PRE).createGraphics();
	}

	@Test
	public void theMonsterCanvasCoversTheGamesBar()
	{
		for (BarThemeChoice c : MONSTER)
		{
			for (int scale : new int[]{30, 60, 120, 160})
			{
				for (BarSize size : BarSize.values())
				{
					final String at = c + " " + scale + " " + size;
					final BarSkin skin = BarSkin.build(c.theme, DAMAGE, scale, 5, size, true);
					final int w = scale + 2 * size.growX;
					final int ih = 5 + 2 * size.growY;
					assertNotNull(at, skin.small);
					assertEquals(at, Arrays.asList(size.growX + 1, size.growY + 1, w + 2, ih + 2, w, ih, 1, 1, 0),
						Arrays.asList(skin.left, skin.top, skin.width, skin.height, skin.inner, skin.innerHeight, skin.inX,
							skin.inY, skin.pad));
					final int[] px = still(skin.small, w, 0, 0, false);
					for (int y = skin.top; y < skin.top + 5; y++)
					{
						for (int x = skin.left; x < skin.left + scale; x++)
						{
							assertEquals(at + " (" + x + ", " + y + ")", 255, px[y * skin.width + x] >>> 24);
						}
					}
				}
			}
		}
	}

	@Test
	public void aQuietMonsterBarKeepsItsPainterAndArrays()
	{
		for (BarThemeChoice c : MONSTER)
		{
			final BarOverlay overlay = monsters(monsterSettings(c));
			final Graphics2D g = board();
			final BarSpot[] spots = new BarSpot[20];
			final SmallBar[] bars = new SmallBar[20];
			final int[][] pixels = new int[20][];
			for (int i = 0; i < spots.length; i++)
			{
				spots[i] = monster(73);
				paint(overlay, g, spots[i], 120, 1000L, false);
				bars[i] = spots[i].small;
				pixels[i] = bars[i].pixels();
				assertEquals(c.toString(), 1, bars[i].composes());
			}
			for (long now = 1016L; now <= 3000L; now += 16L)
			{
				for (int i = 0; i < spots.length; i++)
				{
					paint(overlay, g, spots[i], 120, now, false);
					assertSame(bars[i], spots[i].small);
					assertSame(pixels[i], spots[i].small.pixels());
					// the engine's monster bars animate: at most one compose a 40 ms grid step
					assertTrue(c + ": composes at " + now,
						spots[i].small.composes() <= 1 + (BarMotion.art(now) - BarMotion.art(1000L)) / 40);
				}
			}
			g.dispose();
		}
	}

	@Test
	public void aLandedMonsterHitFadesThenStaysStill()
	{
		for (BarThemeChoice c : MONSTER)
		{
			final BarOverlay overlay = monsters(monsterSettings(c));
			final Graphics2D g = board();
			final BarSpot spot = monster(100);
			paint(overlay, g, spot, 120, 1960L, false);
			spot.state.bar = BarValues.of(100, 62, 0, 0, 0, false);
			paint(overlay, g, spot, 120, 2000L, false);
			paint(overlay, g, spot, 120, 2080L, false);
			final int h = spot.frame.health;
			assertFalse(c + ": fading",
				Arrays.equals(moving(spot.skin.small, BarMotion.art(2080L), h), spot.small.pixels()));
			// the Inferno's lost health goes on cooling after the hit (its theme's age curve), for some 20 s
			final long out = c == BarThemeChoice.INFERNO ? 40000L : 2440L;
			paint(overlay, g, spot, 120, out, false);
			assertArrayEquals(c + ": faded out", moving(spot.skin.small, BarMotion.art(out), h), spot.small.pixels());
			g.dispose();
		}
	}

	@Test
	public void monsterReduceMotionRecordsNothing()
	{
		for (BarThemeChoice c : MONSTER)
		{
			final BarOverlay overlay = monsters(monsterSettings(c));
			final Graphics2D g = board();
			final BarSpot spot = monster(100);
			paint(overlay, g, spot, 120, 1960L, true);
			spot.state.bar = BarValues.of(100, 62, 0, 0, 0, false);
			paint(overlay, g, spot, 120, 2000L, true);
			paint(overlay, g, spot, 120, 2040L, true);
			g.dispose();
			final int h = spot.frame.health;
			final int[] still = still(spot.skin.small, h, 0, 0, false);
			assertArrayEquals(c.toString(), still, spot.small.pixels());
			spot.small.frame(2080L, h, 0, 0, false, 100, EngineMath.NEVER, false);
			assertArrayEquals(c + ": no fade was recorded", moving(spot.skin.small, 2080L, h), spot.small.pixels());
		}
	}

	@Test
	public void aMonsterThemeSwitchMidFadeDropsTheFade()
	{
		for (BarThemeChoice c : MONSTER)
		{
			for (BarThemeChoice gap : new BarThemeChoice[]{BarThemeChoice.FROST,
				c == BarThemeChoice.STAINED_GLASS ? BarThemeChoice.STARRY_SKY : BarThemeChoice.STAINED_GLASS})
			{
				final EnginePlugTest.Settings s = monsterSettings(c);
				final BarOverlay overlay = monsters(s);
				final Graphics2D g = board();
				final BarSpot spot = monster(100);
				paint(overlay, g, spot, 120, 1960L, false);
				spot.state.bar = BarValues.of(100, 62, 0, 0, 0, false);
				paint(overlay, g, spot, 120, 2000L, false);
				paint(overlay, g, spot, 120, 2080L, false);
				final SmallBar first = spot.small;
				s.theme = gap;
				overlay.choose();
				paint(overlay, g, spot, 120, 2100L, false);
				s.theme = c;
				overlay.choose();
				paint(overlay, g, spot, 120, 2150L, false);
				g.dispose();
				assertNotSame(c + " over " + gap, first, spot.small);
				assertArrayEquals(c + " over " + gap + ": no fade carried over",
					moving(spot.skin.small, BarMotion.art(2150L), spot.frame.health), spot.small.pixels());
			}
		}
	}

	@Test
	public void theMonsterNumberSitsOnTheBarsOwnRows()
	{
		for (BarThemeChoice c : MONSTER)
		{
			for (int scale : new int[]{53, 60})
			{
				final BarSkin skin = BarSkin.build(c.theme, DAMAGE, scale, 5, BarSize.MEDIUM, true);
				for (int text : new int[]{6, 8, 11})
				{
					assertEquals(c + " " + scale, 100 + (skin.innerHeight + 2 - text) / 2,
						BarOverlay.numberTop(skin, 100, text));
				}
			}
		}
		final BarSkin dragon = BarSkin.build(BarThemes.DRAGON, DAMAGE, 30, 5, BarSize.LARGE);
		assertEquals("a drawn skin as before", 100 + (dragon.height - 8) / 2, BarOverlay.numberTop(dragon, 100, 8));
	}

	@Test
	public void theLightIsInTheMonsterPaintersKey()
	{
		final SmallBar bar = small(BarThemeChoice.STAINED_GLASS, 60, 7).bar();
		bar.frame(0L, 40, 0, 0, false, 100, EngineMath.NEVER, true);
		final int composes = bar.composes();
		bar.frame(0L, 40, 0, 0, false, 0, EngineMath.NEVER, true);
		assertEquals(composes + 1, bar.composes());
	}

	@Test
	public void theMonsterDamageColourFollowsTheTweak()
	{
		for (BarThemeChoice c : MONSTER)
		{
			final EnginePlugTest.Settings s = monsterSettings(c);
			s.tweaks = "damage=FF4040";
			final BarOverlay overlay = monsters(s);
			final Graphics2D g = board();
			final BarSpot spot = monster(100);
			spot.state.bar = BarValues.of(100, 100, 40, 40, 0, false);
			for (long now = 1000L; now <= 1600L; now += 40L)
			{
				paint(overlay, g, spot, 30, now, true);
			}
			g.dispose();
			final int w = spot.skin.inner;
			final int ih = spot.skin.innerHeight;
			final int[] red = still(SmallArt.of(c.theme.picture, w, ih, 0xFF4040),
				spot.frame.health, spot.frame.chip, spot.frame.unsure, false);
			assertArrayEquals(c.toString(), red, spot.small.pixels());
			assertEquals(c + ": only painted damage ignores the colour", c == BarThemeChoice.STARRY_SKY, Arrays.equals(
				still(small(c, w, ih), spot.frame.health, spot.frame.chip, spot.frame.unsure, false), red));
		}
	}
	@Test
	public void aRefusedThemeLeavesTheMonsterBarInTheGameLookAndSaysWhyOnce()
	{
		final BarThemeChoice c = BarThemeChoice.STAINED_GLASS;
		try
		{
			Engine.refuse("glass", new IllegalStateException("refused for the test"));
			assertEquals(SmallArt.NO_ART, SmallArt.why(c.theme.picture, 30, 5));
			final BarSkins skins = new BarSkins();
			final BarSkin skin = skins.get(c.theme, DAMAGE, 30, 5, BarSize.GAME);
			assertNull(skin.small);
			assertNull(skins.get(c.theme, DAMAGE, 60, 5, BarSize.GAME).small);
			assertEquals("one line for two widths", 1, skins.whyLogs);
			final BarSkin game = BarSkin.build(BarThemes.GAME, DAMAGE, 30, 5, BarSize.GAME);
			assertEquals(Arrays.asList(game.left, game.top, game.width, game.height, game.inner, game.pad),
				Arrays.asList(skin.left, skin.top, skin.width, skin.height, skin.inner, skin.pad));
			assertArrayEquals(argb(game.health), argb(skin.health));
			assertArrayEquals(argb(game.chip), argb(skin.chip));
		}
		finally
		{
			Engine.use(EngineThemeTest.GSON);
		}
		assertNotNull("the refusal is forgotten at the next start", SmallArt.of(c.theme.picture, 30, 5, DAMAGE));
	}

	private static int[] argb(BufferedImage image)
	{
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

}
