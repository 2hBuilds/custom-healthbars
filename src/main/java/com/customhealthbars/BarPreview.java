package com.customhealthbars;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * The pictures of the panel's "Health bar" card, drawn by the plugin's own bar code: a tile (a theme's bar twice as
 * large), the two states of a monster's bar, and a boss's plaque. Static methods with no state, no client and no
 * config: every call builds its own skins and frames, so it is safe on the Swing thread.
 *
 * <p>Choice: the pictures are {@code TYPE_INT_ARGB_PRE}, as the frame buffer the overlays draw on.
 * <p>Choice: a theme's plaque is drawn by the {@link BossBarOverlay} it is given, which reads the theme and the marker
 * colour from its own config: the caller passes the theme and colour that config answers.
 */
final class BarPreview
{
	/** The card's ground. */
	static final int GROUND = 0x282828;
	/** The game width and height the preview bars are built for. */
	static final int GAME_WIDTH = 30;
	static final int GAME_HEIGHT = 5;
	/** The plaque picture's size, and the box in it. */
	static final int PLAQUE_W = 193;
	static final int PLAQUE_H = 84;
	private static final int BOX_W = 150;
	private static final int BOX_Y = 26;
	private static final int TILE_PAD = 4;
	/** A picture theme's preview: the 330 picture at half size on the plaque, at a quarter on a tile. */
	private static final int PLAQUE_REDUCE = 2;
	private static final int TILE_REDUCE = 4;
	private static final int STATE_PAD = 8;
	private static final int SCALE = 2;
	private static final int GAME_HEALTH = 0x00C800;
	private static final int GAME_EMPTY = 0xC80000;

	/** The preview's own bars, one per picture and "Wide bars" choice, shared by the tile and the plaque (never the overlay's). */
	private static final Map<String, PictureBar> BARS = new HashMap<>();

	/** The two states: a hit on its way, a kill shot. Immutable. */
	static final BarValues[] STATES = {
		BarValues.of(100, 72, 27, 27, 0, false),
		BarValues.of(100, 27, 27, 27, 0, true),
	};
	/** The same two of a boss's bar. Immutable. */
	private static final BarValues[] BOSS_STATES = {
		BarValues.of(2500, 1800, 625, 625, 0, false),
		BarValues.of(2500, 800, 800, 800, 0, true),
	};

	/** The player's own bar: three quarters of its health, nothing on its way. Immutable. */
	private static final BarValues[] YOU_STATE = {BarValues.of(100, 75, 0, 0, 0, false)};

	private BarPreview()
	{
	}

	/**
	 * Fills a frame with a state's numbers on the skin's bar, still: no trail, shine, flash or lines; the beat at 1 on a
	 * kill shot and off otherwise; fully visible.
	 */
	static void fill(BarFrame f, BarSkin skin, BarValues v)
	{
		f.health = BarPixels.health(v, skin.inner);
		f.chip = BarPixels.chip(v, skin.inner);
		f.unsure = BarPixels.unsure(v, skin.inner);
		f.trail = 0;
		f.shine = 0f;
		f.flash = 0f;
		f.beat = v.kill ? 1f : -1f;
		f.kill = v.kill;
		f.alpha = 1f;
	}

	/**
	 * A theme's bar at the game's size, in its first state, twice as large, on the card's ground. A picture theme's tile
	 * is its 330 picture in that state at a quarter of its size (88 x 14: a tile's width), the Game tile when its art
	 * is absent: the boss tab's tile.
	 */
	static BufferedImage tile(BarTheme theme, int chipRgb)
	{
		return tile(theme, chipRgb, STATES[0]);
	}

	private static BufferedImage tile(BarTheme theme, int chipRgb, BarValues v)
	{
		if (theme.picture != null)
		{
			final BufferedImage art = picture(theme.picture, v, chipRgb, TILE_REDUCE);
			if (art != null)
			{
				final BufferedImage image = ground(art.getWidth() + 2 * TILE_PAD, art.getHeight() + 2 * TILE_PAD);
				final Graphics2D g = image.createGraphics();
				g.drawImage(art, TILE_PAD, TILE_PAD, null);
				g.dispose();
				return image;
			}
			return tile(BarThemes.GAME, chipRgb, v);
		}
		final BarSkin skin = BarSkin.build(theme, chipRgb, GAME_WIDTH, GAME_HEIGHT, BarSize.GAME);
		final BufferedImage image = ground(skin.width + 2 * TILE_PAD, skin.height + 2 * TILE_PAD);
		final BarFrame f = new BarFrame();
		fill(f, skin, v);
		final Graphics2D g = image.createGraphics();
		BarPaint.draw(g, skin, TILE_PAD, TILE_PAD, f);
		g.dispose();
		return enlarged(image);
	}

