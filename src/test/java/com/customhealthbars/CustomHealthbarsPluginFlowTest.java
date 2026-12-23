package com.customhealthbars;

import com.google.inject.Guice;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.NPCManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import java.awt.Component;
import java.awt.Container;
import java.awt.Color;
import java.awt.Insets;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.ImageIcon;
import javax.swing.border.LineBorder;
import net.runelite.client.events.ConfigChanged;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.EnumSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.api.GameState;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.ui.PluginPanel;
import java.util.stream.Collectors;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The real plugin class, started and stopped with mocked RuneLite services: the flow a player's client runs, without
 * a client. Every field the plugin injects gets
 * a mock through Guice, the way RuneLite injects it. Add a mock here for each field the plugin gains, and a test
 * beside these for what its start-up does.
 */
public class CustomHealthbarsPluginFlowTest
{
	private Client client;
	private ItemManager itemManager;
	private OverlayManager overlayManager;
	private ClientToolbar clientToolbar;
	private ConfigManager configManager;
	private ClientThread clientThread;
	private ColorPickerManager colorPickerManager;
	/** The theme, size and damage colour the config answers. */
	private BarThemeChoice barTheme = new CustomHealthbarsConfig()
	{
	}.barTheme();
	private BarSize barSize = new CustomHealthbarsConfig()
	{
	}.barSize();
	private Color damageColour = new CustomHealthbarsConfig()
	{
	}.damageColour();
	/** The tweaks, the sidebar button switch and the sidebar icon the config answers (lot T4). */
	private String barTweaks = "";
	private boolean sidebarButton = true;
	private CustomHealthbarsConfig.SidebarIcon sidebarIcon = CustomHealthbarsConfig.SidebarIcon.WITH_COIN;
	/** The boss bar's theme and tweaks and the two switches "At bosses" the config answers (lot T5). */
	private BossThemeChoice bossTheme = BossThemeChoice.SAME;
	private String bossTweaks = "";
	private boolean inInstances = true;
	private boolean withBossBar = true;
	/** "Your bar's theme" the config answers. */
	private BarThemeChoice youTheme = BarThemeChoice.GAME;
	private CustomHealthbarsPlugin plugin;

	@Before
	public void setUp()
	{
		client = Mockito.mock(Client.class);
		itemManager = Mockito.mock(ItemManager.class);
		configManager = Mockito.mock(ConfigManager.class);
		// The client thread runs a task at once, in the caller's thread, so a start-up that hands work to it is seen.
		clientThread = Mockito.mock(ClientThread.class);
		Mockito.doAnswer(call ->
		{
			final Runnable task = call.getArgument(0);
			task.run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));
		Mockito.doAnswer(call ->
		{
			final Runnable task = call.getArgument(0);
			task.run();
			return null;
		}).when(clientThread).invokeLater(any(Runnable.class));

		overlayManager = Mockito.mock(OverlayManager.class);
		clientToolbar = Mockito.mock(ClientToolbar.class);
		colorPickerManager = Mockito.mock(ColorPickerManager.class);
		plugin = new CustomHealthbarsPlugin();
		Guice.createInjector(binder ->
		{
			binder.bind(ConfigManager.class).toInstance(configManager);
			binder.bind(Client.class).toInstance(client);
			binder.bind(ClientThread.class).toInstance(clientThread);
			binder.bind(ItemManager.class).toInstance(itemManager);
			binder.bind(NPCManager.class).toInstance(Mockito.mock(NPCManager.class));
			binder.bind(OverlayManager.class).toInstance(overlayManager);
			binder.bind(ClientToolbar.class).toInstance(clientToolbar);
			binder.bind(ColorPickerManager.class).toInstance(colorPickerManager);
			binder.bind(CustomHealthbarsConfig.class).toInstance(new CustomHealthbarsConfig()
			{
				@Override
				public BarThemeChoice barTheme()
				{
					return barTheme;
				}

				@Override
				public BarSize barSize()
				{
					return barSize;
				}

				@Override
				public Color damageColour()
				{
					return damageColour;
				}

				@Override
				public String barTweaks()
				{
					return barTweaks;
				}

				@Override
				public boolean sidebarButton()
				{
					return sidebarButton;
				}

				@Override
				public CustomHealthbarsConfig.SidebarIcon sidebarIcon()
				{
					return sidebarIcon;
				}

				@Override
				public BossThemeChoice bossTheme()
				{
					return bossTheme;
				}

				@Override
				public BarThemeChoice youTheme()
				{
					return youTheme;
				}

				@Override
				public String bossTweaks()
				{
					return bossTweaks;
				}

				@Override
				public boolean inInstances()
				{
					return inInstances;
				}

				@Override
				public boolean withBossBar()
				{
					return withBossBar;
				}
			});
			binder.bind(CustomHealthbarsPlugin.class).toInstance(plugin);
		}).injectMembers(plugin);
	}

	@Test
	public void thePluginStartsUpAndShutsDownAndStartsAgain()
	{
		plugin.startUp();
		plugin.shutDown();
		plugin.startUp();
		plugin.shutDown();
	}

	/** The engine keeps up to 16 MB of glow pictures between frames: none of it stays once the plugin is off. */
	@Test
	public void shuttingDownFreesTheEnginesPictures()
	{
		plugin.startUp();
		assertTrue(Engine.hold(new Engine.Store(300, 100, 2), 1000));
		assertTrue(Engine.hold(new Engine.Store(500, 100, 2), 3000));
		final ArgumentCaptor<Overlay> added = ArgumentCaptor.forClass(Overlay.class);
		verify(overlayManager, Mockito.atLeastOnce()).add(added.capture());
		final BossBarOverlay boss = (BossBarOverlay) added.getAllValues().stream()
			.filter(each -> each instanceof BossBarOverlay).findFirst().get();
		boss.bar = PictureBar.of("inferno1");
		assertNotNull(boss.bar);
		plugin.shutDown();
		assertEquals(0, Engine.held);
		assertNull("made anew when the plugin is on again", boss.bar);
	}

	@Test
	public void startingUpAndShuttingDownCallNothingOnTheClientOrTheItemManager()
	{
		plugin.startUp();
		plugin.shutDown();
		verifyNoInteractions(client, itemManager);
	}

	@Test
	public void theBarOverlayIsAddedAtStartUpAndRemovedAtShutDown()
	{
		plugin.startUp();
		plugin.shutDown();
		final ArgumentCaptor<Overlay> added = ArgumentCaptor.forClass(Overlay.class);
		final ArgumentCaptor<Overlay> removed = ArgumentCaptor.forClass(Overlay.class);
		final InOrder order = Mockito.inOrder(overlayManager);
		order.verify(overlayManager, Mockito.times(2)).add(added.capture());
		order.verify(overlayManager, Mockito.times(2)).remove(removed.capture());
		final List<Overlay> bars = added.getAllValues().stream().filter(each -> each instanceof BarOverlay)
			.collect(Collectors.toList());
		assertEquals(1, bars.size());
		assertEquals(1, removed.getAllValues().stream().filter(each -> each == bars.get(0)).count());
		final List<Overlay> boss = added.getAllValues().stream().filter(each -> each instanceof BossBarOverlay)
			.collect(Collectors.toList());
		assertEquals(1, boss.size());
		assertEquals(1, removed.getAllValues().stream().filter(each -> each == boss.get(0)).count());
	}

	@Test
	public void theSidebarButtonComesAndGoesWithThePlugin()
	{
		plugin.startUp();
		final ArgumentCaptor<NavigationButton> added = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar).addNavigation(added.capture());
		assertNotNull("the button carries the panel", added.getValue().getPanel());
		assertEquals("2h Custom Healthbars", added.getValue().getTooltip());

