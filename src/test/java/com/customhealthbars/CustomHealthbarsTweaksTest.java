package com.customhealthbars;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.Client;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Lot T4: the player's tweaks on top of a theme ({@link BarTweaks}), the reference's E16 and check C16. The numbers
 * were printed by {@code docs/research/ks_theme_reference.py}.
 */
public class CustomHealthbarsTweaksTest
{
	private static final int CHIP = 0x2F6BFF;
	private static final BarTheme[] TEN = {BarThemes.RUNESTONE, BarThemes.GILDED, BarThemes.DRAGON,
		BarThemes.CROSSHAIR, BarThemes.CANDY_PINK, BarThemes.FROST, BarThemes.GRIM_IRON, BarThemes.NEON_SYNTH,
		BarThemes.ROYAL, BarThemes.MINIMAL};

	private static BarTheme tweaked(BarTheme theme, String text)
	{
		return BarTweaks.parse(text).apply(theme);
	}

	private static List<Object> parts(BarTweaks t)
	{
		return Arrays.asList(t.fill, t.glow, t.emblem);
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
		return Arrays.asList(s.width, s.height, s.left, s.top, s.inX, s.inY, s.inner, s.innerHeight);
	}

	private static void assertSamePixels(String at, BufferedImage a, BufferedImage b)
	{
		assertEquals(at, a.getWidth(), b.getWidth());
		assertEquals(at, a.getHeight(), b.getHeight());
		for (int y = 0; y < a.getHeight(); y++)
		{
			for (int x = 0; x < a.getWidth(); x++)
			{
				assertEquals(at + " (" + x + ", " + y + ")", hex(a.getRGB(x, y)), hex(b.getRGB(x, y)));
			}
		}
	}

	@Test
	public void theTweaksTextIsReadAndWritten()
	{
		assertEquals(Arrays.asList(0xFF4FBE, -1, "skull"), parts(BarTweaks.parse("fill=FF4FBE glow=off emblem=skull")));
		final BarTweaks messy = BarTweaks.parse("FILL=ff4fbe  Glow=00ff00 emblem=none bogus fill=xyz");
		assertEquals(Arrays.asList(0xFF4FBE, 0x00FF00, "none"), parts(messy));
		assertEquals(Arrays.asList(-1, -2, null), parts(BarTweaks.NONE));
		assertEquals(parts(BarTweaks.NONE), parts(BarTweaks.parse("")));
		assertEquals(parts(BarTweaks.NONE), parts(BarTweaks.parse(null)));
		assertEquals(parts(BarTweaks.NONE), parts(BarTweaks.parse("emblem=crown glow=12345 fill=1234567 fill glow=")));
		assertEquals(0x222222, BarTweaks.parse("fill=111111 fill=222222").fill);

		assertEquals("", BarTweaks.NONE.format());
		assertEquals("fill=FF4FBE glow=00FF00 emblem=none", messy.format());
		assertEquals("glow=off emblem=star", BarTweaks.parse("emblem=star glow=off").format());
		for (String t : new String[]{"fill=FF4FBE glow=off emblem=skull", "FILL=ff4fbe  Glow=00ff00 emblem=none",
			"emblem=star glow=off", "", "glow=0a0B0c"})
		{
			assertEquals(t, parts(BarTweaks.parse(t)), parts(BarTweaks.parse(BarTweaks.parse(t).format())));
		}

		final BarTweaks full = BarTweaks.parse("fill=FF4FBE glow=00FF00 emblem=skull");
		assertEquals(Arrays.asList(-1, 0x00FF00, "skull"), parts(full.withFill(-1)));
		assertEquals(Arrays.asList(0xFF4FBE, -2, "skull"), parts(full.withGlow(-2)));
		assertEquals(Arrays.asList(0xFF4FBE, 0x00FF00, null), parts(full.withEmblem(null)));
		assertEquals(parts(BarTweaks.NONE), parts(full.withFill(-1).withGlow(-2).withEmblem(null)));
	}