	/**
	 * Lot G3b: a monster tab's tile: {@link #tile} for a drawn theme; a picture theme's is its MONSTER picture at the
	 * game's size (the 30 x 5 strip, its 32 x 7 canvas, through {@link SmallArt}, still, the default light) in the first
	 * state, twice as large, no pad; the Game tile when the picture is not drawn on monsters.
	 */
	static BufferedImage monsterTile(BarTheme theme, int chipRgb)
	{
		return smallTile(theme, chipRgb, STATES[0]);
	}

	/** The tab "You"'s tile: a monster tab's, with the player's own state: no damage on its way. */
	static BufferedImage youTile(BarTheme theme, int chipRgb)
	{
		return smallTile(theme, chipRgb, YOU_STATE[0]);
	}

	private static synchronized BufferedImage smallTile(BarTheme theme, int chipRgb, BarValues v)
	{
		if (theme.picture == null)
		{
			return tile(theme, chipRgb, v);
		}
		final SmallArt art = SmallArt.of(theme.picture, GAME_WIDTH, GAME_HEIGHT, chipRgb);
		if (art == null)
		{
			return tile(BarThemes.GAME, chipRgb, v);
		}
		final SmallBar bar = art.bar();
		bar.frame(0L, BarPixels.health(v, GAME_WIDTH), BarPixels.chip(v, GAME_WIDTH), BarPixels.unsure(v, GAME_WIDTH),
			v.kill, BarTweaks.LIGHT_DEFAULT, EngineMath.NEVER, true);
		final BufferedImage image = ground(art.width(), art.height());
		over(bar.pixels(), ((DataBufferInt) image.getRaster().getDataBuffer()).getData());
		return enlarged(image);
	}

	/**
	 * The two states of a monster's bar at a size, one under another, three times as large, or twice where three do not
	 * fit the card.
	 */
	static BufferedImage states(BarTheme theme, int chipRgb, BarSize size)
	{
		return fitted(stateRows(theme, chipRgb, size, null, STATES));
	}

	/** The player's own bar at a size, enlarged as {@link #states} is. */
	static BufferedImage you(BarTheme theme, int chipRgb, BarSize size)
	{
		return fitted(stateRows(theme, chipRgb, size, null, YOU_STATE));
	}

	private static BufferedImage fitted(BufferedImage image)
	{
		return enlarged(image, image.getWidth() * 3 <= PLAQUE_W ? 3 : 2);
	}

	/** The colour of the health on the player's own bar, as the theme shows it. */
	static int[] youColours(BarTheme theme, int chipRgb)
	{
		final int[] colours = new int[1];
		stateRows(theme, chipRgb, BarSize.GAME, colours, YOU_STATE);
		return colours;
	}

	/** The theme's colour of the damage on its way and of the kill shot, as its bars show them. */
	static int[] stateColours(BarTheme theme, int chipRgb)
	{
		final int[] colours = new int[2];
		stateRows(theme, chipRgb, BarSize.GAME, colours, STATES);
		return colours;
	}