		plugin.shutDown();
		final ArgumentCaptor<NavigationButton> removed = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar).removeNavigation(removed.capture());
		assertSame(added.getValue(), removed.getValue());
	}

	@Test
	public void thePanelHoldsTheMessageCard()
	{
		final CustomHealthbarsPanel panel = new CustomHealthbarsPanel(() ->
		{
		}, () -> CustomHealthbarsConfig.SidebarIcon.WITH_COIN, icon ->
		{
		}, choice ->
		{
		}, on ->
		{
		}, (theme, chip) -> new BufferedImage(193, 84, BufferedImage.TYPE_INT_ARGB), text ->
		{
		}, size ->
		{
		}, (parent, title, colour, onChange, onClose, at) ->
		{
		}, boss ->
		{
		}, text ->
		{
		}, on ->
		{
		}, on ->
		{
		}, you ->
		{
		});
		final List<String> lines = new ArrayList<>();
		collectLabelTexts(panel, lines);
		assertTrue("the headline", lines.contains("Health bar"));

		// The settings menu's header, as the panel makes it: the name in two parts and the version.
		final JPanel header = new SupportLinks("2h Custom Healthbars", Version.CURRENT, CustomHealthbarsPanel.GITHUB_URL, url ->
		{
		}, () ->
		{
		}).header();
		final Container title = (Container) header.getComponent(0);
		assertEquals("2h", ((JLabel) title.getComponent(0)).getText());
		assertEquals(" Custom Healthbars", ((JLabel) title.getComponent(1)).getText());
		assertEquals("Version " + Version.CURRENT, ((JLabel) header.getComponent(1)).getText());
	}

	/** The panel's second card, the lines card (the first is the Health bar card). */
	private static Component linesCard(CustomHealthbarsPanel panel)
	{
		return ((Container) panel.getComponent(0)).getComponent(1);
	}

	@Test
	public void theBarCardShowsItsTilesAndTheChosenOne() throws Exception
	{
		final List<BarThemeChoice> written = new ArrayList<>();
		final int[] shown = new int[1];
		final CustomHealthbarsPanel panel = onSwing(() -> previewPanel(BarThemeChoice.DRAGON, written, shown));
		onSwing(() ->
		{
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0x2F6BFF);
			return null;
		});
		final String[] names = {"Game", "Runestone", "Gilded", "Dragon", "Crosshair", "Candy Pink", "Frost", "Grim Iron",
			"Neon Synth", "Royal", "Minimal", "Stained glass", "Starry sky", "Inferno"};
		assertEquals(names.length, panel.tiles.length);
		for (int i = 0; i < names.length; i++)
		{
			assertEquals(names[i], panel.tileNames[i].getText());
		}
		assertEquals(BarThemeChoice.DRAGON, panel.chosen);
		for (int i = 0; i < names.length; i++)
		{
			final boolean dragon = i == 3;
			assertEquals(names[i] + " name", dragon, Color.WHITE.equals(panel.tileNames[i].getForeground()));
			assertEquals(names[i] + " line", dragon, Color.WHITE.equals(((LineBorder) panel.tiles[i].getBorder()).getLineColor()));
		}
		final ImageIcon states = (ImageIcon) panel.statesPicture.getIcon();
		assertEquals(132, states.getIconWidth());
		assertEquals(108, states.getIconHeight());
		final ImageIcon plaque = (ImageIcon) panel.plaquePicture.getIcon();
		assertEquals(193, plaque.getIconWidth());
		assertEquals("a boss's two states", 2 * 84, plaque.getIconHeight());

		onSwing(() ->
		{
			press(panel.tiles[6]);
			return null;
		});
		assertEquals(Arrays.asList(BarThemeChoice.FROST), written);
		assertEquals(BarThemeChoice.FROST, panel.chosen);
		assertTrue(onSwing(() -> Color.WHITE.equals(panel.tileNames[6].getForeground())));
		assertTrue(onSwing(() -> !Color.WHITE.equals(panel.tileNames[3].getForeground())));

		onSwing(() ->
		{
			panel.testBars.doClick();
			return null;
		});
		assertEquals(1, shown[0]);
		assertEquals(1, written.size());
	}

	@Test
	public void theBarCardFitsThePanel() throws Exception
	{
		final CustomHealthbarsPanel panel = onSwing(() -> previewPanel(BarThemeChoice.DRAGON, new ArrayList<>(), new int[1]));
		final Component card = onSwing(() ->
		{
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.LARGE, 0x2F6BFF);
			layOut(panel, PluginPanel.PANEL_WIDTH);
			return ((Container) panel.getComponent(0)).getComponent(0);
		});
		final List<Component> parts = onSwing(() ->
		{
			final List<Component> all = new ArrayList<>();
			collect(card, all);
			return all;
		});
		assertTrue(parts.size() > 30);
		assertTrue("the card is " + card.getWidth() + " px wide", onSwing(() -> card.getWidth() <= 209));
		onSwing(() ->
		{
			boolean pictures = false;
			for (Component part : parts)
			{
				if (part == card)
				{
					continue;
				}
				final Rectangle in = SwingUtilities.convertRectangle(part.getParent(), part.getBounds(), card);
				assertTrue(part + " is " + part.getWidth() + " px wide", part.getWidth() <= 193);
				assertTrue(part + " starts at " + in.x, in.x >= 8);
				assertTrue(part + " ends at " + (in.x + in.width), in.x + in.width <= card.getWidth() - 8);
				pictures |= part == panel.plaquePicture || part == panel.statesPicture;
			}
			assertTrue(pictures);
			for (int i = 0; i < panel.tiles.length; i++)
			{
				assertTrue("tile " + i, panel.tiles[i].getWidth() > 0 && panel.tiles[i].getWidth() <= 193);
			}
			return null;
		});
	}

	@Test
	public void aThemeChangeReachesThePanel() throws Exception
	{
		plugin.startUp();
		final ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar).addNavigation(button.capture());
		final CustomHealthbarsPanel panel = (CustomHealthbarsPanel) button.getValue().getPanel();
		final BarThemeChoice first = onSwing(() -> panel.chosen);
		assertEquals(barTheme, first);

		barTheme = BarThemeChoice.DRAGON;
		final ImageIcon before = (ImageIcon) onSwing(panel.plaquePicture::getIcon);
		plugin.onConfigChanged(changed("barTheme"));
		assertEquals(BarThemeChoice.DRAGON, onSwing(() -> panel.chosen));
		final ImageIcon afterTheme = (ImageIcon) onSwing(panel.plaquePicture::getIcon);
		assertNotSame(before, afterTheme);

		barSize = BarSize.LARGE;
		final ImageIcon states = (ImageIcon) onSwing(panel.statesPicture::getIcon);
		plugin.onConfigChanged(changed("barSize"));
		final ImageIcon afterSize = (ImageIcon) onSwing(panel.statesPicture::getIcon);
		assertNotSame(states, afterSize);
		assertEquals(168, afterSize.getIconWidth());

		final ImageIcon tile = (ImageIcon) onSwing(() -> ((JLabel) ((Container) panel.tiles[0]).getComponent(0)).getIcon());
		damageColour = new Color(0xFF3399);
		plugin.onConfigChanged(changed("damageColour"));
		final ImageIcon afterColour = (ImageIcon) onSwing(() -> ((JLabel) ((Container) panel.tiles[0]).getComponent(0)).getIcon());
		assertNotSame(tile, afterColour);
		final ImageIcon beforeNumber = (ImageIcon) onSwing(panel.plaquePicture::getIcon);
		plugin.onConfigChanged(changed("barNumber"));
		assertNotSame(beforeNumber, onSwing(panel.plaquePicture::getIcon));

		final ImageIcon kept = (ImageIcon) onSwing(panel.plaquePicture::getIcon);
		final ImageIcon keptStates = (ImageIcon) onSwing(panel.statesPicture::getIcon);
		plugin.onConfigChanged(changed("healthBar"));
		SwingUtilities.invokeAndWait(() ->
		{
		});
		assertSame(kept, onSwing(panel.plaquePicture::getIcon));
		assertSame(keptStates, onSwing(panel.statesPicture::getIcon));
		assertFalse(onSwing(() -> panel.chosen == null));
		plugin.shutDown();
	}

	/** A logged-in fixed-layout client with a 480 x 300 frame and a game view. */
	private void aGameScreen()
	{
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getViewportWidth()).thenReturn(480);
		when(client.getViewportHeight()).thenReturn(300);
		when(client.getCanvasWidth()).thenReturn(765);
		when(client.getCanvasHeight()).thenReturn(503);
		final net.runelite.api.BufferProvider provider = Mockito.mock(net.runelite.api.BufferProvider.class);
		when(provider.getPixels()).thenReturn(new int[480 * 300]);
		when(provider.getWidth()).thenReturn(480);
		when(provider.getHeight()).thenReturn(300);
		when(client.getBufferProvider()).thenReturn(provider);
	}

	private BufferedImage frameOf(BarOverlay overlay)
	{
		final BufferedImage image = grey();
		final java.awt.Graphics2D g = image.createGraphics();
		overlay.render(g);
		g.dispose();
		return image;
	}

	private CustomHealthbarsPanel startedPanel()
	{
		plugin.startUp();
		final ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar).addNavigation(button.capture());
		return (CustomHealthbarsPanel) button.getValue().getPanel();
	}

	private static boolean ticked(CustomHealthbarsPanel panel) throws Exception
	{
		return onSwing(() -> panel.testBars.isSelected());
	}

	@Test
	public void testBarsStayOnUntilUnticked() throws Exception
	{
		aGameScreen();
		final CustomHealthbarsPanel panel = startedPanel();
		assertFalse("off at start-up", plugin.testBars());
		assertFalse(ticked(panel));
		onSwing(() ->
		{
			panel.testBars.doClick();
			return null;
		});
		assertTrue(plugin.testBars());
		final BarOverlay overlay = new BarOverlay(client, plugin, new CustomHealthbarsConfig()
		{
		});
		assertTrue("the samples are drawn", changed(frameOf(overlay)));
		assertTrue(changed(frameOf(overlay)));
		assertTrue("still on", plugin.testBars() && ticked(panel));
		onSwing(() ->
		{
			panel.testBars.doClick();
			return null;
		});
		assertFalse(plugin.testBars());
		assertFalse("nothing once unticked", changed(frameOf(overlay)));
		plugin.shutDown();
	}

	@Test
	public void testBarsAreOffLoggedOutAndAtShutDown() throws Exception
	{
		final CustomHealthbarsPanel panel = startedPanel();
		for (GameState state : new GameState[]{GameState.LOGIN_SCREEN, GameState.HOPPING})
		{
			when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
			onSwing(() ->
			{
				panel.testBars.doClick();
				return null;
			});
			assertTrue(state.toString(), plugin.testBars());
			final GameStateChanged event = new GameStateChanged();
			event.setGameState(state);
			when(client.getGameState()).thenReturn(state);
			plugin.onGameStateChanged(event);
			assertFalse(state.toString(), plugin.testBars());
			assertFalse(state.toString(), ticked(panel));
		}
		// ticked while logged out: the box goes back and nothing is drawn
		onSwing(() ->
		{
			panel.testBars.doClick();
			return null;
		});
		assertFalse(plugin.testBars());
		assertFalse(ticked(panel));
		assertFalse("nothing logged out", changed(frameOf(new BarOverlay(client, plugin, new CustomHealthbarsConfig()
		{
		}))));
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		plugin.setTestBars(true);
		plugin.shutDown();
		assertFalse("off at shutDown", plugin.testBars());
	}

	@Test
	public void aRealBossBarUnticksAndNoSampleIsDrawn() throws Exception
	{
		aGameScreen();
		final CustomHealthbarsPanel panel = startedPanel();
		onSwing(() ->
		{
			panel.testBars.doClick();
			return null;
		});
		final BarOverlay overlay = new BarOverlay(client, plugin, new CustomHealthbarsConfig()
		{
		});
		assertTrue(changed(frameOf(overlay)));
		final net.runelite.api.widgets.Widget box = Mockito.mock(net.runelite.api.widgets.Widget.class);
		when(client.getWidget(net.runelite.api.gameval.InterfaceID.HpbarHud.HP)).thenReturn(box);
		when(client.getVarbitValue(net.runelite.api.gameval.VarbitID.HPBAR_HUD_BASEHP)).thenReturn(2500);
		assertFalse("not one pixel in that frame", changed(frameOf(overlay)));
		assertFalse(plugin.testBars());
		assertFalse(ticked(panel));
		assertFalse(changed(frameOf(overlay)));
		plugin.shutDown();
	}

	@Test
	public void theGamesBossBoxIsUsedOnTheScreenItWasSeenOn()
	{
		assertNull(plugin.seenBossBox(true, 1000, 700));
		plugin.sawBossBox(true, 1000, 700, 300, 40, 330, 42);
		assertArrayEquals(new int[]{300, 40, 330}, plugin.seenBossBox(true, 1000, 700));
		assertNull("another width", plugin.seenBossBox(true, 1001, 700));
		assertNull("another height", plugin.seenBossBox(true, 1000, 701));
		assertNull("another layout", plugin.seenBossBox(false, 1000, 700));
		plugin.sawBossBox(true, 1000, 700, 300, 40, 330, 30);
		assertNull("a compact bar's place is not used", plugin.seenBossBox(true, 1000, 700));
	}

	/** The game's box without a boss's health in it, and a loading screen, leave the tick; the screen draws nothing. */
	@Test
	public void theTickOutlivesALoadingScreenAndAnEmptyBossBox() throws Exception
	{
		aGameScreen();
		final CustomHealthbarsPanel panel = startedPanel();
		plugin.setTestBars(true);
		final BarOverlay overlay = new BarOverlay(client, plugin, new CustomHealthbarsConfig()
		{
		});
		final net.runelite.api.widgets.Widget box = Mockito.mock(net.runelite.api.widgets.Widget.class);
		when(client.getWidget(net.runelite.api.gameval.InterfaceID.HpbarHud.HP)).thenReturn(box);
		assertTrue("an empty box is no boss bar", changed(frameOf(overlay)));
		assertTrue(plugin.testBars());
		when(client.getGameState()).thenReturn(GameState.LOADING);
		assertFalse("nothing while loading", changed(frameOf(overlay)));
		assertTrue(plugin.testBars());
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		assertTrue(changed(frameOf(overlay)));
		// unticked and ticked again: another fight, from its start
		final BarSpot first = overlay.demo.spots[0];
		plugin.setTestBars(false);
		frameOf(overlay);
		plugin.setTestBars(true);
		frameOf(overlay);
		org.junit.Assert.assertNotSame(first, overlay.demo.spots[0]);
		plugin.shutDown();
		assertFalse(ticked(panel));
	}

	/** "Wide bars" changed: the panel's monster pictures are drawn again. */
	@Test
	public void wideBarsRedrawsThePanelsMonsterPictures() throws Exception
	{
		final CustomHealthbarsPanel panel = startedPanel();
		final javax.swing.Icon before = onSwing(() -> panel.statesPicture.getIcon());
		final ConfigChanged event = new ConfigChanged();
		event.setGroup(CustomHealthbarsConfig.GROUP);
		event.setKey("wideBars");
		plugin.onConfigChanged(event);
		org.junit.Assert.assertNotSame(before, onSwing(() -> panel.statesPicture.getIcon()));
		plugin.shutDown();
	}

	private static BufferedImage grey()
	{
		final BufferedImage image = new BufferedImage(480, 300, BufferedImage.TYPE_INT_ARGB_PRE);
		final java.awt.Graphics2D g = image.createGraphics();
		g.setColor(new Color(0x202020));
		g.fillRect(0, 0, 480, 300);
		g.dispose();
		return image;
	}

	private static boolean changed(BufferedImage image)
	{
		for (int y = 0; y < 300; y++)
		{
			for (int x = 0; x < 480; x++)
			{
				if (image.getRGB(x, y) != 0xFF202020)
				{
					return true;
				}
			}
		}
		return false;
	}

	@Test
	public void theTilesStandInTwoColumns() throws Exception
	{
		final CustomHealthbarsPanel panel = onSwing(() -> previewPanel(BarThemeChoice.DRAGON, new ArrayList<>(), new int[1]));
		onSwing(() ->
		{
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0x2F6BFF);
			layOut(panel, PluginPanel.PANEL_WIDTH);
			final Rectangle t0 = SwingUtilities.convertRectangle(panel.tiles[0].getParent(), panel.tiles[0].getBounds(), panel);
			final Rectangle t1 = SwingUtilities.convertRectangle(panel.tiles[1].getParent(), panel.tiles[1].getBounds(), panel);
			final Rectangle t2 = SwingUtilities.convertRectangle(panel.tiles[2].getParent(), panel.tiles[2].getBounds(), panel);
			final Rectangle t10 = SwingUtilities.convertRectangle(panel.tiles[10].getParent(), panel.tiles[10].getBounds(), panel);
			assertEquals(t0.x, t2.x);
			assertEquals(t0.y, t1.y);
			assertTrue(t1.x > t0.x);
			assertTrue(t2.y > t0.y);
			assertEquals(t0.x, t10.x);
			return null;
		});
	}

	@Test
	public void aSecondSettingsIconOpensTheMenuAtOnce()
	{
		// the lead's form of this test: the rule itself, with no window opened on the player's screen
		final Object barIcon = new Object();
		final Object linesIcon = new Object();
		assertTrue("the press that just closed the menu, on the icon it was opened from",
			CustomHealthbarsPanel.heldBack(barIcon, barIcon, 100_000_000L));
		assertFalse("the other card's icon opens the menu at once", CustomHealthbarsPanel.heldBack(linesIcon, barIcon, 100_000_000L));
		assertFalse("the same icon after the guard", CustomHealthbarsPanel.heldBack(barIcon, barIcon, 300_000_000L));
		assertFalse("the first press ever", CustomHealthbarsPanel.heldBack(barIcon, null, 0L));
	}

	@Test
	public void theCustomiseRowsWriteTheBuild() throws Exception
	{
		final List<String> tweaksWritten = new ArrayList<>();
		final List<BarSize> sizesWritten = new ArrayList<>();
		final List<Object[]> picks = new ArrayList<>();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(tweaksWritten, sizesWritten, picks));
		onSwing(() ->
		{
			press(panel.customiseLink);
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0x2F6BFF);
			assertEquals(Arrays.asList(0), chosen(panel.fillChoices));
			assertEquals("Theme", panel.fillChoices.get(0).getText());
			assertEquals(Arrays.asList(0), chosen(panel.glowChoices));
			assertEquals("Theme", panel.glowChoices.get(0).getText());
			assertEquals(Arrays.asList(0), chosen(panel.emblemChoices));
			assertEquals("Theme", panel.emblemChoices.get(0).getText());
			assertEquals(Arrays.asList(1), chosen(panel.sizeChoices));
			assertEquals("Medium", panel.sizeChoices.get(1).getText());
			assertFalse(panel.gameNote.isVisible());

			press(panel.glowChoices.get(1));
			assertEquals("Off", panel.glowChoices.get(1).getText());
			assertEquals(Arrays.asList("glow=off"), tweaksWritten);
			assertEquals(Arrays.asList(1), chosen(panel.glowChoices));

			panel.setBar(BarThemeChoice.DRAGON, "glow=off", BarSize.MEDIUM, 0x2F6BFF);
			press(panel.emblemChoices.get(2));
			assertEquals("Skull", panel.emblemChoices.get(2).getToolTipText());
			assertEquals("glow=off emblem=skull", tweaksWritten.get(1));

			panel.setBar(BarThemeChoice.DRAGON, "glow=off", BarSize.MEDIUM, 0x2F6BFF);
			press(panel.fillChoices.get(1));
			assertEquals(1, picks.size());
			assertEquals("Fill colour", picks.get(0)[0]);
			assertEquals(0xF04E1A, ((Color) picks.get(0)[1]).getRGB() & 0xFFFFFF);
			@SuppressWarnings("unchecked")
			final java.util.function.Consumer<Color> onChange = (java.util.function.Consumer<Color>) picks.get(0)[2];
			onChange.accept(new Color(0x123456));
			// a drag is paced (lot T4 fix E): the write comes when the timer fires
			assertEquals(2, tweaksWritten.size());
			panel.timer.getActionListeners()[0].actionPerformed(null);
			assertEquals("fill=123456 glow=off", tweaksWritten.get(2));
			assertEquals("fill=123456 glow=off", panel.tweaks.format());

			press(panel.fillChoices.get(0));
			assertEquals("glow=off", tweaksWritten.get(3));
			assertEquals(4, tweaksWritten.size());

			press(panel.sizeChoices.get(2));
			assertEquals(Arrays.asList(BarSize.LARGE), sizesWritten);
			assertEquals(Arrays.asList(2), chosen(panel.sizeChoices));

			panel.setBar(BarThemeChoice.GAME, "glow=off", BarSize.GAME, 0x2F6BFF);
			assertTrue(panel.gameNote.isVisible());
			return null;
		});
	}

	@Test
	public void aBuildChangeReachesThePanelAndThePreview() throws Exception
	{
		barTheme = BarThemeChoice.RUNESTONE;
		plugin.startUp();
		final ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar).addNavigation(button.capture());
		final CustomHealthbarsPanel panel = (CustomHealthbarsPanel) button.getValue().getPanel();
		assertEquals("", onSwing(() -> panel.tweaks.format()));
		final ImageIcon states = (ImageIcon) onSwing(panel.statesPicture::getIcon);
		final List<javax.swing.Icon> tiles = onSwing(() ->
		{
			final List<javax.swing.Icon> all = new ArrayList<>();
			for (JPanel tile : panel.tiles)
			{
				all.add(((JLabel) tile.getComponent(0)).getIcon());
			}
			return all;
		});

		barTweaks = "fill=FF4FBE";
		plugin.onConfigChanged(changed("barTweaks"));
		assertEquals("fill=FF4FBE", onSwing(() -> panel.tweaks.format()));
		final ImageIcon after = (ImageIcon) onSwing(panel.statesPicture::getIcon);
		assertFalse("the states picture changed", samePixels((BufferedImage) states.getImage(), (BufferedImage) after.getImage()));
		onSwing(() ->
		{
			for (int i = 0; i < panel.tiles.length; i++)
			{
				assertSame("tile " + i, tiles.get(i), ((JLabel) panel.tiles[i].getComponent(0)).getIcon());
			}
			return null;
		});
		plugin.shutDown();
	}

	@Test
	public void theSidebarButtonCanBeHidden() throws Exception
	{
		sidebarButton = false;
		plugin.startUp();
		verify(clientToolbar, Mockito.never()).addNavigation(any());

		sidebarButton = true;
		plugin.onConfigChanged(changed("sidebarButton"));
		onSwing(() -> null);
		final ArgumentCaptor<NavigationButton> added = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar, times(1)).addNavigation(added.capture());
		assertNotNull(added.getValue().getPanel());

		sidebarButton = false;
		plugin.onConfigChanged(changed("sidebarButton"));
		onSwing(() -> null);
		final ArgumentCaptor<NavigationButton> removed = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar, times(1)).removeNavigation(removed.capture());
		assertSame(added.getValue(), removed.getValue());

		sidebarIcon = CustomHealthbarsConfig.SidebarIcon.NO_COIN;
		plugin.onConfigChanged(changed(CustomHealthbarsConfig.SIDEBAR_ICON));
		onSwing(() -> null);
		plugin.shutDown();
		verify(clientToolbar, times(1)).addNavigation(any());
		verify(clientToolbar, times(1)).removeNavigation(any());
		Mockito.verifyNoMoreInteractions(clientToolbar);

		sidebarButton = true;
		plugin.startUp();
		plugin.shutDown();
		verify(clientToolbar, times(2)).addNavigation(any());
		verify(clientToolbar, times(2)).removeNavigation(any());
	}

	@Test
	public void theCustomiseRowsFitThePanel() throws Exception
	{
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
		final Component card = onSwing(() ->
		{
			press(panel.customiseLink);
			panel.setBar(BarThemeChoice.DRAGON, "fill=22C777 glow=FFAA00 emblem=skull", BarSize.LARGE, 0x2F6BFF);
			layOut(panel, PluginPanel.PANEL_WIDTH);
			return ((Container) panel.getComponent(0)).getComponent(0);
		});
		onSwing(() ->
		{
			final List<Component> parts = new ArrayList<>();
			collect(card, parts);
			assertTrue(parts.size() > 40);
			for (Component part : parts)
			{
				if (part == card)
				{
					continue;
				}
				final Rectangle in = SwingUtilities.convertRectangle(part.getParent(), part.getBounds(), card);
				assertTrue(part + " is " + part.getWidth() + " px wide", part.getWidth() <= 193);
				assertTrue(part + " starts at " + in.x, in.x >= 8);
				assertTrue(part + " ends at " + (in.x + in.width), in.x + in.width <= card.getWidth() - 8);
				assertTrue(part + " ends at " + (in.y + in.height), in.y + in.height <= card.getHeight());
			}
			assertEquals(2, panel.fillChoices.size());
			assertEquals(3, panel.glowChoices.size());
			assertEquals(8, panel.emblemChoices.size());
			assertEquals(3, panel.sizeChoices.size());
			for (List<JLabel> row : Arrays.asList(panel.fillChoices, panel.glowChoices, panel.emblemChoices,
				panel.sizeChoices))
			{
				for (JLabel choice : row)
				{
					assertTrue(choice + " is laid out", choice.getWidth() > 0 && parts.contains(choice));
				}
			}
			return null;
		});
	}

	/** The indexes of the row's choices marked as chosen: white words and a white line. */
	private static List<Integer> chosen(List<JLabel> row)
	{
		final List<Integer> on = new ArrayList<>();
		for (int i = 0; i < row.size(); i++)
		{
			final JLabel choice = row.get(i);
			final LineBorder line = (LineBorder) ((javax.swing.border.CompoundBorder) choice.getBorder()).getOutsideBorder();
			final boolean white = Color.WHITE.equals(line.getLineColor());
			assertEquals("words and line agree on choice " + i, white, Color.WHITE.equals(choice.getForeground()));
			if (white)
			{
				on.add(i);
			}
		}
		return on;
	}

	private static boolean samePixels(BufferedImage a, BufferedImage b)
	{
		if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight())
		{
			return false;
		}
		for (int y = 0; y < a.getHeight(); y++)
		{
			for (int x = 0; x < a.getWidth(); x++)
			{
				if (a.getRGB(x, y) != b.getRGB(x, y))
				{
					return false;
				}
			}
		}
		return true;
	}

	/** A panel whose tweaks, sizes and picker openings (title, colour, onChange, onClose) are kept. */
	private static CustomHealthbarsPanel customPanel(List<String> tweaksWritten, List<BarSize> sizesWritten, List<Object[]> picks)
	{
		return customPanel(new Writes(tweaksWritten, sizesWritten, picks));
	}

	/** Everything a panel writes, opens or draws, kept (lot T5). */
	private static final class Writes
	{
		final List<BarThemeChoice> themes = new ArrayList<>();
		final List<String> tweaks;
		final List<BarSize> sizes;
		final List<Object[]> picks;
		final List<BossThemeChoice> bossThemes = new ArrayList<>();
		final List<String> bossTweaks = new ArrayList<>();
		final List<Boolean> instances = new ArrayList<>();
		final List<Boolean> bossBar = new ArrayList<>();
		final List<BarThemeChoice> you = new ArrayList<>();
		/** Each plaque the panel asked for: its theme and its chip colour. */
		final List<Object[]> plaques = new ArrayList<>();

		Writes()
		{
			this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		}

		Writes(List<String> tweaks, List<BarSize> sizes, List<Object[]> picks)
		{
			this.tweaks = tweaks;
			this.sizes = sizes;
			this.picks = picks;
		}

		/** Whether no setting was written. */
		boolean none()
		{
			return themes.isEmpty() && tweaks.isEmpty() && sizes.isEmpty() && bossThemes.isEmpty() && bossTweaks.isEmpty()
				&& instances.isEmpty() && bossBar.isEmpty() && you.isEmpty();
		}
	}

	/** A panel whose every writer, picker opening and plaque is kept in {@code w}. */
	private static CustomHealthbarsPanel customPanel(Writes w)
	{
		return new CustomHealthbarsPanel(() ->
		{
		}, () -> CustomHealthbarsConfig.SidebarIcon.WITH_COIN, icon ->
		{
		}, w.themes::add, on ->
		{
		}, (theme, chip) ->
		{
			w.plaques.add(new Object[]{theme, chip});
			return new BufferedImage(193, 84, BufferedImage.TYPE_INT_ARGB);
		}, w.tweaks::add, w.sizes::add, (parent, title, colour, onChange, onClose, at) -> w.picks.add(new Object[]{title,
			colour, onChange, onClose}), w.bossThemes::add, w.bossTweaks::add, w.instances::add, w.bossBar::add, w.you::add);
	}

	/** A panel whose settings go nowhere. */
	private static CustomHealthbarsPanel quietPanel()
	{
		return new CustomHealthbarsPanel(() ->
		{
		}, () -> CustomHealthbarsConfig.SidebarIcon.WITH_COIN, icon ->
		{
		}, choice ->
		{
		}, on ->
		{
		}, (theme, chip) -> new BufferedImage(193, 84, BufferedImage.TYPE_INT_ARGB), text ->
		{
		}, size ->
		{
		}, (parent, title, colour, onChange, onClose, at) ->
		{
		}, boss ->
		{
		}, text ->
		{
		}, on ->
		{
		}, on ->
		{
		}, you ->
		{
		});
	}

	/** A panel whose theme goes to {@code written}, whose "Test bars" presses are counted in {@code shown}, with the real plaque. */
	private static CustomHealthbarsPanel previewPanel(BarThemeChoice drawn, List<BarThemeChoice> written, int[] shown)
	{
		final BossBarOverlay overlay = new BossBarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(),
			new CustomHealthbarsConfig()
			{
				@Override
				public BarThemeChoice barTheme()
				{
					return drawn;
				}
			});
		return new CustomHealthbarsPanel(() ->
		{
		}, () -> CustomHealthbarsConfig.SidebarIcon.WITH_COIN, icon ->
		{
		}, written::add, on -> shown[0] += on ? 1 : 100, (theme, chip) -> BarPreview.bosses(overlay, theme, chip), text ->
		{
		}, size ->
		{
		}, (parent, title, colour, onChange, onClose, at) ->
		{
		}, boss ->
		{
		}, text ->
		{
		}, on ->
		{
		}, on ->
		{
		}, you ->
		{
		});
	}

	private static void press(Component part)
	{
		part.dispatchEvent(new MouseEvent(part, MouseEvent.MOUSE_PRESSED, 0L, 0, 5, 5, 1, false));
	}

	private static ConfigChanged changed(String key)
	{
		final ConfigChanged event = new ConfigChanged();
		event.setGroup("custom-healthbars");
		event.setKey(key);
		return event;
	}

	private static GameStateChanged state(GameState state)
	{
		final GameStateChanged event = new GameStateChanged();
		event.setGameState(state);
		return event;
	}

	private static List<String> items(JList<String> list)
	{
		final List<String> items = new ArrayList<>();
		for (int i = 0; i < list.getModel().getSize(); i++)
		{
			items.add(list.getModel().getElementAt(i));
		}
		return items;
	}

	/** Lays a panel out at a width, every container in it, as the sidebar would. */
	private static void layOut(Component panel, int width)
	{
		panel.setSize(width, 2000);
		layOutAll(panel);
		panel.setSize(width, panel.getPreferredSize().height);
		layOutAll(panel);
	}

	private static void layOutAll(Component part)
	{
		if (part instanceof Container)
		{
			((Container) part).doLayout();
			for (Component child : ((Container) part).getComponents())
			{
				layOutAll(child);
			}
		}
	}

	private static void collect(Component part, List<Component> into)
	{
		if (!part.isVisible())
		{
			return;
		}
		into.add(part);
		if (part instanceof Container)
		{
			for (Component child : ((Container) part).getComponents())
			{
				collect(child, into);
			}
		}
	}

	/** The words a label shows in its laid-out width: Swing's own cut, with its ellipsis. */
	private static String clipped(JLabel label)
	{
		final Insets in = label.getInsets();
		final Rectangle view = new Rectangle(in.left, in.top, label.getWidth() - in.left - in.right,
			label.getHeight() - in.top - in.bottom);
		return SwingUtilities.layoutCompoundLabel(label, label.getFontMetrics(label.getFont()), label.getText(), null,
			label.getVerticalAlignment(), label.getHorizontalAlignment(), label.getVerticalTextPosition(),
			label.getHorizontalTextPosition(), view, new Rectangle(), new Rectangle(), 0);
	}

	/**
	 * Runs a task on the Swing thread and waits for it, with invokeLater and a latch; its failure is thrown here -
	 * an assertion's too (an AssertionError is an Error: until 2026-12-16 only Exceptions were carried back, so an
	 * assertion that failed inside a task was lost on the Swing thread and its test passed).
	 */
	private static <T> T onSwing(Callable<T> task) throws Exception
	{
		final CountDownLatch done = new CountDownLatch(1);
		final Object[] result = new Object[1];
		final Throwable[] failure = new Throwable[1];
		SwingUtilities.invokeLater(() ->
		{
			try
			{
				result[0] = task.call();
			}
			catch (Throwable e)
			{
				failure[0] = e;
			}
			finally
			{
				done.countDown();
			}
		});
		assertTrue("the Swing thread ran the task", done.await(10, TimeUnit.SECONDS));
		if (failure[0] instanceof Error)
		{
			throw (Error) failure[0];
		}
		if (failure[0] != null)
		{
			throw (Exception) failure[0];
		}
		@SuppressWarnings("unchecked")
		final T value = (T) result[0];
		return value;
	}

	private static void collectLabelTexts(Component part, List<String> into)
	{
		if (part instanceof JLabel && ((JLabel) part).getText() != null)
		{
			into.add(((JLabel) part).getText());
		}
		if (part instanceof Container)
		{
			for (Component child : ((Container) part).getComponents())
			{
				collectLabelTexts(child, into);
			}
		}
	}

	/** The colour a swatch shows, read from its picture. */
	private static int swatchColour(JLabel swatch)
	{
		final BufferedImage image = new BufferedImage(14, 10, BufferedImage.TYPE_INT_ARGB);
		swatch.getIcon().paintIcon(swatch, image.getGraphics(), 0, 0);
		return image.getRGB(5, 5) & 0xFFFFFF;
	}

	private static void fire(CustomHealthbarsPanel panel)
	{
		panel.timer.getActionListeners()[0].actionPerformed(null);
	}

	@Test
	public void closingThePickerUntouchedWritesNothing() throws Exception
	{
		for (String text : new String[]{"", "glow=off"})
		{
			final List<String> tweaksWritten = new ArrayList<>();
			final List<Object[]> picks = new ArrayList<>();
			final CustomHealthbarsPanel panel = onSwing(() -> customPanel(tweaksWritten, new ArrayList<>(), picks));
			onSwing(() ->
			{
				panel.setBar(BarThemeChoice.RUNESTONE, text, BarSize.MEDIUM, 0x2F6BFF);
				final JLabel glow = panel.glowChoices.get(2);
				press(glow);
				assertEquals(1, picks.size());
				final int opened = ((Color) picks.get(0)[1]).getRGB() & 0xFFFFFF;
				assertEquals("the picker opens on the colour the swatch shows", swatchColour(glow), opened);
				@SuppressWarnings("unchecked")
				final java.util.function.Consumer<Color> onClose = (java.util.function.Consumer<Color>) picks.get(0)[3];
				onClose.accept(new Color(opened));
				assertEquals("nothing written for " + text, 0, tweaksWritten.size());
				if (text.isEmpty())
				{
					onClose.accept(new Color(0x00FF00));
					assertEquals(Arrays.asList("glow=00FF00"), tweaksWritten);
				}
				return null;
			});
		}
	}

	@Test
	public void aDragIsPaced() throws Exception
	{
		final List<String> tweaksWritten = new ArrayList<>();
		final List<Object[]> picks = new ArrayList<>();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(tweaksWritten, new ArrayList<>(), picks));
		onSwing(() ->
		{
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0x2F6BFF);
			final JLabel fill = panel.fillChoices.get(1);
			press(fill);
			@SuppressWarnings("unchecked")
			final java.util.function.Consumer<Color> onChange = (java.util.function.Consumer<Color>) picks.get(0)[2];
			@SuppressWarnings("unchecked")
			final java.util.function.Consumer<Color> onClose = (java.util.function.Consumer<Color>) picks.get(0)[3];
			onChange.accept(new Color(0x111111));
			onChange.accept(new Color(0x222222));
			onChange.accept(new Color(0x333333));
			assertEquals(0, tweaksWritten.size());
			assertEquals(0x333333, swatchColour(fill));
			fire(panel);
			assertEquals(Arrays.asList("fill=333333"), tweaksWritten);

			onChange.accept(new Color(0x444444));
			onClose.accept(new Color(0x444444));
			assertEquals(Arrays.asList("fill=333333", "fill=444444"), tweaksWritten);
			fire(panel);
			assertEquals("the timer was stopped", 2, tweaksWritten.size());
			return null;
		});
	}

	@Test
	public void theTilesStayUntweaked() throws Exception
	{
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
		onSwing(() ->
		{
			final int chip = 0x2F6BFF;
			panel.setBar(BarThemeChoice.RUNESTONE, "fill=22C777", BarSize.MEDIUM, chip);
			final ImageIcon icon = (ImageIcon) ((JLabel) panel.tiles[BarThemeChoice.RUNESTONE.ordinal()].getComponent(0))
				.getIcon();
			assertTrue(samePixels(BarPreview.tile(BarThemes.RUNESTONE, chip), (BufferedImage) icon.getImage()));
			assertFalse(samePixels(BarPreview.tile(BarTweaks.parse("fill=22C777").apply(BarThemes.RUNESTONE), chip),
				(BufferedImage) icon.getImage()));
			return null;
		});
	}

	@Test
	public void thePickerDoesNotOutliveThePlugin() throws Exception
	{
		final RuneliteColorPicker picker = Mockito.mock(RuneliteColorPicker.class);
		when(colorPickerManager.create(Mockito.nullable(java.awt.Window.class), any(), any(), Mockito.anyBoolean())).thenReturn(picker);
		plugin.startUp();
		final ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar).addNavigation(button.capture());
		final CustomHealthbarsPanel panel = (CustomHealthbarsPanel) button.getValue().getPanel();
		final ArgumentCaptor<java.util.function.Consumer<Color>> onChange = ArgumentCaptor.forClass(
			java.util.function.Consumer.class);
		final ArgumentCaptor<java.util.function.Consumer<Color>> onClose = ArgumentCaptor.forClass(
			java.util.function.Consumer.class);
		onSwing(() ->
		{
			press(panel.fillChoices.get(1));
			return null;
		});
		verify(picker).setOnColorChange(onChange.capture());
		verify(picker).setOnClose(onClose.capture());
		plugin.shutDown();
		verify(picker, times(1)).dispose();
		Mockito.clearInvocations(configManager);
		onSwing(() ->
		{
			onChange.getValue().accept(new Color(0x123456));
			fire(panel);
			onClose.getValue().accept(new Color(0x654321));
			press(panel.sizeChoices.get(2));
			press(panel.tiles[BarThemeChoice.FROST.ordinal()]);
			press(panel.glowChoices.get(1));
			return null;
		});
		Mockito.verifyNoInteractions(configManager);
	}

	/** The card: the panel's first card. */
	private static Component barCard(CustomHealthbarsPanel panel)
	{
		return ((Container) panel.getComponent(0)).getComponent(0);
	}

	/** A part's bounds in the card. */
	private static Rectangle inCard(Component part, Component card)
	{
		return SwingUtilities.convertRectangle(part.getParent(), part.getBounds(), card);
	}

	/** Whether a Customise row is shown when the fold is open: its choices up to the row's own wrap. */
	private static boolean rowShown(List<JLabel> choices)
	{
		return shownIn(choices.get(0), choices.get(0).getParent().getParent().getParent());
	}

	/** Whether a part and every container up to the panel are visible. */
	private static boolean shownIn(Component part, Component panel)
	{
		for (Component c = part; c != null; c = c.getParent())
		{
			if (!c.isVisible())
			{
				return false;
			}
			if (c == panel)
			{
				return true;
			}
		}
		return false;
	}

	private static BufferedImage picture(JPanel tile)
	{
		return (BufferedImage) ((ImageIcon) ((JLabel) tile.getComponent(0)).getIcon()).getImage();
	}

	@SuppressWarnings("unchecked")
	private static java.util.function.Consumer<Color> onChange(Writes w)
	{
		return (java.util.function.Consumer<Color>) w.picks.get(w.picks.size() - 1)[2];
	}

	@SuppressWarnings("unchecked")
	private static java.util.function.Consumer<Color> onClose(Writes w)
	{
		return (java.util.function.Consumer<Color>) w.picks.get(w.picks.size() - 1)[3];
	}

	/** Lot T5, X11: the card's two tabs, two equal halves under the top row; a press changes only what shows. */
	@Test
	public void theBarCardHasThreeTabs() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0x2F6BFF);
			panel.setBoss(BossThemeChoice.SAME, "", false, false);
			assertEquals("Monsters", panel.monstersTab.getText());
			assertEquals("Boss bar", panel.bossTab.getText());
			final List<JLabel> tabs = Arrays.asList(panel.monstersTab, panel.bossTab);
			assertEquals(Arrays.asList(0), chosen(tabs));
			assertFalse(panel.bossTabOpen);
			assertTrue(panel.monstersBlock.isVisible());
			assertFalse(panel.bossBlock.isVisible());
			layOut(panel, PluginPanel.PANEL_WIDTH);
			final Component card = barCard(panel);
			final Rectangle monsters = inCard(panel.monstersTab, card);
			final Rectangle boss = inCard(panel.bossTab, card);
			assertTrue("the tabs above the preview", monsters.y < inCard(panel.testBars, card).y);
			assertEquals(monsters.y, boss.y);
			final Rectangle you = inCard(panel.youTab, card);
			assertEquals(monsters.y, you.y);
			assertEquals("equal thirds", monsters.width, boss.width);
			assertEquals("equal thirds", monsters.width, you.width);
			assertEquals(4, you.x - (boss.x + boss.width));
			// the thirds are centred: a pixel left over stands at either end
			assertTrue("the first tab starts at " + monsters.x, monsters.x == 8 || monsters.x == 9);
			assertEquals(4, boss.x - (monsters.x + monsters.width));
			final int span = you.x + you.width - monsters.x;
			// three equal thirds 4 px apart cannot always fill the width exactly: they span it within two pixels
			assertTrue("the thirds span " + span, Math.abs(span - (card.getWidth() - 16)) <= 2);

			final javax.swing.Icon plaque = panel.plaquePicture.getIcon();
			final javax.swing.Icon states = panel.statesPicture.getIcon();
			press(panel.bossTab);
			assertTrue(panel.bossTabOpen);
			assertEquals(Arrays.asList(1), chosen(tabs));
			assertTrue(panel.bossBlock.isVisible());
			assertFalse(panel.monstersBlock.isVisible());
			assertSame(plaque, panel.plaquePicture.getIcon());
			assertSame(states, panel.statesPicture.getIcon());
			assertTrue("the boss's own bars", shownIn(panel.plaquePicture, panel) && !shownIn(panel.statesPicture, panel));
			assertTrue("no writer called", w.none());

			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0x2F6BFF);
			assertTrue(panel.bossTabOpen);
			assertTrue(panel.bossBlock.isVisible());
			press(panel.monstersTab);
			assertFalse(panel.bossTabOpen);
			assertTrue(panel.monstersBlock.isVisible());
			assertFalse(panel.bossBlock.isVisible());
			return null;
		});
	}

	/** Lot T5, X12: the boss tiles, the monsters' fourteen; with a look of its own a press writes the boss bar's theme only; their pictures. */
	@Test
	public void theBossTilesWriteTheBossTheme() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			final String[] names = {"Game", "Runestone", "Gilded", "Dragon", "Crosshair", "Candy Pink",
				"Frost", "Grim Iron", "Neon Synth", "Royal", "Minimal"};
			assertEquals(14, panel.bossTiles.length);
			for (int i = 0; i < names.length; i++)
			{
				assertEquals(names[i], panel.bossTileNames[i].getText());
			}
			panel.setBar(BarThemeChoice.RUNESTONE, "fill=FF4FBE", BarSize.MEDIUM, 0x2F6BFF);
			panel.setBoss(BossThemeChoice.SAME, "", false, false);
			for (int i = 0; i < names.length; i++)
			{
				assertEquals(names[i] + " name", i == 1, Color.WHITE.equals(panel.bossTileNames[i].getForeground()));
				assertEquals(names[i] + " line", i == 1,
					Color.WHITE.equals(((LineBorder) panel.bossTiles[i].getBorder()).getLineColor()));
			}
			panel.sameOnBoss.doClick();
			w.bossThemes.clear();
			press(panel.bossTiles[3]);
			assertEquals(Arrays.asList(BossThemeChoice.DRAGON), w.bossThemes);
			assertEquals(BossThemeChoice.DRAGON, panel.bossChosen);
			for (int i = 0; i < names.length; i++)
			{
				assertEquals(names[i] + " marked", i == 3, Color.WHITE.equals(panel.bossTileNames[i].getForeground()));
			}
			assertTrue("the monsters' theme not written", w.themes.isEmpty());

			panel.setBoss(BossThemeChoice.SAME, "", false, false);
			panel.setBar(BarThemeChoice.RUNESTONE, "fill=FF4FBE damage=FF8800", BarSize.MEDIUM, 0x2F6BFF);
			assertTrue(samePixels(BarPreview.tile(BarTweaks.NONE.withDamage(0xFF8800).apply(BarThemes.DRAGON), 0xFF8800),
				picture(panel.bossTiles[3])));
			panel.setBoss(BossThemeChoice.DRAGON, "damage=00FFAA", false, false);
			assertTrue(samePixels(BarPreview.tile(BarTweaks.NONE.withDamage(0x00FFAA).apply(BarThemes.DRAGON), 0x00FFAA),
				picture(panel.bossTiles[3])));
			return null;
		});
	}

	/** "Same on both bars" (the user, 2026-12-21): a theme clicked on either tab changes both bars, until it is unticked. */
	@Test
	public void aClickChangesBothBarsUntilUnticked() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			panel.setBar(BarThemeChoice.RUNESTONE, "glow=off", BarSize.MEDIUM, 0x2F6BFF);
			panel.setBoss(new CustomHealthbarsConfig()
			{
			}.bossTheme(), "", false, false);
			assertTrue("on by default", panel.sameOnMonsters.isSelected() && panel.sameOnBoss.isSelected());
			press(panel.bossTab);
			press(panel.bossTiles[13]);
			assertEquals(Arrays.asList(BarThemeChoice.INFERNO), w.themes);
			assertTrue("the boss bar follows by itself", w.bossThemes.isEmpty());
			assertEquals(BarThemeChoice.INFERNO, panel.chosen);
			assertEquals(BossThemeChoice.SAME, panel.bossChosen);
			for (JLabel[] tab : new JLabel[][]{panel.tileNames, panel.bossTileNames})
			{
				for (int i = 0; i < tab.length; i++)
				{
					assertEquals("tile " + i, i == 13, Color.WHITE.equals(tab[i].getForeground()));
				}
			}
			assertFalse("the monsters' rows know it too", rowShown(panel.fillChoices));

			// unticked: the boss bar keeps its look, tweaks too, then goes its own way
			panel.sameOnBoss.doClick();
			assertFalse(panel.sameOnMonsters.isSelected());
			assertEquals(Arrays.asList(BossThemeChoice.INFERNO), w.bossThemes);
			assertEquals(Arrays.asList("glow=off"), w.bossTweaks);
			press(panel.bossTiles[3]);
			press(panel.tiles[0]);
			assertEquals(Arrays.asList(BossThemeChoice.INFERNO, BossThemeChoice.DRAGON), w.bossThemes);
			assertEquals(Arrays.asList(BarThemeChoice.INFERNO, BarThemeChoice.GAME), w.themes);
			assertTrue(w.tweaks.isEmpty());

			// ticked on the Boss bar tab: both take the boss bar's look
			panel.setBoss(BossThemeChoice.DRAGON, "damage=FF8800", false, false);
			panel.sameOnBoss.doClick();
			assertEquals(BarThemeChoice.DRAGON, panel.chosen);
			assertEquals(BarThemeChoice.DRAGON, w.themes.get(2));
			assertEquals(Arrays.asList("damage=FF8800"), w.tweaks);
			assertEquals(BossThemeChoice.SAME, w.bossThemes.get(2));
			assertTrue(panel.sameOnMonsters.isSelected());

			// ticked on the Monsters tab: both take the monsters'
			panel.setBoss(BossThemeChoice.FROST, "", false, false);
			assertFalse(panel.sameOnMonsters.isSelected());
			press(panel.monstersTab);
			panel.sameOnMonsters.doClick();
			assertEquals(BarThemeChoice.DRAGON, panel.chosen);
			assertEquals("the monsters' theme is not written again", 3, w.themes.size());
			assertEquals(BossThemeChoice.SAME, w.bossThemes.get(3));
			assertTrue(panel.sameOnBoss.isSelected());
			return null;
		});
	}

	/** The third tab "You": its preview, its words, its tiles; the other two tabs as before. */
	@Test
	public void theYouTabPicksTheThemeOfThePlayersBar() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0x2F6BFF);
			panel.setBoss(BossThemeChoice.FROST, "", false, false);
			panel.setYou(BarThemeChoice.GAME);
			layOut(panel, PluginPanel.PANEL_WIDTH);
			assertTrue("Monsters is open", panel.monstersBlock.isVisible() && panel.statesPicture.isVisible());
			assertFalse(panel.youBlock.isVisible() || panel.youPicture.isVisible());
			assertEquals("You", panel.youTab.getText());
			for (JLabel tab : new JLabel[]{panel.monstersTab, panel.bossTab, panel.youTab})
			{
				assertEquals(panel.monstersTab.getWidth(), tab.getWidth());
				assertTrue(tab.getText() + " is cut", tab.getPreferredSize().width <= tab.getWidth());
				assertTrue(tab.getWidth() * 3 <= 193);
			}

			press(panel.youTab);
			layOut(panel, PluginPanel.PANEL_WIDTH);
			assertTrue(panel.youBlock.isVisible() && panel.youPicture.isVisible());
			assertFalse(panel.monstersBlock.isVisible() || panel.statesPicture.isVisible() || panel.bossBlock.isVisible()
				|| panel.plaquePicture.isVisible());
			assertEquals(Color.WHITE, panel.youTab.getForeground());
			assertFalse(Color.WHITE.equals(panel.monstersTab.getForeground()));
			final List<String> texts = new ArrayList<>();
			collectLabelTexts(panel.youBlock, texts);
			collectLabelTexts(panel.youPicture, texts);
			assertTrue(texts.contains("Themes") && texts.contains("Your health"));
			assertFalse(texts.contains("Customise") || texts.contains("Same on both bars"));
			assertEquals(1, panel.youWords.size());
			assertEquals("one bar", BarPreview.states(BarThemes.GAME, 0x2F6BFF, BarSize.MEDIUM).getHeight() / 2,
				panel.youPicture.getIcon().getIconHeight());
			final BufferedImage square = (BufferedImage) ((ImageIcon) panel.youWords.get(0).getIcon()).getImage();
			assertEquals(BarPreview.youColours(BarThemes.GAME, 0x2F6BFF)[0], square.getRGB(4, 4) & 0xFFFFFF);
			final int green = square.getRGB(4, 4);
			assertTrue("the Game look's health is green", (green >> 8 & 255) > (green >> 16 & 255));
			assertEquals(14, panel.youTiles.length);
			for (int[] tile : new int[][]{{0, 0}, {1, 1}})
			{
				// the monsters' Game tile has the blue piece on its way, the player's own never
				final BufferedImage game = picture(tile[0] == 0 ? panel.youTiles[0] : panel.tiles[0]);
				int blue = 0;
				for (int p : game.getRGB(0, 0, game.getWidth(), game.getHeight(), null, 0, game.getWidth()))
				{
					blue += (p & 0xFFFFFF) == 0x2F6BFF ? 1 : 0;
				}
				assertEquals(tile[1] == 1, blue > 0);
			}
			assertEquals("The game's own bar.", panel.youTiles[0].getToolTipText());
			assertEquals("Game", panel.youTileNames[0].getText());
			assertEquals(Color.WHITE, panel.youTileNames[0].getForeground());
			assertTrue(w.none());

			final javax.swing.Icon before = panel.youPicture.getIcon();
			press(panel.youTiles[3]);
			assertEquals(Arrays.asList(BarThemeChoice.DRAGON), w.you);
			assertEquals(Color.WHITE, panel.youTileNames[3].getForeground());
			assertFalse(Color.WHITE.equals(panel.youTileNames[0].getForeground()));
			assertTrue("nothing else is written", w.themes.isEmpty() && w.bossThemes.isEmpty());
			assertEquals(BarThemeChoice.DRAGON, panel.chosen);
			assertEquals(BossThemeChoice.FROST, panel.bossChosen);

			panel.setYou(BarThemeChoice.STARRY_SKY);
			assertEquals(Color.WHITE, panel.youTileNames[12].getForeground());
			assertNotSame(before, panel.youPicture.getIcon());
			press(panel.monstersTab);
			press(panel.tiles[5]);
			assertEquals("the other tabs leave it alone", BarThemeChoice.STARRY_SKY, panel.youChosen);
			assertEquals(1, w.you.size());
			return null;
		});
	}

	@Test
	public void theYouThemeGoesBetweenThePanelAndTheSetting() throws Exception
	{
		youTheme = BarThemeChoice.FROST;
		final CustomHealthbarsPanel panel = startedPanel();
		assertEquals(BarThemeChoice.FROST, onSwing(() -> panel.youChosen));
		assertNotNull(onSwing(() -> panel.youPicture.getIcon()));
		youTheme = BarThemeChoice.ROYAL;
		plugin.onConfigChanged(changed("youTheme"));
		assertEquals(BarThemeChoice.ROYAL, onSwing(() -> panel.youChosen));
		onSwing(() ->
		{
			press(panel.youTiles[3]);
			return null;
		});
		verify(configManager).setConfiguration(CustomHealthbarsConfig.GROUP, "youTheme", BarThemeChoice.DRAGON);
		plugin.shutDown();
	}

	/** Lot T5, X13: the Boss bar tab's Customise rows write the boss bar's tweaks; the notes. */
	@Test
	public void theBossCustomiseRowsWriteTheBossTweaks() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			press(panel.customiseLink);
			panel.setBar(BarThemeChoice.RUNESTONE, "", BarSize.MEDIUM, 0x2F6BFF);
			panel.setBoss(BossThemeChoice.SAME, "", false, false);
			assertFalse(panel.bossRows.isVisible());
			assertTrue(panel.sameNote.isVisible());
			assertEquals("Uses the monsters' look.", panel.sameNote.getText());
			assertFalse(panel.bossGameNote.isVisible());

			panel.setBoss(BossThemeChoice.GAME, "", false, false);
			assertTrue(panel.bossRows.isVisible());
			assertFalse(panel.sameNote.isVisible());
			assertTrue(panel.bossGameNote.isVisible());
			assertEquals("Fill, glow and emblem show on a theme, not on Game.", panel.bossGameNote.getText());
			assertEquals(panel.bossGameNote.getText(), panel.gameNote.getText());
			press(panel.bossDamageChoices.get(1));
			onChange(w).accept(new Color(0x00FFAA));
			fire(panel);
			assertEquals(Arrays.asList("damage=00FFAA"), w.bossTweaks);

			w.bossTweaks.clear();
			panel.setBoss(BossThemeChoice.DRAGON, "", false, false);
			assertTrue(panel.bossRows.isVisible());
			assertFalse(panel.sameNote.isVisible());
			assertFalse(panel.bossGameNote.isVisible());
			assertEquals(2, panel.bossFillChoices.size());
			assertEquals(3, panel.bossGlowChoices.size());
			assertEquals(8, panel.bossEmblemChoices.size());
			assertEquals(2, panel.bossDamageChoices.size());
			for (List<JLabel> row : Arrays.asList(panel.bossFillChoices, panel.bossGlowChoices, panel.bossEmblemChoices,
				panel.bossDamageChoices))
			{
				assertEquals(Arrays.asList(0), chosen(row));
			}
			press(panel.bossGlowChoices.get(1));
			assertEquals(Arrays.asList("glow=off"), w.bossTweaks);
			assertTrue(w.tweaks.isEmpty());
			panel.setBoss(BossThemeChoice.DRAGON, "glow=off", false, false);
			press(panel.bossEmblemChoices.get(2));
			assertEquals("glow=off emblem=skull", w.bossTweaks.get(1));
			panel.setBoss(BossThemeChoice.DRAGON, "glow=off", false, false);
			press(panel.bossFillChoices.get(1));
			assertEquals("Fill colour", w.picks.get(w.picks.size() - 1)[0]);
			assertEquals(0xF04E1A, ((Color) w.picks.get(w.picks.size() - 1)[1]).getRGB() & 0xFFFFFF);
			onChange(w).accept(new Color(0x123456));
			fire(panel);
			assertEquals("fill=123456 glow=off", w.bossTweaks.get(2));
			assertTrue(w.tweaks.isEmpty());
			return null;
		});
	}

	/** Each tab shows its own two bars, every one under its words and a square of the colour the theme gives it. */
	@Test
	public void thePreviewSaysWhatItsBarsAre() throws Exception
	{
		Engine.use(EngineThemeTest.GSON);
		final CustomHealthbarsPanel panel = onSwing(() -> previewPanel(BarThemeChoice.STARRY_SKY, new ArrayList<>(), new int[1]));
		onSwing(() ->
		{
			panel.setBoss(BossThemeChoice.GAME, "", false, false);
			panel.setBar(BarThemeChoice.STARRY_SKY, "", BarSize.MEDIUM, 0x2F6BFF);
			layOut(panel, PluginPanel.PANEL_WIDTH);
			assertTrue(shownIn(panel.statesPicture, panel) && !shownIn(panel.plaquePicture, panel));
			final int[] sky = BarPreview.stateColours(BarThemes.STARRY_SKY, 0x2F6BFF);
			assertTrue("purple " + Integer.toHexString(sky[0]), (sky[0] >> 16 & 255) > 2 * (sky[0] >> 8 & 255)
				&& (sky[0] & 255) > 2 * (sky[0] >> 8 & 255));
			assertTrue("orange " + Integer.toHexString(sky[1]), (sky[1] >> 16 & 255) > (sky[1] >> 8 & 255) + 50
				&& (sky[1] >> 8 & 255) > 2 * (sky[1] & 255));
			assertEquals("the damage colour", 0x2F6BFF, BarPreview.stateColours(BarThemes.GAME, 0x2F6BFF)[0]);
			final int flame = BarPreview.stateColours(BarThemes.INFERNO, 0x2F6BFF)[0];
			assertTrue("blue flames " + Integer.toHexString(flame), (flame & 255) > (flame >> 16 & 255) + 50);
			final Object[][] sides = {{panel.monsterWords, panel.statesPicture, BarThemes.STARRY_SKY},
				{panel.bossWords, panel.plaquePicture, BarThemes.GAME}};
			for (Object[] side : sides)
			{
				@SuppressWarnings("unchecked")
				final List<JLabel> words = (List<JLabel>) side[0];
				final JLabel picture = (JLabel) side[1];
				if (picture == panel.plaquePicture)
				{
					press(panel.bossTab);
					layOut(panel, PluginPanel.PANEL_WIDTH);
					assertTrue(shownIn(panel.plaquePicture, panel) && !shownIn(panel.statesPicture, panel));
				}
				final int cell = picture.getIcon().getIconHeight() / 2;
				assertEquals("nothing is cut or stretched", 2 * cell, picture.getHeight());
				final int[] colours = BarPreview.stateColours((BarTheme) side[2], 0x2F6BFF);
				assertEquals(2, words.size());
				for (int k = 0; k < 2; k++)
				{
					final JLabel word = words.get(k);
					assertEquals(CustomHealthbarsPanel.STATE_WORDS[k], word.getText());
					assertNotNull("a word more on hover", word.getToolTipText());
					assertEquals("over its own bar", k * cell, word.getY());
					assertEquals("the words fit", word.getText(), clipped(word));
					assertTrue(word.getPreferredSize().width <= word.getWidth());
					final BufferedImage square = (BufferedImage) ((ImageIcon) word.getIcon()).getImage();
					assertEquals("bar " + k, colours[k], square.getRGB(4, 4) & 0xFFFFFF);
				}
			}
			return null;
		});
	}

	/** A row is shown only on a theme that answers to it: no Damage on Starry sky (its damage is painted). */
	@Test
	public void aThemeShowsOnlyTheRowsItAnswersTo() throws Exception
	{
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(new Writes()));
		onSwing(() ->
		{
			press(panel.customiseLink);
			final Object[][] cases = {{BarThemeChoice.DRAGON, BossThemeChoice.DRAGON, true, true},
				{BarThemeChoice.STARRY_SKY, BossThemeChoice.STARRY_SKY, false, false},
				{BarThemeChoice.STAINED_GLASS, BossThemeChoice.STAINED_GLASS, false, true},
				{BarThemeChoice.INFERNO, BossThemeChoice.INFERNO, false, true},
				{BarThemeChoice.GAME, BossThemeChoice.GAME, true, true}};
			for (Object[] c : cases)
			{
				panel.setBar((BarThemeChoice) c[0], "", BarSize.MEDIUM, 0x2F6BFF);
				panel.setBoss((BossThemeChoice) c[1], "", false, false);
				for (List<JLabel> row : Arrays.asList(panel.fillChoices, panel.glowChoices, panel.emblemChoices,
					panel.bossFillChoices, panel.bossGlowChoices, panel.bossEmblemChoices))
				{
					assertEquals(c[0] + " fill, glow, emblem", c[2], rowShown(row));
				}
				for (List<JLabel> row : Arrays.asList(panel.damageChoices, panel.bossDamageChoices))
				{
					assertEquals(c[0] + " damage", c[3], rowShown(row));
				}
				assertTrue(rowShown(panel.sizeChoices));
			}
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0x2F6BFF);
			panel.setBoss(BossThemeChoice.STARRY_SKY, "", false, false);
			assertTrue("each tab by its own theme", rowShown(panel.damageChoices) && !rowShown(panel.bossDamageChoices));
			return null;
		});
	}

	/** Lot T5, X14: the Damage rows: "Theme" and a swatch on the Damage colour setting or the tweak's colour. */
	@Test
	public void theDamageRowWritesTheDamageColour() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			press(panel.customiseLink);
			panel.setBar(BarThemeChoice.DRAGON, "glow=off", BarSize.MEDIUM, 0x2F6BFF);
			assertEquals(2, panel.damageChoices.size());
			assertEquals("Theme", panel.damageChoices.get(0).getText());
			assertNotNull(panel.damageChoices.get(1).getIcon());
			assertEquals(Arrays.asList(0), chosen(panel.damageChoices));
			final JLabel swatch = panel.damageChoices.get(1);
			assertEquals(0x2F6BFF, swatchColour(swatch));

			press(swatch);
			assertEquals("Damage colour", w.picks.get(w.picks.size() - 1)[0]);
			assertEquals(0x2F6BFF, ((Color) w.picks.get(w.picks.size() - 1)[1]).getRGB() & 0xFFFFFF);
			onClose(w).accept(new Color(0x2F6BFF));
			assertTrue(w.tweaks.isEmpty());
			press(swatch);
			onChange(w).accept(new Color(0xFF8800));
			assertTrue(w.tweaks.isEmpty());
			fire(panel);
			assertEquals(Arrays.asList("glow=off damage=FF8800"), w.tweaks);

			panel.setBar(BarThemeChoice.DRAGON, "glow=off damage=FF8800", BarSize.MEDIUM, 0x2F6BFF);
			assertEquals(Arrays.asList(1), chosen(panel.damageChoices));
			assertEquals(0xFF8800, swatchColour(swatch));
			assertTrue(samePixels(BarPreview.tile(BarTweaks.NONE.withDamage(0xFF8800).apply(BarThemes.RUNESTONE), 0xFF8800),
				picture(panel.tiles[BarThemeChoice.RUNESTONE.ordinal()])));
			press(panel.damageChoices.get(0));
			assertEquals("glow=off", w.tweaks.get(1));
			panel.setBar(BarThemeChoice.DRAGON, "", BarSize.MEDIUM, 0xFF3399);
			assertEquals(0xFF3399, swatchColour(swatch));

			panel.setBoss(BossThemeChoice.DRAGON, "", false, false);
			press(panel.bossDamageChoices.get(1));
			onChange(w).accept(new Color(0x00FFAA));
			fire(panel);
			assertEquals(Arrays.asList("damage=00FFAA"), w.bossTweaks);
			return null;
		});
	}

	/** The eleven monster tiles are drawn with the damage colour when one is set, not with the damage colour. */
	@Test
	public void theTilesShowTheDamageColour() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			panel.setBar(BarThemeChoice.DRAGON, "damage=FF8800", BarSize.MEDIUM, 0x00FFFF);
			final int chip = BarTweaks.parse("damage=FF8800").chip(0x00FFFF);
			for (BarThemeChoice choice : new BarThemeChoice[]{BarThemeChoice.GAME, BarThemeChoice.RUNESTONE})
			{
				final BarTheme theme = BarTweaks.NONE.withDamage(0xFF8800).apply(choice.theme);
				assertTrue(choice.toString(), samePixels(BarPreview.tile(theme, chip), picture(panel.tiles[choice.ordinal()])));
			}
			// The Game tile is the one that shows the chip colour as handed (a theme's own chip ramp overrides it).
			final BarTheme game = BarTweaks.NONE.withDamage(0xFF8800).apply(BarThemeChoice.GAME.theme);
			assertFalse(samePixels(BarPreview.tile(game, 0x00FFFF), picture(panel.tiles[BarThemeChoice.GAME.ordinal()])));
			return null;
		});
	}

	/** Lot T5, X15: the switches "At bosses" mark at once and write their settings. */
	@Test
	public void theAtBossesSwitchesWriteTheirSettings() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			panel.setBoss(BossThemeChoice.SAME, "", false, false);
			for (List<JLabel> row : Arrays.asList(panel.instancesChoices, panel.bossBarChoices))
			{
				assertEquals("On", row.get(0).getText());
				assertEquals("Off", row.get(1).getText());
				assertEquals(Arrays.asList(1), chosen(row));
			}
			final List<String> texts = new ArrayList<>();
			collectLabelTexts(panel.bossBlock, texts);
			for (String text : new String[]{"At bosses", "Work in instances", "Work with a boss bar",
				"The damage on its way and the kill shot at a boss need these."})
			{
				assertTrue(text, texts.contains(text));
			}
			press(panel.instancesChoices.get(0));
			assertEquals(Arrays.asList(true), w.instances);
			assertEquals(Arrays.asList(0), chosen(panel.instancesChoices));
			press(panel.bossBarChoices.get(0));
			assertEquals(Arrays.asList(true), w.bossBar);
			assertEquals(Arrays.asList(0), chosen(panel.bossBarChoices));

			panel.setBoss(BossThemeChoice.SAME, "", true, true);
			assertEquals(Arrays.asList(0), chosen(panel.instancesChoices));
			assertEquals(Arrays.asList(0), chosen(panel.bossBarChoices));
			press(panel.instancesChoices.get(1));
			press(panel.bossBarChoices.get(1));
			assertEquals(Arrays.asList(true, false), w.instances);
			assertEquals(Arrays.asList(true, false), w.bossBar);
			return null;
		});
	}

	/** Lot T5, X16: the plaque is drawn in the boss bar's look, the states in the monsters'. */
	@Test
	public void thePreviewIsTheBossLook() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			panel.setBoss(BossThemeChoice.SAME, "", false, false);
			assertEquals("nothing drawn before setBar", 0, w.plaques.size());
			panel.setBar(BarThemeChoice.RUNESTONE, "fill=FF4FBE", BarSize.MEDIUM, 0x2F6BFF);
			Object[] last = w.plaques.get(w.plaques.size() - 1);
			assertEquals(BarTweaks.parse("fill=FF4FBE").apply(BarThemes.RUNESTONE), last[0]);
			assertEquals(0x2F6BFF, last[1]);

			panel.setBoss(BossThemeChoice.DRAGON, "emblem=none damage=00FFAA", false, false);
			last = w.plaques.get(w.plaques.size() - 1);
			assertEquals(BarTweaks.parse("emblem=none damage=00FFAA").apply(BarThemes.DRAGON), last[0]);
			assertEquals(0x00FFAA, last[1]);
			assertTrue(samePixels(BarPreview.states(BarTweaks.parse("fill=FF4FBE").apply(BarThemes.RUNESTONE), 0x2F6BFF,
				BarSize.MEDIUM), (BufferedImage) ((ImageIcon) panel.statesPicture.getIcon()).getImage()));

			panel.setBar(BarThemeChoice.RUNESTONE, "damage=FF8800", BarSize.MEDIUM, 0x2F6BFF);
			last = w.plaques.get(w.plaques.size() - 1);
			assertEquals(0x00FFAA, last[1]);
			assertTrue(samePixels(BarPreview.states(BarTweaks.parse("damage=FF8800").apply(BarThemes.RUNESTONE), 0xFF8800,
				BarSize.MEDIUM), (BufferedImage) ((ImageIcon) panel.statesPicture.getIcon()).getImage()));

			panel.setBoss(BossThemeChoice.GAME, "damage=00FFAA", false, false);
			last = w.plaques.get(w.plaques.size() - 1);
			assertSame(BarThemes.GAME, last[0]);
			assertEquals(0x00FFAA, last[1]);
			return null;
		});
	}

	/** Lot T5, X17: a change of the four boss settings reaches the panel; its presses write them while it lives. */
	@Test
	public void aBossChangeReachesThePanel() throws Exception
	{
		final RuneliteColorPicker picker = Mockito.mock(RuneliteColorPicker.class);
		when(colorPickerManager.create(Mockito.nullable(java.awt.Window.class), any(), any(), Mockito.anyBoolean()))
			.thenReturn(picker);
		plugin.startUp();
		final ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(clientToolbar).addNavigation(button.capture());
		final CustomHealthbarsPanel panel = (CustomHealthbarsPanel) button.getValue().getPanel();

		bossTheme = BossThemeChoice.DRAGON;
		final javax.swing.Icon before = onSwing(panel.plaquePicture::getIcon);
		plugin.onConfigChanged(changed("bossTheme"));
		assertEquals(BossThemeChoice.DRAGON, onSwing(() -> panel.bossChosen));
		assertNotSame(before, onSwing(panel.plaquePicture::getIcon));
		bossTweaks = "emblem=none";
		plugin.onConfigChanged(changed("bossTweaks"));
		assertEquals("emblem=none", onSwing(() -> panel.bossTweaks.format()));
		inInstances = false;
		plugin.onConfigChanged(changed("inInstances"));
		assertEquals(Arrays.asList(1), onSwing(() -> chosen(panel.instancesChoices)));
		inInstances = true;
		plugin.onConfigChanged(changed("inInstances"));
		assertEquals(Arrays.asList(0), onSwing(() -> chosen(panel.instancesChoices)));
		withBossBar = false;
		plugin.onConfigChanged(changed("withBossBar"));
		assertEquals(Arrays.asList(1), onSwing(() -> chosen(panel.bossBarChoices)));
		withBossBar = true;
		plugin.onConfigChanged(changed("withBossBar"));
		assertEquals(Arrays.asList(0), onSwing(() -> chosen(panel.bossBarChoices)));
		final javax.swing.Icon kept = onSwing(panel.plaquePicture::getIcon);
		plugin.onConfigChanged(changed("healthBar"));
		SwingUtilities.invokeAndWait(() ->
		{
		});
		assertSame(kept, onSwing(panel.plaquePicture::getIcon));

		onSwing(() ->
		{
			press(panel.bossTiles[1]);
			press(panel.bossGlowChoices.get(1));
			press(panel.instancesChoices.get(1));
			press(panel.bossBarChoices.get(1));
			press(panel.bossDamageChoices.get(1));
			return null;
		});
		verify(configManager).setConfiguration("custom-healthbars", "bossTheme", BossThemeChoice.RUNESTONE);
		verify(configManager).setConfiguration("custom-healthbars", "bossTweaks", "glow=off emblem=none");
		verify(configManager).setConfiguration("custom-healthbars", "inInstances", false);
		verify(configManager).setConfiguration("custom-healthbars", "withBossBar", false);
		final ArgumentCaptor<java.util.function.Consumer<Color>> change = ArgumentCaptor.forClass(
			java.util.function.Consumer.class);
		verify(picker).setOnColorChange(change.capture());

		plugin.shutDown();
		Mockito.clearInvocations(configManager);
		onSwing(() ->
		{
			press(panel.bossTiles[1]);
			press(panel.bossGlowChoices.get(1));
			press(panel.instancesChoices.get(1));
			press(panel.bossBarChoices.get(1));
			change.getValue().accept(new Color(0x123456));
			fire(panel);
			return null;
		});
		Mockito.verifyNoInteractions(configManager);
	}

	/** Lot T5, X18: both tabs fit the sidebar. */
	@Test
	public void theBothTabsFitThePanel() throws Exception
	{
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(new Writes()));
		onSwing(() ->
		{
			press(panel.customiseLink);
			panel.setBar(BarThemeChoice.DRAGON, "fill=22C777 glow=FFAA00 emblem=skull damage=FF8800", BarSize.LARGE,
				0x2F6BFF);
			panel.setBoss(BossThemeChoice.DRAGON, "glow=off emblem=star damage=00FFAA", true, false);
			for (JLabel tab : new JLabel[]{panel.monstersTab, panel.bossTab})
			{
				press(tab);
				layOut(panel, PluginPanel.PANEL_WIDTH);
				final Component card = barCard(panel);
				final List<Component> parts = new ArrayList<>();
				collect(card, parts);
				for (Component part : parts)
				{
					if (part == card)
					{
						continue;
					}
					final Rectangle in = inCard(part, card);
					assertTrue(part + " is " + part.getWidth() + " px wide", part.getWidth() <= 193);
					assertTrue(part + " starts at " + in.x, in.x >= 8);
					assertTrue(part + " ends at " + (in.x + in.width), in.x + in.width <= card.getWidth() - 8);
					assertTrue(part + " ends at " + (in.y + in.height), in.y + in.height <= card.getHeight());
				}
				final List<List<JLabel>> rows = tab == panel.monstersTab
					? Arrays.asList(panel.fillChoices, panel.glowChoices, panel.emblemChoices, panel.sizeChoices,
					panel.damageChoices)
					: Arrays.asList(panel.bossFillChoices, panel.bossGlowChoices, panel.bossEmblemChoices,
					panel.bossDamageChoices, panel.instancesChoices, panel.bossBarChoices);
				final int[] sizes = tab == panel.monstersTab ? new int[]{2, 3, 8, 3, 2} : new int[]{2, 3, 8, 2, 2, 2};
				for (int r = 0; r < rows.size(); r++)
				{
					assertEquals(tab.getText() + " row " + r, sizes[r], rows.get(r).size());
					for (JLabel choice : rows.get(r))
					{
						assertTrue(choice + " is laid out", choice.getWidth() > 0 && parts.contains(choice));
					}
				}
				if (tab == panel.bossTab)
				{
					final Rectangle t0 = inCard(panel.bossTiles[0], card);
					assertEquals(t0.x, inCard(panel.bossTiles[2], card).x);
					assertEquals(t0.y, inCard(panel.bossTiles[1], card).y);
				}
			}
			return null;
		});
	}

	/** Lot T5, X19: the world's guard and the plugin's own are read at each tick. */
	@Test
	public void theWorldGateIsReadEachTick()
	{
		inInstances = false;
		withBossBar = false;
		plugin.startUp();
		assertFalse(plugin.worldAllowed());
		assertFalse(plugin.active());
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		plugin.onGameTick(new GameTick());
		assertTrue(plugin.worldAllowed());
		assertTrue(plugin.active());

		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.SEASONAL));
		plugin.onGameTick(new GameTick());
		assertFalse(plugin.worldAllowed());
		assertFalse(plugin.active());

		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		final WorldView instance = Mockito.mock(WorldView.class);
		when(instance.isInstance()).thenReturn(true);
		when(client.getTopLevelWorldView()).thenReturn(instance);
		plugin.onGameTick(new GameTick());
		assertTrue(plugin.worldAllowed());
		assertFalse(plugin.active());

		when(instance.isInstance()).thenReturn(false);
		when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(2500);
		plugin.onGameTick(new GameTick());
		assertTrue(plugin.worldAllowed());
		assertFalse(plugin.active());

		plugin.shutDown();
		assertFalse(plugin.worldAllowed());
	}

	/** Lot T5, X21: the Customise rows of both tabs are folded away until the link opens them. */
	@Test
	public void customiseIsFoldedAway() throws Exception
	{
		final Writes w = new Writes();
		final CustomHealthbarsPanel panel = onSwing(() -> customPanel(w));
		onSwing(() ->
		{
			panel.setBar(BarThemeChoice.DRAGON, "glow=off", BarSize.MEDIUM, 0x2F6BFF);
			panel.setBoss(BossThemeChoice.DRAGON, "", false, false);
			assertFalse(panel.customiseOpen);
			assertEquals("Show", panel.customiseLink.getText());
			final List<List<JLabel>> rows = Arrays.asList(panel.fillChoices, panel.glowChoices, panel.emblemChoices,
				panel.sizeChoices, panel.damageChoices);
			for (List<JLabel> row : rows)
			{
				assertFalse(shownIn(row.get(0), panel));
			}
			assertFalse(shownIn(panel.gameNote, panel));
			layOut(panel, PluginPanel.PANEL_WIDTH);
			final int folded = barCard(panel).getHeight();
			final javax.swing.Icon plaque = panel.plaquePicture.getIcon();

			press(panel.customiseLink);
			assertTrue(panel.customiseOpen);
			assertEquals("Hide", panel.customiseLink.getText());
			for (List<JLabel> row : rows)
			{
				assertTrue(shownIn(row.get(0), panel));
			}
			assertTrue("no writer called", w.none());
			assertSame(plaque, panel.plaquePicture.getIcon());
			layOut(panel, PluginPanel.PANEL_WIDTH);
			assertTrue("folded " + folded + ", open " + barCard(panel).getHeight(), folded < barCard(panel).getHeight());

			panel.setBar(BarThemeChoice.DRAGON, "glow=off", BarSize.MEDIUM, 0x2F6BFF);
			press(panel.bossTab);
			assertTrue(panel.customiseOpen);
			assertEquals("Hide", panel.bossCustomiseLink.getText());
			assertTrue(shownIn(panel.bossRows, panel));

			press(panel.bossCustomiseLink);
			assertFalse(panel.customiseOpen);
			assertEquals("Show", panel.bossCustomiseLink.getText());
			assertEquals("Show", panel.customiseLink.getText());
			assertFalse(shownIn(panel.bossRows, panel));
			press(panel.monstersTab);
			for (List<JLabel> row : rows)
			{
				assertFalse(shownIn(row.get(0), panel));
			}
			return null;
		});
	}
}