	@Test
	public void aTweakMakesAThemeOfItsOwn()
	{
		final BarTweaks all = BarTweaks.parse("fill=FF0000 glow=00FF00 emblem=skull");
		assertSame(BarThemes.GAME, all.apply(BarThemes.GAME));
		assertSame(BarThemes.GAME, BarTweaks.parse("glow=off").apply(BarThemes.GAME));
		for (BarTheme theme : TEN)
		{
			assertSame(theme.name, theme, BarTweaks.NONE.apply(theme));
			assertSame(theme.name, theme, BarTweaks.parse("bogus").apply(theme));
		}

		final BarTheme red = tweaked(BarThemes.RUNESTONE, "fill=FF0000");
		assertEquals(Arrays.asList(0xFFBFBF, 0xFF5959, 0xFF0000, 0xA60000, 0x660000),
			Arrays.asList(red.fill[0], red.fill[1], red.fill[2], red.fill[3], red.fill[4]));
		final BarTheme.Spec same = BarThemes.RUNESTONE.spec();
		same.fill = red.fill;
		assertEquals("everything else is Runestone's", new BarTheme(same), red);
		assertTrue(BarThemes.NEON_SYNTH.fill2 != null);
		assertNull(tweaked(BarThemes.NEON_SYNTH, "fill=FF0000").fill2);

		final BarTheme lit = tweaked(BarThemes.RUNESTONE, "glow=00FF00");
		assertEquals(0x00FF00, lit.glow);
		assertEquals(80, lit.glowS);
		assertEquals(95, tweaked(BarThemes.CANDY_PINK, "glow=00FF00").glowS);
		assertEquals(-1, tweaked(BarThemes.CANDY_PINK, "glow=off").glow);

		final BarTheme candy = tweaked(BarThemes.CANDY_PINK, "emblem=skull");
		assertEquals("skull", candy.medalArt);
		assertTrue(Arrays.equals(BarThemes.CANDY_PINK.medalRing, candy.medalRing));
		assertEquals(BarThemes.CANDY_PINK.medalDisc, candy.medalDisc);
		assertEquals(BarThemes.CANDY_PINK.medalIcon, candy.medalIcon);

		final BarTheme rune = tweaked(BarThemes.RUNESTONE, "emblem=skull");
		assertNull(BarThemes.RUNESTONE.medalArt);
		assertEquals("skull", rune.medalArt);
		assertTrue(Arrays.equals(BarThemes.RUNESTONE.splate, rune.medalRing));
		assertEquals(BarThemes.RUNESTONE.trough[0], rune.medalDisc);
		assertEquals(BarThemes.RUNESTONE.mark, rune.medalIcon);
		assertFalse(rune.medalLights);
		assertTrue(Arrays.equals(BarThemes.GILDED.metal, tweaked(BarThemes.GILDED, "emblem=star").medalRing));
		assertTrue(Arrays.equals(BarThemes.NEON_SYNTH.plate, tweaked(BarThemes.NEON_SYNTH, "emblem=star").medalRing));
		assertNull(tweaked(BarThemes.CANDY_PINK, "emblem=none").medalArt);

		final BarTheme one = tweaked(BarThemes.DRAGON, "fill=22C777 glow=FFAA00 emblem=heart");
		final BarTheme two = tweaked(BarThemes.DRAGON, "emblem=heart GLOW=ffaa00 fill=22c777");
		assertNotSame(one, two);
		assertEquals(one, two);
		assertEquals(one.hashCode(), two.hashCode());
		final BarSkins skins = new BarSkins();
		assertSame(skins.get(one, CHIP, 30, 5, BarSize.MEDIUM), skins.get(two, CHIP, 30, 5, BarSize.MEDIUM));
	}

