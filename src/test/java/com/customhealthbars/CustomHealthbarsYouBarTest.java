package com.customhealthbars;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

/** The bar over the player's own character: "Your bar's theme". */
public class CustomHealthbarsYouBarTest
{
	private static final int W = 480;
	private static final int H = 300;
	private static final int GROUND = 0xFF202020;
	/** Where the game's own bar of the player stands by the camera set up here: its left and top. */
	private static final int X = 225;
	private static final int Y = 148;
	private static final BarThemeChoice[] THEMES = {BarThemeChoice.DRAGON, BarThemeChoice.STARRY_SKY};

	private Client client;
	private Player me;
	private CustomHealthbarsPlugin plugin;
	private final int[] frame = new int[W * H];
	private int real = 99;
	private int boosted = 99;

	/** What the settings answer. */
	private static final class Settings implements CustomHealthbarsConfig
	{
		BarThemeChoice you = BarThemeChoice.DRAGON;
		BarThemeChoice monsters = BarThemeChoice.GAME;
		BarSize size = BarSize.GAME;
		BarNumber number = BarNumber.OFF;
		boolean healthBar = true;
		boolean still = true;

		@Override
		public BarThemeChoice youTheme()
		{
			return you;
		}

		@Override
		public BarThemeChoice barTheme()
		{
			return monsters;
		}

		@Override
		public String barTweaks()
		{
			return "glow=off";
		}

		@Override
		public BarSize barSize()
		{
			return size;
		}

		@Override
		public BarNumber barNumber()
		{
			return number;
		}

		@Override
		public boolean healthBar()
		{
			return healthBar;
		}

		@Override
		public boolean reduceMotion()
		{
			return still;
		}
	}

	private final Settings settings = new Settings();

	@Before
	public void game()
	{
		Engine.use(EngineThemeTest.GSON);
		client = Mockito.mock(Client.class);
		me = Mockito.mock(Player.class);
		plugin = Mockito.mock(CustomHealthbarsPlugin.class);
		when(plugin.youAllowed()).thenReturn(true);
		final WorldView wv = Mockito.mock(WorldView.class);
		when(wv.getTileSettings()).thenReturn(new byte[4][104][104]);
		when(client.getWorldView(0)).thenReturn(wv);
		when(client.getLocalPlayer()).thenReturn(me);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(me.getWorldView()).thenReturn(wv);
		when(me.getLocalLocation()).thenReturn(new LocalPoint(6400, 6400, 0));
		when(me.getLogicalHeight()).thenReturn(100);
		shows(30);
		when(client.getRealSkillLevel(Skill.HITPOINTS)).thenAnswer(call -> real);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenAnswer(call -> boosted);
		// the camera: the player 1000 ahead, the bar's anchor in the middle of the view, (240, 150)
		when(client.getCameraX()).thenReturn(6400);
		when(client.getCameraY()).thenReturn(5400);
		when(client.getCameraZ()).thenReturn(-116);
		when(client.getScale()).thenReturn(1000);
		when(client.getViewportWidth()).thenReturn(W);
		when(client.getViewportHeight()).thenReturn(H);
		final BufferProvider provider = Mockito.mock(BufferProvider.class);
		when(provider.getPixels()).thenReturn(frame);
		when(provider.getWidth()).thenReturn(W);
		when(provider.getHeight()).thenReturn(H);
		when(client.getBufferProvider()).thenReturn(provider);
	}

	private void shows(int ratio)
	{
		when(me.getHealthRatio()).thenReturn(ratio);
		when(me.getHealthScale()).thenReturn(ratio < 0 ? -1 : 30);
	}

	/** A game bar of 30 x 5 in the frame the search reads. */
	private void gameBar(int x, int y, int green)
	{
		for (int r = 0; r < 5; r++)
		{
			for (int c = 0; c < 30; c++)
			{
				frame[(y + r) * W + x + c] = c < green ? 0x00FF00 : 0xFF0000;
			}
		}
	}

	private BarOverlay overlay()
	{
		return new BarOverlay(client, plugin, settings);
	}

