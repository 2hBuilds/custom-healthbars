package com.customhealthbars;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.client.ui.FontManager;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Lot E2: the plug between the engine and the overlays, the panel, the previews and the demo, over the three themes.
 * The checks of the old engines' tests that are about the plug, not about the old painters.
 */
public class EnginePlugTest
{
	static final int DAMAGE = 0x2F6BFF;
	private static final int GROUND = 0xFF202020;
	/** The boss bar's three picture themes. */
	private static final BossThemeChoice[] BOSS = {BossThemeChoice.STAINED_GLASS, BossThemeChoice.STARRY_SKY,
		BossThemeChoice.INFERNO};
	/** The three that monster bars offer. */
	static final BarThemeChoice[] MONSTER = {BarThemeChoice.STAINED_GLASS, BarThemeChoice.STARRY_SKY,
		BarThemeChoice.INFERNO};

	@Before
	public void engine()
	{
		Engine.use(EngineThemeTest.GSON);
	}

	/** The settings the two overlays read, changeable by a test. */
	static class Settings implements CustomHealthbarsConfig
	{
		BossThemeChoice boss = BossThemeChoice.STAINED_GLASS;
		BarNumber number = BarNumber.OFF;
		String bossTweaks = "";
		BarThemeChoice theme = BarThemeChoice.STAINED_GLASS;
		BarSize size = BarSize.GAME;
		String tweaks = "";

		@Override
		public BossThemeChoice bossTheme()
		{
			return boss;
		}

		@Override
		public BarNumber barNumber()
		{
			return number;
		}

		@Override
		public String bossTweaks()
		{
			return bossTweaks;
		}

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

		@Override
		public String barTweaks()
		{
			return tweaks;
		}
	}