	/**
	 * States of a monster's bar at a size, one under another, in its own pixels; {@code colours} (or null) is given
	 * each one's colour: of its chip, of all its health on a kill shot or with no chip. Lot G3b: a picture theme's
	 * rows are its monster picture at inner 30 + 2 growX by 5 + 2 growY (still, the default light), the Game look when
	 * the picture is not drawn at that size.
	 */
	private static synchronized BufferedImage stateRows(BarTheme theme, int chipRgb, BarSize size, int[] colours,
		BarValues[] states)
	{
		final BarSkin skin = BarSkin.build(theme, chipRgb, GAME_WIDTH, GAME_HEIGHT, size, true);
		final int cell = skin.height + 2 * STATE_PAD;
		final BufferedImage image = ground(skin.width + 2 * STATE_PAD, states.length * cell);
		final BarFrame f = new BarFrame();
		final Graphics2D g = image.createGraphics();
		final SmallBar bar = skin.small == null ? null : skin.small.bar();
		for (int k = 0; k < states.length; k++)
		{
			fill(f, skin, states[k]);
			if (bar != null)
			{
				g.drawImage(bar.frame(0L, f.health, f.chip, f.unsure, f.kill, BarTweaks.LIGHT_DEFAULT, EngineMath.NEVER,
					true), STATE_PAD, k * cell + STATE_PAD, null);
			}
			else
			{
				BarPaint.draw(g, skin, STATE_PAD, k * cell + STATE_PAD, f);
			}
			if (colours != null)
			{
				final int from = f.kill || f.chip == 0 ? 0 : f.health - f.chip;
				colours[k] = colour(image, STATE_PAD + (bar == null ? skin.inX : 1) + from, k * cell + STATE_PAD
					+ (bar == null ? skin.inY : 1), f.health - from, skin.innerHeight);
			}
		}
		g.dispose();
		return image;
	}

	/**
	 * The colour a part of a picture is seen as: the mean of its reddish, its greenish or its bluish pixels, whichever
	 * weigh most, a vivid pixel counting for more than a grey one (blue flames over orange embers are blue, not grey).
	 */
	private static int colour(BufferedImage image, int x, int y, int w, int h)
	{
		final long[][] sums = new long[3][4];
		for (int p : image.getRGB(x, y, w, h, null, 0, w))
		{
			final int r = p >> 16 & 255;
			final int g = p >> 8 & 255;
			final int b = p & 255;
			final int most = Math.max(r, Math.max(g, b));
			final int vivid = most - Math.min(r, Math.min(g, b));
			final long weight = 1 + (long) vivid * vivid;
			final long[] sum = sums[most == b ? 2 : most == g ? 1 : 0];
			sum[0] += weight * r;
			sum[1] += weight * g;
			sum[2] += weight * b;
			sum[3] += weight;
		}
		long[] won = sums[0];
		for (long[] sum : sums)
		{
			won = sum[3] > won[3] ? sum : won;
		}
		return (int) (won[0] / won[3]) << 16 | (int) (won[1] / won[3]) << 8 | (int) (won[2] / won[3]);
	}

	/** A boss's two states (a hit on its way, a kill shot), one plaque under another. */
	static BufferedImage bosses(BossBarOverlay overlay, BarTheme theme, int chipRgb)
	{
		final BufferedImage image = ground(PLAQUE_W, BOSS_STATES.length * PLAQUE_H);
		final Graphics2D g = image.createGraphics();
		for (int k = 0; k < BOSS_STATES.length; k++)
		{
			g.drawImage(plaque(overlay, theme, chipRgb, BOSS_STATES[k]), 0, k * PLAQUE_H, null);
		}
		g.dispose();
		return image;
	}

	/**
	 * A boss's plaque, 193 x 84: the box (150 x 42, 26 down) with the theme's plaque centred, or with the Game theme the
	 * game's own strip under our bar; drawn by the overlay's {@code show} for a state. The
	 * overlay is reset first, so the picture does not depend on what it showed before. A picture theme shows its 330
	 * picture in that state at half size (177 x 28), its box's top on the plaque's box top, without lettering; the Game
	 * plaque when its art is absent.
	 */
	static BufferedImage plaque(BossBarOverlay overlay, BarTheme theme, int chipRgb, BarValues v)
	{
		final BufferedImage image = ground(PLAQUE_W, PLAQUE_H);
		final PictureBar bar = theme.picture == null ? null : bar(theme.picture);
		if (bar != null)
		{
			final BufferedImage half = picture(theme.picture, v, chipRgb, PLAQUE_REDUCE);
			final Graphics2D g = image.createGraphics();
			g.drawImage(half, (PLAQUE_W - half.getWidth()) / 2, BOX_Y - bar.boxTop() / PLAQUE_REDUCE, null);
			g.dispose();
			return image;
		}
		final int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		final int boxX;
		BarSkin top = null;
		final boolean plain = theme.plain || theme.picture != null;
		if (plain)
		{
			boxX = (PLAQUE_W - BOX_W) / 2;
			for (int r = 0; r < BarSkin.TOP_STRIP; r++)
			{
				for (int c = 0; c < BOX_W - 10; c++)
				{
					pixels[(BOX_Y + 20 + r) * PLAQUE_W + boxX + 5 + c] = 0xFF000000 | (c < 102 ? GAME_HEALTH : GAME_EMPTY);
				}
			}
		}
		else
		{
			top = BarSkin.top(theme, chipRgb, BOX_W);
			boxX = (PLAQUE_W - top.width) / 2 + top.left;
		}
		final BossHud hud = new BossHud();
		hud.boxX = boxX;
		hud.boxY = BOX_Y;
		hud.boxW = BOX_W;
		hud.boxH = BarSkin.TOP_BOX;
		hud.innerX = boxX + 5;
		hud.innerY = BOX_Y + 20;
		hud.innerW = BOX_W - 10;
		hud.innerH = BarSkin.TOP_STRIP;
		hud.hp = v.hp;
		hud.max = v.max;
		hud.tracked = v;
		hud.name = "Boss";
		hud.npcId = 0;
		final Graphics2D g = image.createGraphics();
		overlay.reset();
		if (!plain)
		{
			overlay.skin = top;
		}
		overlay.show(g, pixels, PLAQUE_W, PLAQUE_H, hud, 0L, true);
		g.dispose();
		return image;
	}