	private static BufferedImage ground()
	{
		final BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE);
		final Graphics2D g = image.createGraphics();
		g.setColor(new Color(GROUND));
		g.fillRect(0, 0, W, H);
		g.dispose();
		return image;
	}

	private static BufferedImage rendered(BarOverlay overlay)
	{
		final BufferedImage image = ground();
		final Graphics2D g = image.createGraphics();
		overlay.render(g);
		g.dispose();
		return image;
	}

	/** One frame of the player's bar alone at a chosen time. */
	private BufferedImage at(BarOverlay overlay, long now)
	{
		final BufferedImage image = ground();
		final Graphics2D g = image.createGraphics();
		overlay.you.place(frame, W, H, now, settings.still);
		overlay.you.paint(g);
		g.dispose();
		return image;
	}

	private static int drawn(BufferedImage image, int x, int y, int w, int h)
	{
		int n = 0;
		for (int p : image.getRGB(x, y, w, h, null, 0, w))
		{
			n += p == GROUND ? 0 : 1;
		}
		return n;
	}

	private static int drawn(BufferedImage image)
	{
		return drawn(image, 0, 0, W, H);
	}

	@Test
	public void theDefaultIsTheGamesOwnBarAndDrawsNotOnePixel()
	{
		assertEquals(BarThemeChoice.GAME, new CustomHealthbarsConfig()
		{
		}.youTheme());
		settings.you = BarThemeChoice.GAME;
		gameBar(X, Y, 20);
		final BarOverlay overlay = overlay();
		assertEquals(0, drawn(rendered(overlay)));
		assertNull(overlay.you.spot);
	}

	@Test
	public void aThemeCoversTheGamesBarWhereItStands()
	{
		for (BarThemeChoice theme : THEMES)
		{
			settings.you = theme;
			Arrays.fill(frame, 0);
			final BarOverlay overlay = overlay();
			assertEquals(theme + " at the anchor", 150, drawn(rendered(overlay), X, Y, 30, 5));
			assertEquals(theme.toString(), Arrays.asList(X, Y), Arrays.asList(overlay.you.spot.x, overlay.you.spot.y));
			gameBar(X + 3, Y + 2, 30);
			final BufferedImage image = rendered(overlay);
			assertEquals(theme + " on the game's bar", Arrays.asList(X + 3, Y + 2),
				Arrays.asList(overlay.you.spot.x, overlay.you.spot.y));
			assertEquals(theme.toString(), 150, drawn(image, X + 3, Y + 2, 30, 5));
		}
	}

	@Test
	public void itFollowsTheBoostedAndTheRealHitpoints()
	{
		settings.number = BarNumber.HP_AND_MAX;
		for (BarThemeChoice theme : THEMES)
		{
			settings.you = theme;
			real = 99;
			boosted = 99;
			final BarOverlay overlay = overlay();
			rendered(overlay);
			final BarSpot spot = overlay.you.spot;
			final int full = spot.frame.health;
			assertEquals(theme.toString(), spot.skin.inner, full);
			boosted = 33;
			rendered(overlay);
			assertEquals("33/99", spot.text);
			assertEquals(theme.toString(), full / 3.0, spot.frame.health, 1.0);
			assertEquals("nothing on its way", 0, spot.frame.chip + spot.frame.unsure);
			assertFalse("never a kill shot", spot.frame.kill);
			boosted = 120;
			rendered(overlay);
			assertEquals("a boost stops at the max", "99/99", spot.text);
			real = 50;
			boosted = 25;
			rendered(overlay);
			assertEquals("25/50", spot.text);
			real = 60;
			rendered(overlay);
			assertEquals("a level alone", "25/60", spot.text);
			real = 50;
			boosted = -1;
			rendered(overlay);
			assertEquals("0/50", spot.text);
			real = 0;
			assertEquals("levels not read yet", 0, drawn(rendered(overlay)));
		}
	}

	@Test
	public void anotherPlayersBarIsNeverTouched()
	{
		gameBar(X, Y, 20);
		gameBar(60, 60, 20);
		final BarOverlay overlay = overlay();
		final BufferedImage mine = rendered(overlay);
		assertTrue(drawn(mine, X, Y, 30, 5) > 0);
		assertEquals(0, drawn(mine, 40, 40, 80, 50));
		// only the other player's bar shows: nothing at all
		shows(-1);
		final BarOverlay fresh = overlay();
		assertEquals(0, drawn(rendered(fresh)));
		Mockito.verify(client, Mockito.never()).getPlayers();
	}

	@Test
	public void itHidesWhenTheGamesBarIsGone()
	{
		settings.still = false;
		final BarOverlay overlay = overlay();
		assertTrue(drawn(at(overlay, 1000L)) > 0);
		shows(-1);
		assertTrue("fading", drawn(at(overlay, 2000L)) > 0);
		assertEquals(0, drawn(at(overlay, 2400L)));
		assertNull(overlay.you.spot);
		// a change of health with no game bar opens nothing
		boosted = 60;
		assertEquals(0, drawn(at(overlay, 3000L)));
		assertEquals(0, drawn(at(overlay, 3100L)));
		boosted = 80;
		assertEquals(0, drawn(at(overlay, 3200L)));
		assertNull(overlay.you.spot);

		// the next bar trails the hit that opened it, and only that
		boosted = 50;
		shows(15);
		at(overlay, 4000L);
		final BarSpot spot = overlay.you.spot;
		assertEquals("from 80 to 50", spot.skin.inner * 30 / 99.0, spot.frame.trail, 1.0);

		// with "Reduce motion" it goes at once
		settings.still = true;
		at(overlay, 5000L);
		shows(-1);
		assertEquals(0, drawn(at(overlay, 5001L)));
	}

	@Test
	public void theHealthBarSwitchAndTheGuardsApply()
	{
		final BarOverlay overlay = overlay();
		// no monster bar is allowed (not active): the player's own still shows
		assertFalse(plugin.barsAllowed());
		assertTrue(drawn(rendered(overlay)) > 0);
		settings.healthBar = false;
		assertEquals(0, drawn(rendered(overlay)));
		assertNull(overlay.you.spot);
		settings.healthBar = true;
		when(plugin.youAllowed()).thenReturn(false);
		assertEquals(0, drawn(rendered(overlay)));
		when(plugin.youAllowed()).thenReturn(true);
		rendered(overlay);
		assertNotNull(overlay.you.spot);
		overlay.reset();
		assertNull(overlay.you.spot);
		when(client.getLocalPlayer()).thenReturn(null);
		assertEquals(0, drawn(rendered(overlay)));
	}

	@Test
	public void itTakesItsOwnThemeAndTheSizeButNoTweaks()
	{
		settings.monsters = BarThemeChoice.FROST;
		settings.size = BarSize.LARGE;
		final BarOverlay overlay = overlay();
		rendered(overlay);
		final BarSpot spot = overlay.you.spot;
		assertTrue("its own theme, untweaked",
			spot.skin.isFor(BarThemes.DRAGON, spot.skin.chipRgb, 30, 5, BarSize.LARGE));
		assertEquals("the monsters' theme is theirs", BarTweaks.parse("glow=off").apply(BarThemes.FROST), overlay.theme);
		settings.you = BarThemeChoice.GAME;
		assertEquals(0, drawn(rendered(overlay)));
		settings.you = BarThemeChoice.GILDED;
		rendered(overlay);
		assertTrue(overlay.you.spot.skin.isFor(BarThemes.GILDED, overlay.you.spot.skin.chipRgb, 30, 5, BarSize.LARGE));
	}

	@Test
	public void aSteadyFrameKeepsEverything()
	{
		for (BarThemeChoice theme : THEMES)
		{
			settings.you = theme;
			settings.still = false;
			final BarOverlay overlay = overlay();
			at(overlay, 1000L);
			final BarSpot spot = overlay.you.spot;
			final BarValues values = spot.state.bar;
			final BarSkin skin = spot.skin;
			final SmallBar bar = spot.small;
			for (long now = 1016L; now < 2000L; now += 16L)
			{
				at(overlay, now);
				assertSame(spot, overlay.you.spot);
				assertSame(values, spot.state.bar);
				assertSame(skin, spot.skin);
				assertSame(bar, spot.small);
			}
			if (bar != null)
			{
				assertTrue(theme + ": " + bar.composes(), bar.composes() <= 1 + 1000 / 40);
			}
		}
	}

	@Test
	public void testBarsShowTheYouBarOnlyWithATheme()
	{
		when(plugin.testBars()).thenReturn(true);
		when(plugin.youAllowed()).thenReturn(false);
		when(client.getCanvasWidth()).thenReturn(765);
		final BarOverlay overlay = overlay();
		settings.you = BarThemeChoice.GAME;
		final BufferedImage game = rendered(overlay);
		assertFalse(overlay.demo.youSpot.draw);
		settings.you = BarThemeChoice.DRAGON;
		final BufferedImage image = rendered(overlay);
		final BarSpot sample = overlay.demo.youSpot;
		assertTrue(sample.draw);
		assertTrue(sample.skin.isFor(BarThemes.DRAGON, sample.skin.chipRgb, 30, 5, BarSize.GAME));
		assertTrue("under the three monsters", sample.y > overlay.demo.spots[2].y);
		assertTrue(drawn(image, sample.x, sample.y, 30, 5) > 0);
		assertTrue("the word You", drawn(image, sample.x - 45, sample.y - 6, 30, 16) > 0);
		assertEquals("not a word with Game", 0, drawn(game, sample.x - 45, sample.y - 6, 30, 16));
	}
}