	@Test
	public void aTweakedThemeStillCoversTheGamesBar()
	{
		for (BarTheme base : TEN)
		{
			for (String text : new String[]{"fill=22C777 glow=FFAA00 emblem=skull", "fill=22C777 glow=FFAA00 emblem=none"})
			{
				final BarTheme theme = tweaked(base, text);
				for (BarSize size : BarSize.values())
				{
					for (int gameWidth : new int[]{30, 60, 160})
					{
						final BarSkin skin = BarSkin.build(theme, CHIP, gameWidth, 5, size);
						final String at = base.name + " " + text + " " + size + " " + gameWidth;
						for (BufferedImage image : new BufferedImage[]{skin.frame, skin.frameKill})
						{
							for (int y = skin.top; y < skin.top + 5; y++)
							{
								for (int x = skin.left; x < skin.left + gameWidth; x++)
								{
									assertEquals(at + " (" + x + ", " + y + ")", 255, image.getRGB(x, y) >>> 24);
								}
							}
						}
						for (int y = skin.inY; y < skin.inY + skin.innerHeight; y++)
						{
							for (int x = skin.inX; x < skin.inX + skin.inner; x++)
							{
								final int want = y == skin.inY && skin.innerHeight >= 7 ? theme.trough[1] : theme.trough[0];
								assertPixel(at + " trough", 0xFF000000 | want, skin.frame, x, y);
							}
						}
						if (size == BarSize.LARGE && text.endsWith("skull"))
						{
							// the medallion's edge: Neon Synth's ring is its plate, whose outline 0x04020A is also its
							// trough[1]; the reference draws that very colour there (ks_theme_reference.py, C9, C16)
							final int left = skin.frame.getRGB(skin.inX - 1, skin.inY + skin.innerHeight / 2) & 0xFFFFFF;
							assertTrue(at + ": the bar stands right of the medallion", left != theme.trough[0]
								&& (left != theme.trough[1] || left == theme.medalRing[4]));
							assertTrue(at + ": the bar is wider than the game's", skin.inner >= gameWidth + 2);
						}
					}
				}
				for (int boxWidth : new int[]{200, 330})
				{
					final BarSkin s = BarSkin.top(theme, CHIP, boxWidth);
					final String at = base.name + " " + text + " top " + boxWidth;
					for (BufferedImage frame : new BufferedImage[]{s.frame, s.frameKill})
					{
						for (int y = s.top; y < s.top + 42; y++)
						{
							for (int x = s.left; x < s.left + boxWidth; x++)
							{
								assertEquals(at + " (" + x + ", " + y + ")", 255, frame.getRGB(x, y) >>> 24);
							}
						}
					}
					final int half = BarArt.mix(theme.trough[0], theme.trough[1], 50, 100);
					for (int y = s.inY; y < s.inY + s.innerHeight; y++)
					{
						for (int x = s.inX; x < s.inX + s.inner; x++)
						{
							final int r = y - s.inY;
							final int want = r == 0 ? theme.trough[1] : r == 1 ? half : theme.trough[0];
							assertPixel(at + " trough", 0xFF000000 | want, s.frame, x, y);
						}
					}
				}
			}
		}
	}

	@Test
	public void aTweakedThemePaintsItsOwnPixels()
	{
		final BarSkin plain = BarSkin.build(BarThemes.RUNESTONE, CHIP, 30, 5, BarSize.MEDIUM);
		final BarSkin pink = BarSkin.build(tweaked(BarThemes.RUNESTONE, "fill=FF4FBE"), CHIP, 30, 5, BarSize.MEDIUM);
		assertPixel("health", 0xFFFFD3EF, pink.health, 0, 0);
		assertPixel("health", 0xFFFF4FBE, pink.health, 0, 3);
		assertPixel("health", 0xFF66204C, pink.health, 35, 6);
		final int[] tip = {0x80FF4FBE, 0x40FF4FBE, 0x1AFF4FBE};
		for (int k = 0; k < 3; k++)
		{
			assertRaw("tipFill", pre(tip[k]), pink.tipFill, k, 0);
		}
		assertSamePixels("frame", plain.frame, pink.frame);
		assertSamePixels("chip", plain.chip, pink.chip);

		final BarSkin dark = BarSkin.build(tweaked(BarThemes.DRAGON, "glow=off"), CHIP, 30, 5, BarSize.MEDIUM);
		assertRaw("Dragon under", 0x5C000000, dark.under, 15, 8);
		for (int p : ((DataBufferInt) dark.under.getRaster().getDataBuffer()).getData())
		{
			assertEquals("a shadow has no colour", 0, p & 0xFFFFFF);
		}

		final BarSkin green = BarSkin.build(tweaked(BarThemes.CANDY_PINK, "glow=00FF00 emblem=none"), CHIP, 30, 5,
			BarSize.GAME);
		assertRaw("Candy Pink under", pre(0x1200F100), green.under, 6, 6);

		final BarSkin skull = BarSkin.build(tweaked(BarThemes.RUNESTONE, "emblem=skull"), CHIP, 30, 5, BarSize.LARGE);
		assertEquals(Arrays.asList(59, 17, 19, 6, 17, 4, 40, 9), sizes(skull));
		assertPixel("the emblem's centre", 0xFFFFE9A8, skull.frame, 8, 8);

		final BarSkin minimal = BarSkin.top(tweaked(BarThemes.MINIMAL, "fill=22C777 emblem=heart glow=FFAA00"), CHIP, 200);
		assertEquals(Arrays.asList(213, 42, 13, 0, 44, 20, 164, 17), sizes(minimal));
		assertPixel("Minimal health", 0xFFC8F1DD, minimal.health, 0, 0);
		assertPixel("Minimal health", 0xFF22C777, minimal.health, 0, 8);
		assertRaw("Minimal under", pre(0x23FFAA00), minimal.under, 25, 12);

		final BarSkin neon = BarSkin.top(tweaked(BarThemes.NEON_SYNTH, "emblem=star"), CHIP, 330);
		assertEquals(Arrays.asList(358, 46, 15, 2, 44, 22, 296, 17), sizes(neon));
	}

