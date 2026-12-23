package com.customhealthbars;

import com.google.inject.Guice;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Point;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.NPCManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

/**
 * Lot E4: the settings "Wide bars" and "Boss bar width", and the Inferno on monster bars.
 */
public class EngineSettingsTest
{
	private static final int DAMAGE = 0x2F6BFF;
	private static final BossThemeChoice[] BOSS = {BossThemeChoice.STAINED_GLASS, BossThemeChoice.STARRY_SKY,
		BossThemeChoice.INFERNO};
	/** A canvas of the fixed layout's size, and its game view. */
	private static final int W = 765;
	private static final int H = 503;
	private static final int VIEW_X = 4;
	private static final int VIEW_W = 512;

	@Before
	public void engine()
	{
		Engine.use(EngineThemeTest.GSON);
		Engine.stretch = false;
	}

	@After
	public void asShipped()
	{
		Engine.stretch = false;
	}

	/** The overlays' settings with "Boss bar width" changeable. */
	private static final class Wide extends EnginePlugTest.Settings
	{
		CustomHealthbarsConfig.BossWidth width = CustomHealthbarsConfig.BossWidth.GAME;

		@Override
		public CustomHealthbarsConfig.BossWidth bossWidth()
		{
			return width;
		}
	}

	private static BossBarOverlay overlay(CustomHealthbarsConfig config)
	{
		return new BossBarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), config);
	}

	/** A box with a name, a number and one line of the player's. */
	private static BossHud hud(int x, int w)
	{
		final BossHud hud = new BossHud();
		hud.viewX = VIEW_X;
		hud.viewW = VIEW_W;
		hud.boxX = x;
		hud.boxY = 60;
		hud.boxW = w;
		hud.boxH = 42;
		hud.innerX = x + 5;
		hud.innerY = 80;
		hud.innerW = w - 10;
		hud.innerH = 17;
		hud.hp = 1827;
		hud.max = 2500;
		hud.name = "Boss";
		return hud;
	}

	private static int[] show(BossBarOverlay overlay, BossHud hud, long now, boolean still)
	{
		final BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE);
		final Graphics2D g = image.createGraphics();
		overlay.show(g, null, W, H, hud, now, still);
		g.dispose();
		return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
	}

	@Test
	public void wideBarsRepaintsAWideBossBarAndComesBackExactly()
	{
		for (BossThemeChoice c : BOSS)
		{
			for (int boxW : new int[]{200, 600, 900})
			{
				for (boolean still : new boolean[]{false, true})
				{
					final Wide s = new Wide();
					s.boss = c;
					final BossBarOverlay o = overlay(s);
					final BossHud hud = hud(10, boxW);
					final String at = c + " " + boxW + (still ? " still" : " moving");
					Engine.stretch = false;
					final int[] repeat = show(o, hud, 5000L, still);
					Engine.stretch = true;
					final int[] stretched = show(o, hud, 5000L, still);
					Engine.stretch = false;
					assertFalse(at + ": switched", Arrays.equals(repeat, stretched));
					assertArrayEquals(at + ": back", repeat, show(o, hud, 5000L, still));
				}
			}
		}
	}

	private static int[] monster(BarOverlay overlay, BarSpot spot, boolean still)
	{
		final BufferedImage image = new BufferedImage(300, 120, BufferedImage.TYPE_INT_ARGB_PRE);
		final Graphics2D g = image.createGraphics();
		overlay.choose();
		assertNotNull(overlay);
		overlay.awake(spot, 160, 20, 5000L, still);
		spot.x = 60;
		spot.y = 40;
		spot.draw = true;
		overlay.paint(g, spot);
		g.dispose();
		return spot.small.pixels().clone();
	}

	@Test
	public void wideBarsRepaintsAWideMonsterBarAndComesBackExactly()
	{
		for (BarThemeChoice c : EnginePlugTest.MONSTER)
		{
			for (boolean still : new boolean[]{false, true})
			{
				final EnginePlugTest.Settings s = new EnginePlugTest.Settings();
				s.theme = c;
				s.size = BarSize.LARGE;
				final BarOverlay o = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), s);
				final DamageTracker.State state = new DamageTracker.State(1L, 100, 100, 0, new HealPeriods());
				state.bar = BarValues.of(100, 73, 0, 0, 0, false);
				final BarSpot spot = new BarSpot(null, state);
				final String at = c + (still ? " still" : " moving");
				Engine.stretch = false;
				final int[] repeat = monster(o, spot, still);
				final BarSkin first = spot.skin;
				Engine.stretch = true;
				final int[] stretched = monster(o, spot, still);
				assertNotSame(at, first, spot.skin);
				Engine.stretch = false;
				assertFalse(at + ": switched", Arrays.equals(repeat, stretched));
				assertArrayEquals(at + ": back", repeat, monster(o, spot, still));
			}
		}
	}

	@Test
	public void theDemoNoticesWideBars()
	{
		final Wide wide = new Wide();
		wide.size = BarSize.LARGE;
		final BarOverlay bars = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), wide);
		final Graphics2D g = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE).createGraphics();
		bars.demo.draw(g, bars, new int[]{75, 25, 330}, 0, W, 1000L, false);
		final BarSkin first = bars.demo.spots[0].skin;
		Engine.stretch = true;
		bars.demo.draw(g, bars, new int[]{75, 25, 330}, 0, W, 1000L, false);
		g.dispose();
		assertNotSame(first, bars.demo.spots[0].skin);
	}

	/** "Full art" on the sample's narrow box: it reaches further left than the game's width. */
	@Test
	public void theSampleBossBarShowsFullArtOnTheFixedLayout()
	{
		final int[] leftmost = new int[2];
		for (CustomHealthbarsConfig.BossWidth width : CustomHealthbarsConfig.BossWidth.values())
		{
			final Wide wide = new Wide();
			wide.width = width;
			final BarOverlay bars = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), wide);
			final BufferedImage image = new BufferedImage(765, 503, BufferedImage.TYPE_INT_ARGB_PRE);
			final Graphics2D g = image.createGraphics();
			bars.demo.draw(g, bars, BarDemo.place(false, 765), 4, 512, 1000L, true);
			g.dispose();
			int left = 765;
			for (int y = 0; y < 100; y++)
			{
				for (int x = 0; x < left; x++)
				{
					if (image.getRGB(x, y) != 0)
					{
						left = x;
					}
				}
			}
			leftmost[width.ordinal()] = left;
		}
		assertTrue(leftmost[CustomHealthbarsConfig.BossWidth.ART.ordinal()] < leftmost[CustomHealthbarsConfig.BossWidth.GAME.ordinal()]);
	}

	private static Widget widget(int x, int y, int w, int h)
	{
		final Widget widget = Mockito.mock(Widget.class);
		Mockito.when(widget.getCanvasLocation()).thenReturn(new Point(x, y));
		Mockito.when(widget.getWidth()).thenReturn(w);
		Mockito.when(widget.getHeight()).thenReturn(h);
		return widget;
	}

	/** The real route, from the game's own box: on the fixed layout "Full art" is the art's own width there too. */
	@Test
	public void fullArtReachesTheGamesOwnBossBar()
	{
		final Client client = Mockito.mock(Client.class);
		final Widget box = widget(160, 29, 200, 42);
		final Widget inner = widget(165, 49, 190, 17);
		Mockito.when(client.getWidget(InterfaceID.HpbarHud.HP)).thenReturn(box);
		Mockito.when(client.getWidget(InterfaceID.HpbarHud.INNER)).thenReturn(inner);
		Mockito.when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
		Mockito.when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(2500);
		Mockito.when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(1827);
		Mockito.when(client.getViewportXOffset()).thenReturn(VIEW_X);
		Mockito.when(client.getViewportWidth()).thenReturn(VIEW_W);
		final CustomHealthbarsPlugin plugin = new CustomHealthbarsPlugin()
		{
			@Override
			boolean worldAllowed()
			{
				return true;
			}
		};
		for (BossThemeChoice c : BOSS)
		{
			for (CustomHealthbarsConfig.BossWidth width : CustomHealthbarsConfig.BossWidth.values())
			{
				final Wide s = new Wide();
				s.boss = c;
				s.width = width;
				final BossBarOverlay real = new BossBarOverlay(client, plugin, s);
				real.clock = () -> 5000L;
				final BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE);
				final Graphics2D g = image.createGraphics();
				real.render(g);
				g.dispose();
				final BossHud same = hud(160, 200);
				same.boxY = 29;
				same.innerY = 49;
				same.name = null;
				final int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
				assertArrayEquals(c + " " + width, show(overlay(s), same, 5000L, false), pixels);
				assertEquals(c + " " + width, width == CustomHealthbarsConfig.BossWidth.ART, pixels[(29 + 25) * W + 140] != 0);
			}
		}
	}

	@Test
	public void theSettingReachesTheEngineAtOnce()
	{
		final CustomHealthbarsConfig.WideBars[] chosen = {CustomHealthbarsConfig.WideBars.STRETCH};
		final CustomHealthbarsConfig config = new CustomHealthbarsConfig()
		{
			@Override
			public WideBars wideBars()
			{
				return chosen[0];
			}
		};
		final CustomHealthbarsPlugin plugin = new CustomHealthbarsPlugin();
		Guice.createInjector(binder ->
		{
			binder.bind(Client.class).toInstance(Mockito.mock(Client.class));
			binder.bind(ClientThread.class).toInstance(Mockito.mock(ClientThread.class));
			binder.bind(ConfigManager.class).toInstance(Mockito.mock(ConfigManager.class));
			binder.bind(NPCManager.class).toInstance(Mockito.mock(NPCManager.class));
			binder.bind(CustomHealthbarsConfig.class).toInstance(config);
			binder.bind(OverlayManager.class).toInstance(Mockito.mock(OverlayManager.class));
			binder.bind(ClientToolbar.class).toInstance(Mockito.mock(ClientToolbar.class));
			binder.bind(CustomHealthbarsPlugin.class).toInstance(plugin);
		}).injectMembers(plugin);
		final ConfigChanged changed = new ConfigChanged();
		changed.setGroup(CustomHealthbarsConfig.GROUP);
		changed.setKey("wideBars");
		plugin.onConfigChanged(changed);
		assertEquals(true, Engine.stretch);
		chosen[0] = CustomHealthbarsConfig.WideBars.REPEAT;
		plugin.onConfigChanged(changed);
		assertEquals(false, Engine.stretch);
	}

	/** Full art on a box of the game's at x draws exactly what "Game's width" draws on the box (wideX, wideW). */
	private static void assertDrawnAs(BossThemeChoice c, int x, int w, int wideX, int wideW)
	{
		for (boolean still : new boolean[]{false, true})
		{
			final Wide art = new Wide();
			art.boss = c;
			art.number = BarNumber.values()[1];
			art.width = CustomHealthbarsConfig.BossWidth.ART;
			final Wide game = new Wide();
			game.boss = c;
			game.number = art.number;
			assertArrayEquals(c + " box " + w + " at " + x, show(overlay(game), hud(wideX, wideW), 5000L, still),
				show(overlay(art), hud(x, w), 5000L, still));
		}
	}

	@Test
	public void fullArtOnTheFixedLayoutIsTheArtsOwnWidthOnTheGamesCentre()
	{
		for (BossThemeChoice c : BOSS)
		{
			// the fixed layout's box, 200 wide at 160: the art's 330 centred on it
			assertDrawnAs(c, 160, 200, 95, 330);
		}
	}

	@Test
	public void fullArtChangesNothingOnAWideBox()
	{
		for (BossThemeChoice c : BOSS)
		{
			assertDrawnAs(c, 100, 330, 100, 330);
			assertDrawnAs(c, 60, 600, 60, 600);
		}
	}

	@Test
	public void fullArtStaysInTheGameViewAndNeverShrinksTheBox()
	{
		for (BossThemeChoice c : BOSS)
		{
			final int margin = EngineBar.of(c.theme.picture).boxLeft();
			// 36 columns at the left, the art's margin among them: the box grows by what is left, on both sides
			final int grow = 40 - VIEW_X - margin;
			assertDrawnAs(c, 40, 200, 40 - grow, 200 + 2 * grow);
			assertDrawnAs(c, VIEW_X + VIEW_W - 236, 200, VIEW_X + VIEW_W - 236 - grow, 200 + 2 * grow);
			// no room at all: the game's box
			assertDrawnAs(c, VIEW_X, 200, VIEW_X, 200);
		}
	}

	@Test
	public void switchingFullArtBackGivesTheFirstPixels()
	{
		for (BossThemeChoice c : BOSS)
		{
			final Wide s = new Wide();
			s.boss = c;
			final BossBarOverlay o = overlay(s);
			final int[] first = show(o, hud(160, 200), 5000L, false);
			s.width = CustomHealthbarsConfig.BossWidth.ART;
			assertFalse(c.toString(), Arrays.equals(first, show(o, hud(160, 200), 5000L, false)));
			s.width = CustomHealthbarsConfig.BossWidth.GAME;
			assertArrayEquals(c.toString(), first, show(o, hud(160, 200), 5000L, false));
		}
	}

	/**
	 * The rows of the name's ink (face and shadow: what a name adds to the picture) and of the number's white face, px
	 * below the box's top: {@code {nameTop, nameBottom, numberTop, numberBottom}}.
	 */
	private static int[] letterRows(BossThemeChoice c, int boxW, String name, int numberEnd)
	{
		final Wide s = new Wide();
		s.boss = c;
		final BossBarOverlay o = overlay(s);
		final BossHud hud = hud(10, boxW);
		hud.name = null;
		final int[] bare = show(o, hud, 5000L, true);
		hud.name = name;
		final int[] named = show(o, hud, 5000L, true);
		final int[] rows = {99, -99, 99, -99};
		final int end = hud.boxX + boxW - numberEnd;
		for (int y = 0; y < H; y++)
		{
			for (int x = 0; x < W; x++)
			{
				final int row = y - hud.boxY;
				if (bare[y * W + x] != named[y * W + x])
				{
					rows[0] = Math.min(rows[0], row);
					rows[1] = Math.max(rows[1], row);
				}
				// the number's strip only: the art above and below it has whites of its own
				else if (x >= end - 80 && x < end && row >= 0 && row < 44 && named[y * W + x] == 0xFFFFFFFF
					&& (c != BossThemeChoice.STAINED_GLASS || row >= 2 && row <= 12)
					&& (c == BossThemeChoice.STAINED_GLASS || row >= 26))
				{
					rows[2] = Math.min(rows[2], row);
					rows[3] = Math.max(rows[3], row);
				}
			}
		}
		return rows;
	}

	@Test
	public void theNameSharesTheNumbersLineInsideItsStrip()
	{
		for (int boxW : new int[]{200, 330})
		{
			// the glass's strip is rows 2 to 12 of the box, the Starry sky's 26 to 41; 1 px of it stays clear
			final int[] glass = letterRows(BossThemeChoice.STAINED_GLASS, boxW, "Yama", 10);
			assertArrayEquals("glass " + boxW + " " + Arrays.toString(glass), new int[]{3, 11, 3, 10}, glass);
			final int[] starry = letterRows(BossThemeChoice.STARRY_SKY, boxW, "Yama", 9);
			assertArrayEquals("starry " + boxW + " " + Arrays.toString(starry), new int[]{29, 37, 29, 36}, starry);
			// a descender stays clear too where the strip has the room (the glass's 11 rows do not)
			final int[] low = letterRows(BossThemeChoice.STARRY_SKY, boxW, "Dagannoth", 9);
			assertTrue("starry descender " + Arrays.toString(low), low[0] >= 27 && low[1] <= 40);
			// the Inferno keeps its bold name, a little under the number and inside its strip
			final int[] fire = letterRows(BossThemeChoice.INFERNO, boxW, "Yama", 9);
			assertArrayEquals("inferno " + boxW + " " + Arrays.toString(fire), new int[]{32, 42, 31, 38}, fire);
		}
	}

	@Test
	public void theInfernoIsDrawnOnMonstersAtEverySize()
	{
		for (int[] size : new int[][]{{30, 5}, {60, 5}, {66, 7}, {126, 7}, {176, 9}})
		{
			final SmallArt art = SmallArt.of("inferno1", size[0], size[1], DAMAGE);
			final String at = size[0] + "x" + size[1];
			assertNotNull(at, art);
			assertEquals(at, Arrays.asList(size[0] + 2, size[1] + 2), List.of(art.width(), art.height()));
			final int[] full = EnginePlugMonsterTest.still(art, size[0], 0, 0, false);
			assertFalse(at, Arrays.equals(full, EnginePlugMonsterTest.still(art, size[0] / 2, 0, 0, false)));
		}
	}
}