	private static BossBarOverlay overlay(Settings s)
	{
		return new BossBarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), s);
	}

	static BossBarOverlay overlay(BossThemeChoice c)
	{
		final Settings s = new Settings();
		s.boss = c;
		return overlay(s);
	}

	private static BossHud hud(int y, int boxW, int boxH, int hp, int sure, boolean kill)
	{
		final BossHud hud = new BossHud();
		hud.boxX = 40;
		hud.boxY = y;
		hud.boxW = boxW;
		hud.boxH = boxH;
		hud.innerX = 45;
		hud.innerY = y + 20;
		hud.innerW = boxW - 10;
		hud.innerH = 17;
		hud.hp = hp;
		hud.max = 2500;
		hud.tracked = sure > 0 || kill ? BarValues.of(2500, hp, sure, sure, 0, kill) : null;
		return hud;
	}

	private static BossHud hud(int boxW, int hp)
	{
		return hud(60, boxW, 42, hp, 0, false);
	}

	private static int[] pixelsOf(BufferedImage image)
	{
		return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
	}

	/** A 1300 x 160 canvas with the game's strip on rows y + 20 .. y + 36 of a box at y 60, and a text pixel. */
	private static BufferedImage canvas()
	{
		final BufferedImage image = new BufferedImage(1300, 160, BufferedImage.TYPE_INT_ARGB_PRE);
		final int[] px = pixelsOf(image);
		Arrays.fill(px, GROUND);
		for (int y = 80; y <= 96; y++)
		{
			for (int x = 45; x <= 1294; x++)
			{
				px[y * 1300 + x] = x <= 255 ? 0xFF00C800 : 0xFFC80000;
			}
		}
		px[85 * 1300 + 150] = 0xFFEAEAEA;
		return image;
	}

	/** One frame of the boss bar on a fresh canvas. */
	private static int[] show(BossBarOverlay overlay, BossHud hud, long now, boolean still)
	{
		final BufferedImage image = canvas();
		final Graphics2D g = image.createGraphics();
		overlay.show(g, pixelsOf(image), image.getWidth(), image.getHeight(), hud, now, still);
		g.dispose();
		return pixelsOf(image);
	}

	/** A fresh engine bar of the theme at a box's fitted width. */
	private static EngineBar fresh(BossThemeChoice c, int boxW)
	{
		final EngineBar b = EngineBar.of(c.theme.picture);
		assertNotNull(c.toString(), b);
		b.widthFor(b.fitWidth(boxW));
		return b;
	}

	/** The pixels of a fresh bar's still frame of the state the overlay last showed. */
	private static int[] stillOf(BossThemeChoice c, int boxW, BossBarOverlay o, int damage, int light)
	{
		final EngineBar b = fresh(c, boxW);
		final BarFrame f = o.frame;
		b.frame(f.health, f.chip, f.unsure, f.kill, damage, light);
		return b.pixels();
	}

	/**
	 * The pixels of a fresh bar's moving frame (no hit recorded) of the state the overlay last showed, at Light 0: with
	 * the glow on, a baked frame depends a little on the frames before it (M2's tolerance).
	 */
	private static int[] movingOf(BossThemeChoice c, int boxW, BossBarOverlay o, long now)
	{
		final EngineBar b = fresh(c, boxW);
		final BarFrame f = o.frame;
		b.moving(BarMotion.art(now), f.health, f.chip, f.unsure, f.kill, DAMAGE, 0, BarMotion.art(o.motion.chipAt()));
		return b.pixels();
	}

	// ---- 1: one kept image --------------------------------------------------------------------------------------------

	@Test
	public void aQuietBarIsOneImage()
	{
		for (BossThemeChoice c : BOSS)
		{
			for (int boxW : new int[]{330, 600})
			{
				final String at = c + " " + boxW;
				final BossBarOverlay o = overlay(c);
				show(o, hud(boxW, 1827), 1000, true);
				final PictureBar bar = o.bar;
				final int[] px = bar.pixels();
				final long stamp = bar.stamp();
				assertEquals(at, 1, stamp);
				for (int i = 1; i < 100; i++)
				{
					show(o, hud(boxW, 1827), 1000 + 16 * i, true);
				}
				assertSame(at, bar, o.bar);
				assertSame(at, px, bar.pixels());
				assertEquals(at, stamp, bar.stamp());
				assertNull(at + ": no skin for a picture theme", o.skin);
				show(o, hud(boxW, 1500), 2700, true);
				assertEquals(at + ": a new state composes once", stamp + 1, bar.stamp());
				assertSame(at, px, bar.pixels());
			}
		}
	}

	@Test
	public void framesBetweenGridStepsAreKeptAndTheArtRunsAtMost25TimesASecond()
	{
		for (BossThemeChoice c : BOSS)
		{
			for (int boxW : new int[]{330, 600})
			{
				final String at = c + " " + boxW;
				final BossBarOverlay o = overlay(c);
				show(o, hud(boxW, 1827), 1000, false);
				final PictureBar bar = o.bar;
				final long first = bar.stamp();
				for (long now = 1010; now <= 1030; now += 10)
				{
					show(o, hud(boxW, 1827), now, false);
				}
				assertEquals(at + ": between two grid steps", first, bar.stamp());
				for (long now = 1040; now < 2000; now += 10)
				{
					show(o, hud(boxW, 1827), now, false);
				}
				final long composes = bar.stamp() - first + 1;
				assertTrue(at + ": " + composes + " composes in a second", composes > 1 && composes <= 25);
			}
		}
	}

	// ---- 2, 3: the Game look ------------------------------------------------------------------------------------------

	@Test
	public void otherBoxesDrawTheGameLook()
	{
		for (BossThemeChoice c : BOSS)
		{
			// a box's width less its fitted width is the theme's own; the range is of the fitted width, 60 to 1200
			final int in = 330 - fresh(c, 330).fitWidth(330);
			for (int[] box : new int[][]{{59 + in, 42}, {330, 40}, {1201 + in, 42}, {600, 40}})
			{
				final String at = c + " " + box[0] + " x " + box[1];
				final BossBarOverlay o = overlay(c);
				final int[] got = show(o, hud(60, box[0], box[1], 1827, 180, false), 1000, true);
				assertArrayEquals(at, show(overlay(BossThemeChoice.GAME), hud(60, box[0], box[1], 1827, 180, false), 1000, true),
					got);
				if (box[0] >= 330)
				{
					assertFalse(at + ": the Game strip was drawn", Arrays.equals(pixelsOf(canvas()), got));
				}
				assertFalse(at, o.picture(box[0], box[1]));
			}
			for (int boxW : new int[]{60 + in, 1200 + in})
			{
				final BossBarOverlay o = overlay(c);
				final int[] got = show(o, hud(boxW, 1827), 1000, true);
				assertTrue(c + " " + boxW, o.picture(boxW, 42));
				assertEquals(c + " " + boxW, 0, o.why);
				assertFalse(c + " " + boxW,
					Arrays.equals(show(overlay(BossThemeChoice.GAME), hud(boxW, 1827), 1000, true), got));
			}
		}
	}

	@Test
	public void aMissingPictureDrawsTheGameLook()
	{
		for (BossThemeChoice c : BOSS)
		{
			for (int boxW : new int[]{330, 600})
			{
				final BossBarOverlay o = overlay(c);
				o.artAbsent = true;
				assertArrayEquals(c + " " + boxW, show(overlay(BossThemeChoice.GAME), hud(boxW, 1827), 1000, true),
					show(o, hud(boxW, 1827), 1000, true));
				assertFalse(o.picture(boxW, 42));
				assertEquals(8, o.why);
			}
		}
		assertNull("an unknown picture has no bar", PictureBar.of("gold1"));
		assertEquals(8, overlay(BossThemeChoice.STAINED_GLASS).whyNot("gold1", 330, 42));
	}

	@Test
	public void aReasonIsLoggedOncePerChange()
	{
		for (BossThemeChoice c : BOSS)
		{
			final BossBarOverlay o = overlay(c);
			final int in = 330 - fresh(c, 330).fitWidth(330);
			final int[][] steps = {{1201 + in, 42, 0, 10, 1}, {1300, 42, 0, 10, 2}, {600, 42, 0, 0, 2}, {600, 42, 1, 8, 3},
				{330, 40, 1, 9, 4}};
			for (int[] s : steps)
			{
				o.artAbsent = s[2] == 1;
				for (int i = 0; i < 50; i++)
				{
					show(o, hud(60, s[0], s[1], 1827, 0, false), 1000 + 16 * i, true);
				}
				assertEquals(c + " " + s[0] + " x " + s[1], s[3], o.why);
				assertEquals(c + " " + s[0] + " x " + s[1], s[4], o.whyLogs);
			}
		}
	}

	/** The boss bar is blocked exactly when it does not show, and each cause has its own number. */
	@Test
	public void theBlockedReasonsMirrorShows()
	{
		for (int m = 0; m < 1 << 15; m++)
		{
			final boolean[] b = new boolean[15];
			for (int i = 0; i < 15; i++)
			{
				b[i] = (m >> i & 1) == 1;
			}
			final int blocked = BossHud.blocked(b[0], b[1], b[2] ? 1 : 0, b[3] ? 1 : 0, b[4] ? 1 : 0, b[5] ? 1 : 0,
				b[6] ? 1 : 0, b[7] ? 1 : 0, b[8] ? 1 : 0, b[9] ? 1 : 0, b[10] ? 1 : 0, b[11], b[12], b[13], b[14]);
			final boolean shows = BossHud.shows(b[0], b[1], b[2] ? 1 : 0, b[3] ? 1 : 0, b[4] ? 1 : 0, b[5] ? 1 : 0,
				b[6] ? 1 : 0, b[7] ? 1 : 0, b[8] ? 1 : 0, b[9] ? 1 : 0, b[10] ? 1 : 0, b[11], b[12], b[13], b[14]);
			assertEquals("combination " + m, shows, blocked == 0);
		}
		assertEquals(0, BossHud.blocked(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertEquals(BossHud.NO_BAR, BossHud.blocked(true, true, 0, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertEquals(BossHud.NO_BAR, BossHud.blocked(true, true, 1, 0, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertEquals(BossHud.NO_BAR, BossHud.blocked(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, false, true, false, false));
		assertEquals(1, BossHud.blocked(false, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertEquals(2, BossHud.blocked(true, false, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertEquals(3, BossHud.blocked(true, true, 1, 2500, 1, 0, 0, 0, 0, 0, 0, true, true, false, false));
		assertEquals(4, BossHud.blocked(true, true, 1, 2500, 0, 1, 0, 0, 0, 0, 0, true, true, false, false));
		assertEquals(5, BossHud.blocked(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, true, false));
		assertEquals(6, BossHud.blocked(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, true, false, true));
		assertEquals(7, BossHud.blocked(true, true, 1, 2500, 0, 0, 0, 0, 0, 0, 0, true, false, false, false));
	}

	@Test
	public void aWidthOutOfRangeIsOneMonsterLine()
	{
		for (BarThemeChoice c : MONSTER)
		{
			final BarSkins skins = new BarSkins();
			for (int i = 0; i < 20; i++)
			{
				skins.clear();
				assertNull(c.toString(), skins.get(c.theme, DAMAGE, 200, 5, BarSize.GAME).small);
			}
			assertEquals(c + ": inner width 200", 1, skins.whyLogs);
		}
	}

	// ---- 4: the panel -------------------------------------------------------------------------------------------------

	private static CustomHealthbarsPanel panel(List<String> written)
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
		}, written::add, on ->
		{
		}, on ->
		{
		}, you ->
		{
		});
	}

	@Test
	public void theBossTabOffersThePictures() throws Exception
	{
		final String[] names = {"Stained glass", "Starry sky", "Inferno"};
		final String[] pictures = {"dawn1", "starry1", "inferno1"};
		assertEquals(15, BossThemeChoice.values().length);
		SwingUtilities.invokeAndWait(() ->
		{
			final CustomHealthbarsPanel panel = panel(new ArrayList<>());
			panel.setBar(BarThemeChoice.RUNESTONE, "", BarSize.GAME, DAMAGE);
			assertEquals(14, panel.bossTiles.length);
			for (int k = 0; k < BOSS.length; k++)
			{
				final BossThemeChoice c = BOSS[k];
				assertSame(c, BossThemeChoice.values()[12 + k]);
				assertEquals(names[k], c.toString());
				assertEquals(pictures[k], c.lookFor(BarThemeChoice.DRAGON).picture);
				assertFalse(c.theme.plain);
				assertSame(c == BossThemeChoice.INFERNO ? null : c.choice, c.themeFor(BarThemeChoice.DRAGON));
				assertSame(c.theme, c.lookFor(BarThemeChoice.DRAGON));
				assertEquals(names[k], panel.bossTileNames[11 + k].getText());
				panel.setBoss(c, "", false, false);
				final BufferedImage tile = (BufferedImage) ((ImageIcon) ((JLabel) panel.bossTiles[11 + k].getComponent(0))
					.getIcon()).getImage();
				assertArrayEquals(names[k], pixelsOf(BarPreview.tile(c.theme, DAMAGE)), pixelsOf(tile));
				for (int i = 1; i <= 6; i++)
				{
					assertFalse(names[k] + " row " + i, panel.bossRows.getComponent(i).isVisible());
				}
				assertEquals(names[k] + ": Damage", c != BossThemeChoice.STARRY_SKY, panel.bossRows.getComponent(7).isVisible());
				assertTrue(names[k] + ": Light", panel.bossRows.getComponent(9).isVisible());
				panel.setBoss(BossThemeChoice.DRAGON, "", false, false);
				for (int i = 1; i <= 7; i++)
				{
					assertTrue(panel.bossRows.getComponent(i).isVisible());
				}
				assertFalse(panel.bossRows.getComponent(9).isVisible());
			}
		});
	}

	@Test
	public void theMonsterTabOffersThePictures()
	{
		assertEquals(14, BarThemeChoice.values().length);
		assertSame(BarThemeChoice.INFERNO, BarThemeChoice.values()[13]);
		assertEquals("Inferno", BarThemeChoice.INFERNO.toString());
		assertSame(BarThemeChoice.STAINED_GLASS, BarThemeChoice.values()[11]);
		assertSame(BarThemeChoice.STAINED_GLASS, BossThemeChoice.STAINED_GLASS.choice);
		assertSame(BarThemeChoice.STARRY_SKY, BossThemeChoice.STARRY_SKY.choice);
		final BarValues v = BarPreview.STATES[0];
		for (BarThemeChoice c : MONSTER)
		{
			final BufferedImage tile = BarPreview.monsterTile(c.theme, DAMAGE);
			assertEquals(c.toString(), Arrays.asList(64, 14), Arrays.asList(tile.getWidth(), tile.getHeight()));
			final int[] strip = EnginePlugMonsterTest.still(EnginePlugMonsterTest.small(c, 30, 5), BarPixels.health(v, 30), BarPixels.chip(v, 30),
				BarPixels.unsure(v, 30), v.kill);
			final BufferedImage ground = new BufferedImage(32, 7, BufferedImage.TYPE_INT_ARGB_PRE);
			Arrays.fill(pixelsOf(ground), 0xFF000000 | BarPreview.GROUND);
			final BufferedImage art = new BufferedImage(32, 7, BufferedImage.TYPE_INT_ARGB_PRE);
			System.arraycopy(strip, 0, pixelsOf(art), 0, strip.length);
			final Graphics2D g = ground.createGraphics();
			g.drawImage(art, 0, 0, null);
			g.dispose();
			for (int y = 0; y < 14; y++)
			{
				for (int x = 0; x < 64; x++)
				{
					assertEquals(c + " (" + x + ", " + y + ")", ground.getRGB(x / 2, y / 2), tile.getRGB(x, y));
				}
			}
		}
	}

	@Test
	public void theMonsterTabWritesTheChoice() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			final List<BarThemeChoice> themes = new ArrayList<>();
			final CustomHealthbarsPanel panel = new CustomHealthbarsPanel(() ->
			{
			}, () -> CustomHealthbarsConfig.SidebarIcon.WITH_COIN, icon ->
			{
			}, themes::add, on ->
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
			panel.setBar(BarThemeChoice.RUNESTONE, "", BarSize.GAME, DAMAGE);
			assertEquals(14, panel.tiles.length);
			for (int k = 0; k < MONSTER.length; k++)
			{
				assertEquals(MONSTER[k].toString(), panel.tileNames[11 + k].getText());
				final Component t = panel.tiles[11 + k];
				t.dispatchEvent(new MouseEvent(t, MouseEvent.MOUSE_PRESSED, 0L, 0, 5, 5, 1, false));
				assertEquals(MONSTER[k], themes.get(themes.size() - 1));
				assertEquals(k + 1, themes.size());
			}
		});
	}

	@Test
	public void theLightSliderWritesOnRelease() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			for (BossThemeChoice c : BOSS)
			{
				final List<String> written = new ArrayList<>();
				final CustomHealthbarsPanel panel = panel(written);
				panel.setBar(BarThemeChoice.RUNESTONE, "", BarSize.GAME, DAMAGE);
				panel.setBoss(c, "", false, false);
				assertEquals(100, panel.lightSlider.getValue());
				assertTrue("nothing written by setting the boss", written.isEmpty());
				panel.lightSlider.setValueIsAdjusting(true);
				panel.lightSlider.setValue(40);
				assertTrue("nothing written while dragging", written.isEmpty());
				panel.lightSlider.setValueIsAdjusting(false);
				assertEquals(Arrays.asList("light=40"), written);
				panel.lightSlider.setValue(100);
				assertEquals(Arrays.asList("light=40", ""), written);
				panel.setBoss(c, "light=150", false, false);
				assertEquals(150, panel.lightSlider.getValue());
				assertEquals("nothing written by the setting's own value", 2, written.size());
			}
		});
	}

	/** One {@code VK_RIGHT} event handed to the slider's own key listeners (an unshown panel gets none itself). */
	private static void key(JSlider slider, int id)
	{
		final KeyEvent e = new KeyEvent(slider, id, 1000L, 0, KeyEvent.VK_RIGHT, KeyEvent.CHAR_UNDEFINED);
		for (KeyListener l : slider.getKeyListeners())
		{
			if (id == KeyEvent.KEY_PRESSED)
			{
				l.keyPressed(e);
			}
			else
			{
				l.keyReleased(e);
			}
		}
	}

	@Test
	public void aHeldArrowKeyWritesOnce() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			final List<String> written = new ArrayList<>();
			final CustomHealthbarsPanel panel = panel(written);
			panel.setBar(BarThemeChoice.RUNESTONE, "", BarSize.GAME, DAMAGE);
			panel.setBoss(BossThemeChoice.STAINED_GLASS, "", false, false);
			final JSlider slider = panel.lightSlider;
			for (int i = 0; i < 20; i++)
			{
				key(slider, KeyEvent.KEY_PRESSED);
				slider.setValue(slider.getValue() + 1);
				assertTrue("nothing written while the key is held", written.isEmpty());
			}
			key(slider, KeyEvent.KEY_RELEASED);
			assertEquals(Collections.singletonList("light=" + slider.getValue()), written);
			key(slider, KeyEvent.KEY_RELEASED);
			assertEquals("no change, no write", 1, written.size());
			slider.setValue(60);
			assertEquals("light=60", written.get(1));
		});
	}

	@Test
	public void pictureThemesKeepEqualsHonest()
	{
		for (BossThemeChoice c : BOSS)
		{
			final BarTheme theme = c.theme;
			final BarTheme.Spec s = theme.spec();
			s.picture = null;
			assertNotEquals(c.toString(), theme, new BarTheme(s));
			assertEquals(theme, new BarTheme(theme.spec()));
			assertEquals(theme.hashCode(), new BarTheme(theme.spec()).hashCode());
			assertEquals(theme.picture, BarTweaks.parse("damage=FF4040").apply(theme).picture);
		}
	}

	// ---- 5: placement -------------------------------------------------------------------------------------------------

	/** The art's box on the game's box, the name at its place from the left, the number from the right: nothing else. */
	@Test
	public void theArtLiesOnTheBoxAndTheTextOnIt()
	{
		for (BossThemeChoice c : BOSS)
		{
			for (int boxW : new int[]{274, 330, 600})
			{
				final String at = c + " " + boxW;
				final Settings s = new Settings();
				s.boss = c;
				s.number = BarNumber.HP;
				final BossBarOverlay o = overlay(s);
				final BossHud hud = hud(boxW, 1827);
				hud.name = "Yama";
				final int[] got = show(o, hud, 1000, true);
				final EngineBar b = fresh(c, boxW);
				final BarFrame f = o.frame;
				final BufferedImage art = b.frame(f.health, f.chip, f.unsure, f.kill, DAMAGE, 100);
				assertEquals(at, b.width(), o.bar.width());
				assertEquals(at, b.fieldWidth() + b.width() - b.fieldWidth(), art.getWidth());
				final BufferedImage want = canvas();
				final Graphics2D g = want.createGraphics();
				g.drawImage(art, 40 - b.boxLeft(), 60 - b.boxTop(), null);
				final int[] plain = pixelsOf(want).clone();
				// the Inferno's name is bold; the other two stand on the number's line, in its font
				final Font nameFont = c == BossThemeChoice.INFERNO ? FontManager.getRunescapeBoldFont()
					: FontManager.getRunescapeSmallFont();
				BarPaint.lettering(g, "Yama", nameFont, 40 + b.nameX(), 60 + b.textY(),
					new Color(c.theme.nameColour), Color.BLACK, false, 1f);
				final String number = BarText.top(o.values, BarNumber.HP);
				assertNotNull(number);
				final int width = g.getFontMetrics(FontManager.getRunescapeSmallFont()).stringWidth(number);
				BarPaint.lettering(g, number, FontManager.getRunescapeSmallFont(), 40 + boxW - b.numberEnd() - width,
					60 + b.textY(), new Color(c.theme.numberColour), Color.BLACK, false, 1f);
				g.dispose();
				assertArrayEquals(at, pixelsOf(want), got);
				int changed = 0;
				for (int p = 0; p < got.length; p++)
				{
					if (got[p] != plain[p])
					{
						changed++;
						final int row = p / 1300 - 60 - b.textY();
						assertTrue(at + ": a text pixel " + row + " rows below the text's top", row >= -2 && row <= 15);
					}
				}
				assertTrue(at + ": the text drawn", changed > 20);
			}
		}
	}

	/** The game's bar never shows through: every pixel of the box is opaque, at full, part and no health. */
	@Test
	public void theArtCoversTheGamesBox()
	{
		for (BossThemeChoice c : BOSS)
		{
			for (int boxW : new int[]{274, 330, 600})
			{
				final EngineBar b = fresh(c, boxW);
				final int d = b.fitWidth(boxW);
				for (int health : new int[]{d, d / 3, 1, 0})
				{
					b.frame(health, 0, 0, false, DAMAGE, 100);
					final int[] px = b.pixels();
					for (int y = b.boxTop(); y < b.boxTop() + b.boxHeight(); y++)
					{
						for (int x = b.boxLeft(); x < b.boxLeft() + boxW; x++)
						{
							assertEquals(c + " " + boxW + " health " + health + " (" + x + ", " + y + ")", 255,
								px[y * b.width() + x] >>> 24);
						}
					}
				}
			}
		}
	}

	@Test
	public void theRiseRuleIsTheThemesOwn()
	{
		final int[] rise = {2, 17, 1};
		for (int k = 0; k < BOSS.length; k++)
		{
			final BossBarOverlay o = overlay(BOSS[k]);
			show(o, hud(rise[k] - 1, 330, 42, 1827, 0, false), 1000, true);
			assertEquals(BOSS[k] + " above the rise", 11, o.why);
			show(o, hud(rise[k], 330, 42, 1827, 0, false), 1000, true);
			assertEquals(BOSS[k] + " at the rise", 0, o.why);
			assertTrue(o.picture(330, 42, rise[k]));
			assertFalse(o.picture(330, 42, rise[k] - 1));
		}
	}

	// ---- 6: events, Reduce motion, Light, the clock, the damage colour ------------------------------------------------

	@Test
	public void anEventRecomposesAtOnce()
	{
		for (BossThemeChoice c : BOSS)
		{
			final Settings s = new Settings();
			s.boss = c;
			final BossBarOverlay o = overlay(s);
			show(o, hud(330, 2500), 1000, false);
			final PictureBar bar = o.bar;
			long n = bar.stamp();
			show(o, hud(60, 330, 42, 2500, 500, false), 1010, false);
			assertEquals(c + ": a chip appearing", ++n, bar.stamp());
			show(o, hud(330, 2000), 1020, false);
			assertEquals(c + ": the hit landing", ++n, bar.stamp());
			show(o, hud(60, 330, 42, 2000, 2000, true), 1030, false);
			assertEquals(c + ": the kill shot", ++n, bar.stamp());
			s.bossTweaks = "light=40";
			show(o, hud(60, 330, 42, 2000, 2000, true), 1030, false);
			assertEquals(c + ": a light change", ++n, bar.stamp());
		}
	}

	@Test
	public void reduceMotionIsTheStillFrame()
	{
		for (BossThemeChoice c : BOSS)
		{
			for (int boxW : new int[]{330, 600})
			{
				final BossBarOverlay o = overlay(c);
				for (long now = 0; now <= 7000; now += 40)
				{
					final BossHud hud = now < 2000 ? hud(boxW, 2500) : now < 4000 ? hud(60, boxW, 42, 2500, 950, false)
						: hud(boxW, 1550);
					show(o, hud, now, true);
					assertArrayEquals(c + " " + boxW + " at " + now, stillOf(c, boxW, o, DAMAGE, 100), o.bar.pixels());
					if (now < 2000)
					{
						assertEquals("one compose before the chip", 1, o.bar.stamp());
					}
				}
				assertEquals(c + " " + boxW + ": full, chip, after", 3, o.bar.stamp());
			}
		}
	}

	@Test
	public void theLightTweakReachesTheBar()
	{
		for (BossThemeChoice c : BOSS)
		{
			final Settings s = new Settings();
			s.boss = c;
			s.bossTweaks = "light=40";
			final BossBarOverlay o = overlay(s);
			show(o, hud(330, 1827), 1000, true);
			final int[] at40 = o.bar.pixels().clone();
			assertArrayEquals(c.toString(), stillOf(c, 330, o, DAMAGE, 40), at40);
			assertFalse(c + ": Light 40 is not Light 100", Arrays.equals(stillOf(c, 330, o, DAMAGE, 100), at40));
		}
	}

	@Test
	public void theLightTweaksWords()
	{
		for (String text : new String[]{"", null, "light=", "light=abc", "light=-5", "light=+5", "light=1234567890"})
		{
			assertEquals("'" + text + "'", 100, BarTweaks.parse(text).light);
		}
		assertEquals(0, BarTweaks.parse("light=0").light);
		assertEquals(150, BarTweaks.parse("light=151").light);
		assertEquals(150, BarTweaks.parse("light=999").light);
		assertEquals(40, BarTweaks.parse("LIGHT=40").light);
		assertEquals(40, BarTweaks.parse("light=7 light=40").light);
		assertEquals("", BarTweaks.parse("light=100").format());
		assertEquals("damage=FF8800 light=40", BarTweaks.parse("damage=FF8800 light=40").format());
		assertEquals(0, BarTweaks.NONE.withLight(-3).light);
		assertEquals(150, BarTweaks.NONE.withLight(200).light);
	}

	@Test
	public void theClockAndTheMotionTimes()
	{
		final BossBarOverlay o = overlay(BossThemeChoice.STAINED_GLASS);
		final long before = System.nanoTime() / 1_000_000L;
		final long now = o.clock.getAsLong();
		final long after = System.nanoTime() / 1_000_000L;
		assertTrue(before + " <= " + now + " <= " + after, before <= now && now <= after);
		final BarMotion fresh = new BarMotion();
		assertEquals(EngineMath.NEVER, fresh.chipAt());
		assertEquals(EngineMath.NEVER, fresh.landedAt());
		final BarMotion motion = new BarMotion();
		motion.see(BarValues.of(2500, 2500, 950, 950, 0, false), true, 1005);
		assertEquals(1005, motion.chipAt());
		assertEquals(EngineMath.NEVER, motion.landedAt());
		motion.see(BarValues.of(2500, 1550, 0, 0, 0, false), true, 1310);
		assertEquals(1005, motion.chipAt());
		assertEquals(1310, motion.landedAt());
	}

	@Test
	public void theDamageColourFollowsTheTweak()
	{
		for (BossThemeChoice c : BOSS)
		{
			final BossHud hud = hud(60, 330, 42, 1827, 700, false);
			final BossBarOverlay plain = overlay(c);
			show(plain, hud, 1000, true);
			assertArrayEquals(c + ": the default", stillOf(c, 330, plain, DAMAGE, 100), plain.bar.pixels());
			final Settings s = new Settings();
			s.boss = c;
			s.bossTweaks = "damage=FF4040";
			final BossBarOverlay tweaked = overlay(s);
			show(tweaked, hud, 1000, true);
			assertArrayEquals(c + ": the tweak's", stillOf(c, 330, tweaked, 0xFF4040, 100), tweaked.bar.pixels());
			assertEquals(c + ": only painted damage ignores the colour", c == BossThemeChoice.STARRY_SKY,
				Arrays.equals(plain.bar.pixels(), tweaked.bar.pixels()));
		}
	}

	// ---- 7: fades -----------------------------------------------------------------------------------------------------

	/** Full at 900 to 980, then 1550 of 2500 at 1000: one hit landed through the overlay. */
	private static void hit(BossBarOverlay o, int boxW, boolean still)
	{
		for (long now = 900; now <= 980; now += 40)
		{
			show(o, hud(boxW, 2500), now, still);
		}
		show(o, hud(boxW, 1550), 1000, still);
	}

	@Test
	public void aLandedHitFadesAndEnds()
	{
		for (BossThemeChoice c : BOSS)
		{
			for (int boxW : new int[]{330, 600})
			{
				final String at = c + " " + boxW;
				final Settings s = new Settings();
				s.boss = c;
				s.bossTweaks = "light=0";
				final BossBarOverlay o = overlay(s);
				hit(o, boxW, false);
				show(o, hud(boxW, 1550), 1040, false);
				assertFalse(at + ": fading", Arrays.equals(movingOf(c, boxW, o, 1040), o.bar.pixels()));
				// past fadeMs, and past the Inferno's embers cooling (some 18 s)
				long after = 1040;
				while (after < 1040 + o.bar.fadeMs() + 30_000)
				{
					after += 500;
					show(o, hud(boxW, 1550), after, false);
				}
				assertArrayEquals(at + ": faded out", movingOf(c, boxW, o, after), o.bar.pixels());
				final BossBarOverlay still = overlay(c);
				hit(still, boxW, true);
				assertArrayEquals(at + ": no fade when still", stillOf(c, boxW, still, DAMAGE, 100), still.bar.pixels());
			}
		}
	}

	/** After the plugin was switched off (closed, every store freed) and on again, the bar keeps its glow pictures anew. */
	@Test
	public void aBarKeepsItsGlowAgainAfterAReset()
	{
		final BossBarOverlay o = overlay(BossThemeChoice.INFERNO);
		for (int round = 0; round < 2; round++)
		{
			for (int i = 0; i < 10; i++)
			{
				show(o, hud(330, 1550), 100_000L * (round + 1) + 40 * i, false);
			}
			assertTrue("round " + round, Engine.held > 0);
			o.close();
			CustomHealthbarsPlugin.freeEngine();
			assertEquals("round " + round, 0, Engine.held);
		}
	}

	/**
	 * A frame without the picture (another theme, a box not drawn on) or at another width leaves no fade behind: neither
	 * one already alive, nor one for health lost in the gap.
	 */
	@Test
	public void aGapLeavesNoStaleFade()
	{
		for (BossThemeChoice c : BOSS)
		{
			final BossThemeChoice other = c == BossThemeChoice.STARRY_SKY ? BossThemeChoice.INFERNO
				: BossThemeChoice.STARRY_SKY;
			for (int boxW : new int[]{330, 600})
			{
				for (String gap : new String[]{"picture", "drawn theme", "height", "top", "width"})
				{
					for (boolean lostInGap : new boolean[]{false, true})
					{
						final String at = c + " " + boxW + " " + gap + " lost in gap " + lostInGap;
						final Settings s = new Settings();
						s.boss = c;
						s.bossTweaks = "light=0";
						final BossBarOverlay o = overlay(s);
						if (lostInGap)
						{
							for (long now = 900; now <= 1000; now += 40)
							{
								show(o, hud(boxW, 2500), now, false);
							}
						}
						else
						{
							hit(o, boxW, false);
						}
						if (gap.equals("picture") || gap.equals("drawn theme"))
						{
							s.boss = gap.equals("picture") ? other : BossThemeChoice.DRAGON;
						}
						final int y = gap.equals("top") ? fresh(c, boxW).rise() - 1 : 60;
						final int w = gap.equals("width") ? boxW + 100 : boxW;
						final int h = gap.equals("height") ? 40 : 42;
						show(o, hud(y, w, h, 1550, 0, false), 1040, false);
						s.boss = c;
						show(o, hud(boxW, 1550), 1080, false);
						assertArrayEquals(at, movingOf(c, boxW, o, 1080), o.bar.pixels());
					}
				}
			}
		}
	}

	// ---- 8: previews and the demo -------------------------------------------------------------------------------------

	/** An image of the card's ground with a picture drawn at (x, y), as the previews draw it. */
	private static BufferedImage onGround(int w, int h, BufferedImage picture, int x, int y)
	{
		final BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
		Arrays.fill(pixelsOf(image), 0xFF000000 | BarPreview.GROUND);
		final Graphics2D g = image.createGraphics();
		g.drawImage(picture, x, y, null);
		g.dispose();
		return image;
	}

	/** A fresh bar's native still frame of the values, made k times smaller. */
	private static BufferedImage reduced(BossThemeChoice c, BarValues v, int k)
	{
		final EngineBar b = EngineBar.of(c.theme.picture);
		final int n = b.fieldWidth();
		b.frame(BarPixels.health(v, n), BarPixels.chip(v, n), BarPixels.unsure(v, n), v.kill, DAMAGE, 100);
		return PictureBar.reduced(b.pixels(), b.width(), b.height(), k);
	}

	@Test
	public void thePreviewsDrawTheNativePicture()
	{
		for (BossThemeChoice c : BOSS)
		{
			final BufferedImage quarter = reduced(c, BarPreview.STATES[0], 4);
			final BufferedImage tile = BarPreview.tile(c.theme, DAMAGE);
			assertArrayEquals(c + " tile",
				pixelsOf(onGround(quarter.getWidth() + 8, quarter.getHeight() + 8, quarter, 4, 4)), pixelsOf(tile));
			final BossBarOverlay o = overlay(c);
			final BarValues state = BarValues.of(2500, 1827, 180, 180, 0, false);
			final BufferedImage plaque = BarPreview.plaque(o, c.theme, DAMAGE, state);
			final BufferedImage half = reduced(c, state, 2);
			final int boxTop = EngineBar.of(c.theme.picture).boxTop();
			assertArrayEquals(c + " plaque",
				pixelsOf(onGround(193, 84, half, (193 - half.getWidth()) / 2, 26 - boxTop / 2)), pixelsOf(plaque));
		}
	}

	private static BarOverlay demoBars(BarThemeChoice theme)
	{
		final Settings s = new Settings();
		s.theme = theme;
		s.size = BarSize.MEDIUM;
		return new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), s);
	}

	@Test
	public void theDemoShowsThePictureBar()
	{
		for (BarThemeChoice c : MONSTER)
		{
			final BarOverlay bars = demoBars(c);
			final BufferedImage canvas = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB_PRE);
			final Graphics2D g = canvas.createGraphics();
			bars.demo.draw(g, bars, new int[]{35, 25, 330}, 0, 400, 1000L, true);
			g.dispose();
			final BarSpot spot = bars.demo.spots[0];
			assertNotNull(c.toString(), spot.skin.small);
			assertNotNull(c.toString(), spot.small);
			// the loop's first state: 72 of 100, nothing on its way
			final BarValues idle = BarValues.of(100, 72, 0, 0, 0, false);
			final int w = spot.skin.inner;
			assertArrayEquals(c.toString(), EnginePlugMonsterTest.still(spot.skin.small, BarPixels.health(idle, w), 0, 0, false),
				spot.small.pixels());
		}
		final BarOverlay drawn = demoBars(BarThemeChoice.DRAGON);
		final BufferedImage canvas = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB_PRE);
		final Graphics2D g = canvas.createGraphics();
		drawn.demo.draw(g, drawn, new int[]{35, 25, 330}, 0, 400, 1000L, true);
		g.dispose();
		assertNull(drawn.demo.spots[0].skin.small);
		assertNull(drawn.demo.spots[0].small);
	}
}