	/** The settings the overlays read, changeable by a test. */
	private static final class Settings implements CustomHealthbarsConfig
	{
		BarThemeChoice theme = BarThemeChoice.RUNESTONE;
		BarSize size = BarSize.MEDIUM;
		String tweaks = "fill=FF4FBE";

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

	private static BarSpot spot()
	{
		final DamageTracker.State state = new DamageTracker.State(1L, 100, 100, 0, new HealPeriods());
		state.bar = BarValues.of(100, 73, 20, 20, 0, false);
		return new BarSpot(null, state);
	}

	@Test
	public void theBarsUseTheTweakedTheme()
	{
		final Settings settings = new Settings();
		final BarOverlay overlay = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), settings);
		final BarSpot spot = spot();
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1000L, true));
		final BarSkin first = spot.skin;
		assertPixel("health", 0xFFFF4FBE, first.health, 0, 3);

		settings.tweaks = new String("fill=FF4FBE");
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1040L, true));
		assertSame("the same skin", first, spot.skin);
		assertSame("the same theme", first.theme, spot.skin.theme);

		settings.tweaks = "fill=22C777";
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1080L, true));
		assertNotSame(first, spot.skin);
		assertPixel("health", 0xFF22C777, spot.skin.health, 0, 3);

		settings.theme = BarThemeChoice.GAME;
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1120L, true));
		final BufferedImage game = spot.skin.health;
		for (int y = 0; y < game.getHeight(); y++)
		{
			for (int x = 0; x < game.getWidth(); x++)
			{
				assertPixel("Game health", 0xFF00FF00, game, x, y);
			}
		}

		final Settings boss = new Settings();
		boss.theme = BarThemeChoice.DRAGON;
		boss.tweaks = "emblem=none";
		final BossBarOverlay top = new BossBarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), boss);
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
		final BufferedImage image = new BufferedImage(480, 120, BufferedImage.TYPE_INT_ARGB_PRE);
		final int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		final Graphics2D g = image.createGraphics();
		top.show(g, pixels, 480, 120, hud, 1000L, true);
		final BarSkin shown = top.skin;
		assertEquals(Arrays.asList(364, 46, 17, 2, 22, 22, 320, 17), sizes(shown));
		top.show(g, pixels, 480, 120, hud, 1040L, true);
		assertSame(shown, top.skin);
		g.dispose();

		final BarTweaks.Kept kept = new BarTweaks.Kept();
		final BarTheme made = kept.of(BarThemes.FROST, "glow=off");
		assertSame(made, kept.of(BarThemes.FROST, new String("glow=off")));
		assertNotSame(made, kept.of(BarThemes.FROST, "glow=FFFFFF"));
	}

	@Test
	public void theBlanksAreTheReferences()
	{
		final BarTweaks a = BarTweaks.parse("fill=FF4FBE\u00A0emblem=skull");
		assertEquals(0xFF4FBE, a.fill);
		assertEquals("skull", a.emblem);
		final BarTweaks b = BarTweaks.parse("\tfill=FF4FBE\r\nglow=off\u000B\femblem=star ");
		assertEquals(0xFF4FBE, b.fill);
		assertEquals(BarTweaks.GLOW_OFF, b.glow);
		assertEquals("star", b.emblem);
		assertEquals(parts(BarTweaks.NONE), parts(BarTweaks.parse("fill=ff4fbe\u0001")));
		assertEquals(parts(BarTweaks.NONE), parts(BarTweaks.parse("fill=FF4FBE\u2003emblem=skull")));
		assertEquals(parts(BarTweaks.NONE), parts(BarTweaks.parse("  ")));
	}

	@Test
	public void anEqualThemeIsHeldByIdentity()
	{
		final Settings settings = new Settings();
		settings.tweaks = "";
		final BarOverlay overlay = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), settings);
		final BarSpot spot = spot();
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1000L, true));
		final BarSkin first = spot.skin;
		final BarTheme before = overlay.theme;

		settings.tweaks = "emblem=none";
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1040L, true));
		final BarTheme latest = overlay.kept.of(BarThemes.RUNESTONE, "emblem=none");
		assertEquals(before, latest);
		assertNotSame(before, latest);
		assertSame(latest, overlay.theme);
		assertSame("the skin is kept", first, spot.skin);
		assertSame("the skin holds the new object", latest, spot.skin.theme);
	}

	/** Lot T5, X1 (R1): the word "damage=RRGGBB" read as the reference's damage_of reads it, and written last. */
	@Test
	public void theDamageWordIsReadAndWritten()
	{
		assertEquals(0xFF8800, BarTweaks.parse("fill=FF4FBE damage=FF8800 emblem=skull").damage);
		assertEquals(0x00FFAA, BarTweaks.parse("DAMAGE=ff8800 damage=00FFAA").damage);
		assertSame(BarTweaks.NONE, BarTweaks.parse("damage=12345 damage= damage=xyzxyz damage"));
		assertEquals(0xFF8800, BarTweaks.parse("damage=FF8800\u00A0x").damage);
		assertEquals(-1, BarTweaks.parse("damage=ff8800 ").damage);
		final BarTweaks two = BarTweaks.parse("damage=FF8800 fill=FF4FBE");
		assertEquals(Arrays.asList(0xFF4FBE, BarTweaks.THEME, null), parts(two));
		assertEquals(0xFF8800, two.damage);
		assertEquals(-1, BarTweaks.parse("").damage);
		assertEquals(-1, BarTweaks.parse(null).damage);

		assertEquals("fill=FF4FBE glow=off emblem=skull damage=FF8800",
			BarTweaks.parse("damage=ff8800 emblem=skull fill=ff4fbe glow=off").format());
		assertEquals("damage=FF8800", BarTweaks.NONE.withDamage(0xFF8800).format());
		assertSame(BarTweaks.NONE, BarTweaks.parse("damage=FF8800").withDamage(-1));
		final BarTweaks full = BarTweaks.parse("fill=FF4FBE glow=00FF00 emblem=skull");
		final BarTweaks damaged = full.withDamage(0x00FFAA);
		assertEquals(parts(full), parts(damaged));
		assertEquals(0x00FFAA, damaged.damage);
		assertEquals(Arrays.asList(0xFF4FBE, 0x00FF00, "skull"), parts(damaged.withDamage(-1)));
		assertEquals(-1, damaged.withDamage(-1).damage);
	}

	/** Lot T5, X2 (R1): a damage colour becomes the chip's ramp, over a theme's own; Game is left itself. */
	@Test
	public void aDamageColourMakesTheChipsRamp()
	{
		final List<Integer> orange = Arrays.asList(0xFFE1BF, 0xFFB259, 0xFF8800, 0xA65800, 0x663600);
		for (BarTheme theme : new BarTheme[]{BarThemes.RUNESTONE, BarThemes.NEON_SYNTH, BarThemes.CANDY_PINK})
		{
			final int[] chip = tweaked(theme, "damage=FF8800").chip;
			assertEquals(theme.name, orange, Arrays.asList(chip[0], chip[1], chip[2], chip[3], chip[4]));
		}
		final BarTheme.Spec spec = tweaked(BarThemes.RUNESTONE, "fill=FF4FBE").spec();
		spec.chip = BarArt.rampFrom(0xFF8800);
		assertEquals("nothing else changed", new BarTheme(spec), tweaked(BarThemes.RUNESTONE, "fill=FF4FBE damage=FF8800"));
		assertSame(BarThemes.GAME, tweaked(BarThemes.GAME, "damage=FF8800"));

		assertEquals(0xFF8800, BarTweaks.parse("damage=FF8800").chip(CHIP));
		assertEquals(CHIP, BarTweaks.parse("fill=FF4FBE").chip(CHIP));
		assertEquals(0x123456, BarTweaks.NONE.chip(0x123456));
		final BarTweaks.Kept kept = new BarTweaks.Kept();
		kept.of(BarThemes.RUNESTONE, "damage=00FFAA");
		assertEquals(0x00FFAA, kept.chip(CHIP));
		kept.of(BarThemes.RUNESTONE, "");
		assertEquals(CHIP, kept.chip(CHIP));
	}

	/** Lot T5, X3 (R2): the damage colour paints the chip, its stripes and its trail, and nothing else. */
	@Test
	public void theDamageColourPaintsTheChip()
	{
		final BarSkin plain = BarSkin.build(BarThemes.RUNESTONE, CHIP, 30, 5, BarSize.MEDIUM);
		assertPixel("untweaked chip", 0xFF2C64EE, plain.chip, 0, 3);
		final BarSkin orange = BarSkin.build(tweaked(BarThemes.RUNESTONE, "damage=FF8800"), 0xFF8800, 30, 5,
			BarSize.MEDIUM);
		assertPixel("chip", 0xFFEE7F00, orange.chip, 0, 3);
		assertPixel("chip", 0xFFE9CDAE, orange.chip, 0, 0);
		assertPixel("unsure", 0xFFFFE1BF, orange.unsure, 0, 0);
		assertPixel("trail", 0xFFFFD29E, orange.trail, 0, 3);
		assertSamePixels("health", plain.health, orange.health);
		assertSamePixels("frame", plain.frame, orange.frame);
		assertPixel("Neon Synth without", 0xFF38D7EE, BarSkin.build(BarThemes.NEON_SYNTH, CHIP, 30, 5, BarSize.MEDIUM).chip,
			0, 3);
		assertPixel("Candy Pink without", 0xFF4183EE, BarSkin.build(BarThemes.CANDY_PINK, CHIP, 30, 5, BarSize.MEDIUM).chip,
			0, 3);
		for (BarTheme theme : new BarTheme[]{BarThemes.NEON_SYNTH, BarThemes.CANDY_PINK})
		{
			assertPixel(theme.name, 0xFFEE7F00, BarSkin.build(tweaked(theme, "damage=FF8800"), 0xFF8800, 30, 5,
				BarSize.MEDIUM).chip, 0, 3);
		}
		final BarSkin dragon = BarSkin.top(tweaked(BarThemes.DRAGON, "damage=FF8800"), 0xFF8800, 330);
		assertPixel("Dragon top chip", 0xFFFC8700, dragon.chip, 0, 8);
		assertPixel("Dragon top trail", 0xFFFFD29E, dragon.trail, 0, 8);
		assertPixel("Neon Synth top chip", 0xFFFC8600, BarSkin.top(tweaked(BarThemes.NEON_SYNTH, "damage=FF8800"),
			0xFF8800, 330).chip, 0, 8);
		assertEveryChip("Game", 0xFFFF8800, BarSkin.build(BarThemes.GAME, 0xFF8800, 30, 5, BarSize.GAME));

		final Settings settings = new Settings();
		settings.tweaks = "damage=FF8800";
		final BarOverlay overlay = new BarOverlay(Mockito.mock(Client.class), new CustomHealthbarsPlugin(), settings);
		final BarSpot spot = spot();
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1000L, true));
		assertPixel("the overlay's chip", 0xFFEE7F00, spot.skin.chip, 0, 3);
		settings.theme = BarThemeChoice.GAME;
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1040L, true));
		assertEveryChip("the overlay's Game chip", 0xFFFF8800, spot.skin);
		settings.theme = BarThemeChoice.RUNESTONE;
		settings.tweaks = "";
		overlay.choose();
		assertTrue(overlay.awake(spot, 30, 22, 1080L, true));
		assertPixel("the overlay's marker chip", 0xFF2C64EE, spot.skin.chip, 0, 3);
	}

	private static void assertEveryChip(String at, int argb, BarSkin skin)
	{
		for (int y = 0; y < skin.chip.getHeight(); y++)
		{
			for (int x = 0; x < skin.chip.getWidth(); x++)
			{
				assertPixel(at, argb, skin.chip, x, y);
			}
		}
	}
}