	/**
	 * A picture theme's still frame of the state on its native field ({@link PictureBar#frame}, the default light, never
	 * fitted), made {@code reduce} times smaller; null when the art is absent.
	 */
	private static synchronized BufferedImage picture(String picture, BarValues v, int chipRgb, int reduce)
	{
		final PictureBar bar = bar(picture);
		if (bar == null)
		{
			return null;
		}
		final int n = bar.fieldWidth();
		bar.frame(BarPixels.health(v, n), BarPixels.chip(v, n), BarPixels.unsure(v, n), v.kill, chipRgb,
			BarTweaks.LIGHT_DEFAULT);
		return PictureBar.reduced(bar.pixels(), bar.width(), bar.height(), reduce);
	}

	/**
	 * The preview's kept bar of a picture, made on first use ({@link PictureBar#of}); null when its art is absent. The
	 * bars belong to the preview (the Swing thread) and are never the overlay's.
	 */
	private static synchronized PictureBar bar(String picture)
	{
		final String key = Engine.stretch ? picture + " stretch" : picture;
		if (!BARS.containsKey(key))
		{
			BARS.put(key, PictureBar.of(picture));
		}
		return BARS.get(key);
	}

	/** Drops the preview's kept bars (plugin shutDown: an engine bar holds megabytes). */
	static synchronized void clear()
	{
		BARS.clear();
	}

	/** An image of the card's ground. */
	private static BufferedImage ground(int width, int height)
	{
		final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
		Arrays.fill(((DataBufferInt) image.getRaster().getDataBuffer()).getData(), 0xFF000000 | GROUND);
		return image;
	}

	/** Premultiplied ints laid over an opaque ground of the same size (source over, rounded per channel). */
	private static void over(int[] px, int[] ground)
	{
		for (int p = 0; p < px.length; p++)
		{
			final int s = px[p];
			final int k = 255 - (s >>> 24);
			if (k == 0)
			{
				ground[p] = s;
				continue;
			}
			final int d = ground[p];
			int out = 0xFF000000;
			for (int sh = 0; sh <= 16; sh += 8)
			{
				final int c = ((s >> sh) & 255) + (((d >> sh) & 255) * k + 127) / 255;
				out |= Math.min(255, c) << sh;
			}
			ground[p] = out;
		}
	}

	private static BufferedImage enlarged(BufferedImage image)
	{
		return enlarged(image, SCALE);
	}

	/** The picture with every pixel a block of {@code scale} x {@code scale}. */
	private static BufferedImage enlarged(BufferedImage image, int scale)
	{
		final int w = image.getWidth();
		final int h = image.getHeight();
		final int[] from = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		final BufferedImage big = new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_ARGB_PRE);
		final int[] to = ((DataBufferInt) big.getRaster().getDataBuffer()).getData();
		for (int y = 0; y < h * scale; y++)
		{
			for (int x = 0; x < w * scale; x++)
			{
				to[y * w * scale + x] = from[(y / scale) * w + x / scale];
			}
		}
		return big;
	}
}
