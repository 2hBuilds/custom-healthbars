package com.customhealthbars;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * The cached images one bar is drawn from, for one theme, chip colour and size: a bar over a monster
 * ({@link #build}: a game bar's width and height and the size setting) or the game's top boss bar ({@link #top}: the
 * box's width). For a theme, {@code docs/research/ks_theme_reference.py}'s {@code skin_small} (the seed 9; the sizes
 * Game, Medium and Large are its S, M and L) or {@code skin_top} (the seed 11 plus the theme's index) and
 * {@code strips} ported line for line and cut into images; for the Game theme the game's own bar: no growth at any
 * size, the frame the empty colour, flat strips. Every image is {@code TYPE_INT_ARGB_PRE} through {@link BarArt#image}.
 * Built once, never per frame.
 *
 * <p>The reference's canvas has {@link #pad} pixels of light around the silhouette's bounding box (8 over a monster,
 * 15 on the top bar); the {@link #frame} is that canvas less the pad on every side, and {@link #under} the whole
 * canvas.
 *
 * <p>Choice: the Game theme's kill frame is its frame (it has no edge to light).
 * <p>Choice: a top skin's {@link #size} is null, and a monster's skin has no lettering places (0) nor colours (null).
 */
final class BarSkin
{
	/** The light around a theme's bar over a monster on every side. */
	private static final int P = 8;
	private static final int SEED = 9;
	/** The light around a theme's top plaque on every side. */
	private static final int TOP_P = 15;
	/** The top bar's box height and its strip's height. */
	static final int TOP_BOX = 42;
	static final int TOP_STRIP = 17;
	/** The top bar's own colours: the empty part and the health. */
	private static final int TOP_EMPTY = 0xC80000;
	private static final int TOP_HEALTH = 0x00C800;

	/** The theme this skin was built for; an equal theme in another object replaces it ({@link #sameTheme}). */
	BarTheme theme;
	final int chipRgb;
	final BarSize size;
	/** {@link Engine#stretch} as the skin was built: its monster picture is made with it. */
	private final boolean stretch;
	private final int gameWidth;
	private final int gameHeight;
	/** A skin of the top boss bar. */
	final boolean boss;
	/** From the game's rectangle to the frame image's corner, left and up. */
	final int left;
	final int top;
	/** The frame image's size. */
	final int width;
	final int height;
	/** The bar's rectangle inside the frame image: its corner and size. */
	final int inX;
	final int inY;
	final int inner;
	final int innerHeight;
	/** The light's reach beyond the frame image on every side; 0 for the Game theme. */
	final int pad;
	final BufferedImage frame;
	/** The frame on a kill shot. */
	final BufferedImage frameKill;
	final BufferedImage health;
	final BufferedImage chip;
	/** The unsure part: diagonal stripes, two pixels wide, of the chip's colours over the health's. */
	final BufferedImage unsure;
	final BufferedImage trail;
	/** White, for the shine, the flash and the beat. */
	final BufferedImage white;
	/** The cells' marks over the fill; null when clear. */
	final BufferedImage over;
	/** The glow or the soft shadow, {@link #pad} larger than the frame image on every side; null for Game. */
	final BufferedImage under;
	final BufferedImage underKill;
	/** The lit leading edge's two columns, and the three columns after it over the fill or the chip; null for none. */
	final BufferedImage lead;
	final BufferedImage tipFill;
	final BufferedImage tipChip;
	/** The chip's dark first column; null for Game. */
	final BufferedImage chipDark;
	/** A column mark: the theme's mark colour, then a dark column (Game: one white column). */
	final BufferedImage mark;
	/** The top bar's small marker above a column mark (9 x 5); null over a monster and for Game. */
	final BufferedImage marker;
	/** The top bar's lettering places in the frame image: the name's, the number's and the plate's top. */
	final int nameX;
	final int nameY;
	final int numberX;
	final int numberY;
	final int plateTop;
	/** The top bar's lettering colours; null over a monster and for Game. */
	final Color nameFace;
	final Color nameBack;
	final Color numberFace;
	/**
	 * Lot G3b: the monster picture this skin draws instead of its images; null for a drawn theme, on the top bar, and
	 * for a picture theme whose picture is not drawn at this size (then the images are the Game look's).
	 */
	final SmallArt small;

	/** Everything a skin is made of, filled by one of the builders below. */
	private static final class Parts
	{
		BarTheme theme;
		int chipRgb;
		BarSize size;
		boolean stretch;
		int gameWidth;
		int gameHeight;
		boolean boss;
		int left;
		int top;
		int width;
		int height;
		int inX;
		int inY;
		int inner;
		int innerHeight;
		int pad;
		BufferedImage frame;
		BufferedImage frameKill;
		BufferedImage health;
		BufferedImage chip;
		BufferedImage unsure;
		BufferedImage trail;
		BufferedImage white;
		BufferedImage over;
		BufferedImage under;
		BufferedImage underKill;
		BufferedImage lead;
		BufferedImage tipFill;
		BufferedImage tipChip;
		BufferedImage chipDark;
		BufferedImage mark;
		BufferedImage marker;
		int nameX;
		int nameY;
		int numberX;
		int numberY;
		int plateTop;
		Color nameFace;
		Color nameBack;
		Color numberFace;
	}

	private BarSkin(Parts p)
	{
		this(p, null);
	}

	private BarSkin(Parts p, SmallArt small)
	{
		this.small = small;
		theme = p.theme;
		chipRgb = p.chipRgb;
		size = p.size;
		stretch = p.stretch;
		gameWidth = p.gameWidth;
		gameHeight = p.gameHeight;
		boss = p.boss;
		left = p.left;
		top = p.top;
		width = p.width;
		height = p.height;
		inX = p.inX;
		inY = p.inY;
		inner = p.inner;
		innerHeight = p.innerHeight;
		pad = p.pad;
		frame = p.frame;
		frameKill = p.frameKill;
		health = p.health;
		chip = p.chip;
		unsure = p.unsure;
		trail = p.trail;
		white = p.white;
		over = p.over;
		under = p.under;
		underKill = p.underKill;
		lead = p.lead;
		tipFill = p.tipFill;
		tipChip = p.tipChip;
		chipDark = p.chipDark;
		mark = p.mark;
		marker = p.marker;
		nameX = p.nameX;
		nameY = p.nameY;
		numberX = p.numberX;
		numberY = p.numberY;
		plateTop = p.plateTop;
		nameFace = p.nameFace;
		nameBack = p.nameBack;
		numberFace = p.numberFace;
	}

	static BarSkin build(BarTheme theme, int chipRgb, int gameWidth, int gameHeight, BarSize size)
	{
		return build(theme, chipRgb, gameWidth, gameHeight, size, false);
	}

	/**
	 * A bar over a monster; lot G3b: for a picture theme with {@code pictures}, the monster picture of inner
	 * {@code gameWidth + 2 growX} x {@code gameHeight + 2 growY} ({@link SmallArt#of}) in {@link #small}, the Game
	 * look's images always (the fallback), and when the picture is drawn the geometry of the page's D2: the inner area
	 * at (1, 1) of the picture's canvas, the canvas {@code growX + 1} left of and {@code growY + 1} above the game's
	 * rectangle, no pad; when it is not, the Game look's own geometry.
	 *
	 * <p>Choice (lot G3b): with no pictures (the five-argument build: the drawn tiles) a picture theme
	 * keeps the skin it had before G3b, the theme's drawn one, so every caller of the five-argument build is unchanged.
	 */
	static BarSkin build(BarTheme theme, int chipRgb, int gameWidth, int gameHeight, BarSize size,
		boolean pictures)
	{
		final Parts p = new Parts();
		p.theme = theme;
		p.chipRgb = chipRgb;
		p.size = size;
		p.gameWidth = gameWidth;
		p.gameHeight = gameHeight;
		p.stretch = Engine.stretch;
		SmallArt small = null;
		if (theme.picture != null && pictures)
		{
			final int w = gameWidth + 2 * size.growX;
			final int h = gameHeight + 2 * size.growY;
			small = SmallArt.of(theme.picture, w, h, chipRgb);
			plain(p, BarThemes.GAME.trough[0], BarThemes.GAME.fill[2]);
			if (small != null)
			{
				p.left = size.growX + 1;
				p.top = size.growY + 1;
				p.width = small.width();
				p.height = small.height();
				p.inX = 1;
				p.inY = 1;
				p.inner = w;
				p.innerHeight = h;
				p.pad = 0;
				// the column mark: 2 wide over every inner row, in the theme's mark colour (fix round)
				p.mark = BarArt.image(flat(2 * h, theme.mark), 2, h);
			}
		}
		else if (theme.plain)
		{
			plain(p, theme.trough[0], theme.fill[2]);
		}
		else
		{
			small(p);
		}
		return new BarSkin(p, small);
	}

	/**
	 * The top boss bar for a box {@code width x 42}: for a theme the reference's {@code skin_top}, the frame image
	 * covering the box; for the Game theme the strip alone, {@code width x 17}, in the top bar's own colours.
	 */
	static BarSkin top(BarTheme theme, int chipRgb, int width)
	{
		final Parts p = new Parts();
		p.theme = theme;
		p.chipRgb = chipRgb;
		p.boss = true;
		p.gameWidth = width;
		if (theme.plain)
		{
			p.gameHeight = TOP_STRIP;
			plain(p, TOP_EMPTY, TOP_HEALTH);
		}
		else
		{
			p.gameHeight = TOP_BOX;
			topPlaque(p);
		}
		return new BarSkin(p);
	}

	/**
	 * Whether {@code other} is this skin's theme: by identity first; an equal theme in another object is taken in, so
	 * that the next frame meets the identity.
	 */
	private boolean sameTheme(BarTheme other)
	{
		if (theme == other)
		{
			return true;
		}
		if (!theme.equals(other))
		{
			return false;
		}
		theme = other;
		return true;
	}

	/** Whether this skin was built for exactly these, over a monster; the theme by value. */
	boolean isFor(BarTheme theme, int chipRgb, int gameWidth, int gameHeight, BarSize size)
	{
		return !boss && stretch == Engine.stretch && sameTheme(theme) && this.chipRgb == chipRgb && this.gameWidth == gameWidth
			&& this.gameHeight == gameHeight && this.size == size;
	}

	/** Whether this skin was built for exactly these, on the top bar; the theme by value. */
	boolean isForTop(BarTheme theme, int chipRgb, int width)
	{
		return boss && sameTheme(theme) && this.chipRgb == chipRgb && this.gameWidth == width;
	}

	/** The Game theme: the game's own bar of {@code gameWidth x gameHeight}, the frame the empty colour, flat strips. */
	private static void plain(Parts p, int empty, int healthRgb)
	{
		final int w = p.gameWidth;
		final int h = p.gameHeight;
		p.width = w;
		p.height = h;
		p.inner = w;
		p.innerHeight = h;
		final int n = w * h;
		p.frame = BarArt.image(flat(n, empty), w, h);
		p.frameKill = p.frame;
		final int[] health = flat(n, healthRgb);
		final int[] chip = flat(n, p.chipRgb);
		p.health = BarArt.image(health, w, h);
		p.chip = BarArt.image(chip, w, h);
		final int[] unsure = new int[n];
		for (int j = 0; j < h; j++)
		{
			for (int i = 0; i < w; i++)
			{
				unsure[j * w + i] = ((i + j) / 2) % 2 == 0 ? chip[j * w + i] : health[j * w + i];
			}
		}
		p.unsure = BarArt.image(unsure, w, h);
		p.trail = BarArt.image(flat(n, pale(p.chipRgb)), w, h);
		p.white = BarArt.image(flat(n, BarArt.WHITE), w, h);
		p.mark = BarArt.image(flat(h, BarArt.WHITE), 1, h);
	}

	/** The reference's {@code skin_small}: a theme's bar over a monster. */
	private static void small(Parts p)
	{
		final BarTheme theme = p.theme;
		final int gameWidth = p.gameWidth;
		final int gameHeight = p.gameHeight;
		final BarSize size = p.size;
		final int sw = gameWidth + 120;
		final int sh = gameHeight + 80;
		Shapes s = new Shapes(theme, gameWidth, gameHeight, size, 60, 40, sw, sh);
		final int[] box = BarArt.bbox(s.whole, sw, sh);
		final int w = box[2] - box[0] + 1 + 16;
		final int h = box[3] - box[1] + 1 + 16;
		s = new Shapes(theme, gameWidth, gameHeight, size, 60 - box[0] + 8, 40 - box[1] + 8, w, h);
		final int b = s.b;
		final int ox = s.x0 + b + s.gx;
		final int oy = s.y0 + b + s.gy;
		int tx = s.x0 + b;
		final int ty = s.y0 + b;
		int tw = s.iw;
		final int th = s.ih;
		if (s.medal)
		{
			tx = s.mcx + s.mr + 1;
			tw = s.x0 + b + s.iw - tx;
		}
		p.pad = P;
		p.left = ox - P;
		p.top = oy - P;
		p.width = w - 2 * P;
		p.height = h - 2 * P;
		p.inX = tx - P;
		p.inY = ty - P;
		p.inner = tw;
		p.innerHeight = th;

		final int[] v = BarArt.values255(s.whole);
		final int[] wide = BarArt.blur(v, w, h, BarArt.K26);
		final int[] tight = BarArt.blur(v, w, h, BarArt.K104);
		final int[] dark = BarArt.blur(v, w, h, BarArt.K15);
		final int[] light = theme.glow >= 0 ? BarArt.glowFrom(wide, tight, dark, theme.glow, theme.glowS)
			: BarArt.halo(s.whole, w, h);
		p.under = BarArt.image(light, w, h);
		p.underKill = BarArt.image(BarArt.glowFrom(wide, tight, dark, BarArt.KILL_GLOW, 100), w, h);
		p.frame = cut(frameSmall(theme, s, w, h, false), w, h, P);
		p.frameKill = cut(frameSmall(theme, s, w, h, true), w, h, P);
		strips(p, theme, tw, th, SEED, false);
	}

	/** The reference's {@code skin_top}: a theme's plaque over the top bar's box. */
	private static void topPlaque(Parts p)
	{
		final BarTheme theme = p.theme;
		final int bw = p.gameWidth;
		final int sw = bw + 200;
		final int sh = TOP_BOX + 120;
		TopShapes s = new TopShapes(theme, bw, 100, 60, sw, sh);
		final int[] box = BarArt.bbox(s.whole, sw, sh);
		final int w = box[2] - box[0] + 1 + 30;
		final int h = box[3] - box[1] + 1 + 30;
		final int bx = 100 - box[0] + 15;
		final int by = 60 - box[1] + 15;
		s = new TopShapes(theme, bw, bx, by, w, h);
		final int seed = 11 + theme.index;
		final int tx = s.medal ? s.mcx + s.mr + 6 : bx + 5;
		final int tw = bx + bw - 5 - tx;
		final int ty = by + 20;
		final int th = TOP_STRIP;
		p.pad = TOP_P;
		p.left = bx - TOP_P;
		p.top = by - TOP_P;
		p.width = w - 2 * TOP_P;
		p.height = h - 2 * TOP_P;
		p.inX = tx - TOP_P;
		p.inY = ty - TOP_P;
		p.inner = tw;
		p.innerHeight = th;

		final int[] v = BarArt.values255(s.whole);
		final int[] wide = BarArt.blur(v, w, h, BarArt.K50);
		final int[] tight = BarArt.blur(v, w, h, BarArt.K20);
		final int[] dark = BarArt.blur(v, w, h, BarArt.K15);
		final int[] light = theme.glow >= 0 ? BarArt.glowFrom(wide, tight, dark, theme.glow, theme.glowS)
			: BarArt.shadow(s.whole, w, h);
		p.under = BarArt.image(light, w, h);
		p.underKill = BarArt.image(BarArt.glowFrom(wide, tight, dark, BarArt.KILL_GLOW, 100), w, h);
		p.frame = cut(frameTop(theme, s, w, h, seed, false, tx, ty, tw, th), w, h, TOP_P);
		p.frameKill = cut(frameTop(theme, s, w, h, seed, true, tx, ty, tw, th), w, h, TOP_P);
		strips(p, theme, tw, th, seed, true);
		if (theme.nameCentred)
		{
			p.nameX = (tx + tx + tw) / 2 - TOP_P;
		}
		else
		{
			p.nameX = tx + 1 - TOP_P;
		}
		p.nameY = by + 2 - TOP_P;
		if (theme.numberRight)
		{
			p.numberX = tx + tw - 1 - TOP_P;
			p.numberY = by + 2 - TOP_P;
		}
		else
		{
			p.numberX = (tx + tx + tw) / 2 - TOP_P;
			p.numberY = ty + 1 - TOP_P;
		}
		p.plateTop = s.y0 - TOP_P;
		p.nameFace = new Color(theme.nameColour);
		p.nameBack = new Color(theme.nameShadow);
		p.numberFace = new Color(theme.numberColour);
	}

	/**
	 * The reference's {@code strips}, for a bar over a monster or the top bar ({@code top}): the fill, the chip, the
	 * unsure part, the trail, the cells' marks over them, and the small pieces (the lit edge and its tip, the chip's
	 * dark column, the column mark, and on the top bar its marker).
	 */
	private static void strips(Parts p, BarTheme theme, int tw, int th, int seed, boolean top)
	{
		final int[] fill = BarArt.fillRows(theme.fill, th);
		final int[] fill2 = theme.fill2 != null ? BarArt.fillRows(theme.fill2, th) : null;
		final int[] chipRows = BarArt.fillRows(BarArt.chipRamp(theme, p.chipRgb), th);
		final String kind = theme.tex;
		final int glossTo = theme.gloss && th >= 7 ? Math.max(2, 42 * th / 100) : 0;
		final int[] health = new int[tw * th];
		final int[] chip = new int[tw * th];
		final int[] unsure = new int[tw * th];
		final int[] trail = new int[tw * th];
		for (int j = 0; j < th; j++)
		{
			for (int i = 0; i < tw; i++)
			{
				int base = fill[j];
				if (fill2 != null)
				{
					base = BarArt.mix(fill[j], fill2[j], i, Math.max(1, tw - 1));
				}
				if (kind != null)
				{
					base = BarArt.tex(kind, i, j, th, base, seed);
				}
				int ch = BarArt.tex("grain", i, j, th, chipRows[j], seed);
				int un = ((i + j) / 2) % 2 == 0 ? chipRows[j] : base;
				if (1 <= j && j < glossTo)
				{
					base = BarArt.mix(base, BarArt.WHITE, 30, 100);
					ch = BarArt.mix(ch, BarArt.WHITE, 30, 100);
					un = BarArt.mix(un, BarArt.WHITE, 30, 100);
				}
				health[j * tw + i] = BarArt.opaque(base);
				chip[j * tw + i] = BarArt.opaque(ch);
				unsure[j * tw + i] = BarArt.opaque(un);
				trail[j * tw + i] = BarArt.opaque(BarArt.mix(chipRows[j], BarArt.WHITE, 62, 100));
			}
		}
		final int[] over = new int[tw * th];
		final int trough = theme.trough[0];
		if (top)
		{
			// no cells on a bar narrower than two columns a cell: the marks would crowd the whole fill
			final int cells = tw >= 2 * theme.cells ? theme.cells : 0;
			for (int k = 1; k < cells; k++)
			{
				final int col = k * tw / cells;
				for (int j = 0; j < th; j++)
				{
					if (theme.div != null)
					{
						if (col - 1 >= 0)
						{
							over[j * tw + col - 1] = BarArt.opaque(theme.div[0]);
						}
						over[j * tw + col] = BarArt.opaque(theme.div[1]);
					}
					else
					{
						over[j * tw + col] = BarArt.argb(217, trough);
					}
				}
			}
		}
		else
		{
			final int cells = tw >= 2 * theme.scells ? theme.scells : 0;
			final int alpha = theme.sb == 0 ? 179 : 115;
			for (int k = 1; k < cells; k++)
			{
				final int col = k * tw / cells;
				for (int j = 0; j < th; j++)
				{
					over[j * tw + col] = BarArt.argb(alpha, trough);
				}
			}
		}
		boolean clear = true;
		for (int o : over)
		{
			if (o != 0)
			{
				clear = false;
				break;
			}
		}
		p.health = BarArt.image(health, tw, th);
		p.chip = BarArt.image(chip, tw, th);
		p.unsure = BarArt.image(unsure, tw, th);
		p.trail = BarArt.image(trail, tw, th);
		p.white = BarArt.image(flat(tw * th, BarArt.WHITE), tw, th);
		p.over = clear ? null : BarArt.image(over, tw, th);
		if (theme.lead > 0)
		{
			// the lead's strength per 10000, times 80 % over a monster; A2 is 35 % of A1's
			final int strength = top ? theme.lead : theme.lead * 80 / 100;
			final int a1 = (strength * 255 + 5000) / 10000;
			final int a2 = (strength * 35 / 100 * 255 + 5000) / 10000;
			final int[] lead = new int[2 * th];
			final int[] tipFill = new int[3 * th];
			final int[] tipChip = new int[3 * th];
			final int[] tipAlpha = {128, 64, 26};
			for (int j = 0; j < th; j++)
			{
				lead[j * 2] = BarArt.argb(a2, BarArt.WHITE);
				lead[j * 2 + 1] = BarArt.argb(a1, BarArt.WHITE);
				for (int k = 0; k < 3; k++)
				{
					tipFill[j * 3 + k] = BarArt.argb(tipAlpha[k], fill[th / 2]);
					tipChip[j * 3 + k] = BarArt.argb(tipAlpha[k], chipRows[th / 2]);
				}
			}
			p.lead = BarArt.image(lead, 2, th);
			p.tipFill = BarArt.image(tipFill, 3, th);
			p.tipChip = BarArt.image(tipChip, 3, th);
		}
		final int[] chipDark = new int[th];
		java.util.Arrays.fill(chipDark, BarArt.argb(102, BarArt.BLACK));
		p.chipDark = BarArt.image(chipDark, 1, th);
		final int[] mark = new int[2 * th];
		for (int j = 0; j < th; j++)
		{
			mark[j * 2] = BarArt.opaque(theme.mark);
			mark[j * 2 + 1] = BarArt.argb(115, BarArt.BLACK);
		}
		p.mark = BarArt.image(mark, 2, th);
		if (top)
		{
			final int[] marker = new int[9 * 5];
			for (int x = 0; x < 9; x++)
			{
				marker[x] = BarArt.opaque(BarArt.BLACK);
			}
			for (int row = 1; row < 5; row++)
			{
				final int r = 4 - row;
				for (int x = 0; x < 9; x++)
				{
					final int dx = x - 4;
					if (Math.abs(dx) <= r)
					{
						marker[row * 9 + x] = BarArt.opaque(theme.mark);
					}
					else if (Math.abs(dx) == r + 1)
					{
						marker[row * 9 + x] = BarArt.opaque(BarArt.BLACK);
					}
				}
			}
			p.marker = BarArt.image(marker, 9, 5);
		}
	}

	/** {@code n} opaque pixels of one colour. */
	private static int[] flat(int n, int rgb)
	{
		final int[] out = new int[n];
		java.util.Arrays.fill(out, BarArt.opaque(rgb));
		return out;
	}

	/** Each channel {@code c + (255 - c) * 6 / 10}. */
	private static int pale(int rgb)
	{
		int out = 0;
		for (int shift = 0; shift <= 16; shift += 8)
		{
			final int c = (rgb >> shift) & 0xFF;
			out |= (c + (255 - c) * 6 / 10) << shift;
		}
		return out;
	}

	/** The canvas less {@code pad} on every side, as an image. */
	private static BufferedImage cut(int[] canvas, int w, int h, int pad)
	{
		final int cw = w - 2 * pad;
		final int ch = h - 2 * pad;
		final int[] out = new int[cw * ch];
		for (int y = 0; y < ch; y++)
		{
			System.arraycopy(canvas, (y + pad) * w + pad, out, y * cw, cw);
		}
		return BarArt.image(out, cw, ch);
	}

	/** The reference's {@code small_shapes}: the bar's silhouette and its medallion on a {@code w x h} canvas. */
	private static final class Shapes
	{
		final int gx;
		final int gy;
		final int b;
		final int iw;
		final int ih;
		final int x0;
		final int y0;
		final int cy;
		final byte[] m;
		final boolean medal;
		final int mr;
		final int mcx;
		final byte[] ring;
		final byte[] whole;

		Shapes(BarTheme theme, int gw, int gh, BarSize size, int x0, int y0, int w, int h)
		{
			gx = size.growX;
			gy = size.growY;
			final int sb = theme.sb;
			b = size == BarSize.GAME ? sb : theme.sbl;
			iw = gw + 2 * gx;
			ih = gh + 2 * gy;
			final int ow = iw + 2 * b;
			final int oh = ih + 2 * b;
			final int x1 = x0 + ow - 1;
			final int y1 = y0 + oh - 1;
			this.x0 = x0;
			this.y0 = y0;
			cy = (y0 + y1) / 2;
			final String kind = theme.ssil != null ? theme.ssil : theme.sil;
			final int e = kind.equals("point") || kind.equals("slant") ? Math.max(2, oh / 2) : 0;
			m = new byte[w * h];
			if (kind.equals("round"))
			{
				BarArt.rrect(m, w, h, x0, y0, x1, y1, size == BarSize.GAME ? 2 : oh / 2);
			}
			else if (kind.equals("chamfer"))
			{
				BarArt.silhouette(m, w, h, "chamfer", x0, y0, x1, y1, e, size == BarSize.GAME ? 1 : 2, 0);
			}
			else
			{
				BarArt.silhouette(m, w, h, kind, x0, y0, x1, y1, e, 5, 8);
			}
			if (b == 0)
			{
				BarArt.rect(m, w, h, x0, y0, x1, y1);
			}
			medal = size == BarSize.LARGE && theme.medalArt != null;
			mr = oh / 2 + 2;
			mcx = kind.equals("point") ? x0 - (e - 2) : x0 - 1;
			if (medal)
			{
				ring = new byte[w * h];
				BarArt.disc(ring, w, h, mcx, cy, mr);
				whole = BarArt.maskOr(m, ring);
			}
			else
			{
				ring = null;
				whole = m;
			}
		}
	}

	/** The reference's {@code frame_small}: the frame, the trough and the medallion, on the kill shot or not. */
	private static int[] frameSmall(BarTheme theme, Shapes s, int w, int h, boolean kill)
	{
		final int[] out = new int[w * h];
		final int b = s.b;
		if (b >= 2)
		{
			int[] ramp = theme.splate != null ? theme.splate : theme.plate;
			if (kill)
			{
				ramp = new int[]{ramp[0], ramp[1], ramp[2], ramp[3], BarArt.KILL_EDGE};
			}
			BarArt.paint(out, BarArt.shade(s.m, w, h, ramp, b >= 3 ? 1 : 0, 0, SEED, 0, 0));
			if (kill)
			{
				BarArt.paintLine(out, w, h, BarArt.contour(s.m, w, h, 1), BarArt.WHITE, BarArt.KILL_EDGE,
					BarArt.KILL_GLOW);
			}
			else if (theme.strim != null)
			{
				final int[] t = theme.strim;
				BarArt.paintLine(out, w, h, BarArt.contour(s.m, w, h, 1), t[0], t[1], t[2]);
			}
		}
		else if (b == 1)
		{
			final int line = kill ? BarArt.KILL_EDGE : theme.sline;
			BarArt.paint(out, BarArt.shade(s.m, w, h, new int[]{line, line, line, line, line}, 0, 0, SEED, 0, 0));
		}
		final int base = theme.trough[0];
		final int shadow = theme.trough[1];
		final int tx0 = s.x0 + b;
		final int ty0 = s.y0 + b;
		for (int y = ty0; y < ty0 + s.ih; y++)
		{
			for (int x = tx0; x < tx0 + s.iw; x++)
			{
				out[y * w + x] = BarArt.opaque(y == ty0 && s.ih >= 7 ? shadow : base);
			}
		}
		if (s.medal)
		{
			BarArt.paint(out, BarArt.shade(s.ring, w, h, theme.medalRing, 1, 0, SEED, 0, 0));
			final byte[] inner = new byte[w * h];
			BarArt.disc(inner, w, h, s.mcx, s.cy, s.mr - 3);
			final int d = theme.medalDisc;
			BarArt.paint(out, BarArt.shade(inner, w, h, new int[]{d, d, d, d, BarArt.BLACK}, 0, 0, SEED, 0, 0));
			final int icon = kill && theme.medalLights ? BarArt.KILL_GLOW : theme.medalIcon;
			BarArt.stamp(out, w, h, BarArt.tiny(theme.medalArt), s.mcx, s.cy, icon, -1);
		}
		return out;
	}

	/** The reference's {@code top_shapes}: the plaque, its end pieces and crest, its gems and its medallion. */
	private static final class TopShapes
	{
		final int x0;
		final int y0;
		final int x1;
		final int y1;
		final int cy;
		final int cx;
		final byte[] m;
		final byte[] ends;
		final byte[] gem;
		final boolean medal;
		final int mr;
		final int mcx;
		final byte[] ring;
		final byte[] whole;
		final int bx;
		final int by;

		TopShapes(BarTheme theme, int bw, int bx, int by, int w, int h)
		{
			final int g = theme.grow;
			x0 = bx - g;
			y0 = by - g;
			x1 = bx + bw - 1 + g;
			y1 = by + 41 + g;
			cy = (y0 + y1) / 2;
			final int e = theme.ext;
			m = new byte[w * h];
			BarArt.silhouette(m, w, h, theme.sil, x0, y0, x1, y1, e, theme.cut, theme.rad);
			ends = new byte[w * h];
			final String fin = theme.finial;
			for (int side = 0; side < 2; side++)
			{
				if ("diamond".equals(fin))
				{
					BarArt.poly(ends, w, h, new int[]{fx(side, x0 - 10), cy, fx(side, x0 - 1), cy - 11, fx(side, x0 + 8), cy,
						fx(side, x0 - 1), cy + 11});
				}
				else if ("spikes".equals(fin))
				{
					BarArt.poly(ends, w, h, new int[]{fx(side, x0 - 15), cy, fx(side, x0 + 2), cy - 5, fx(side, x0 + 2),
						cy + 5});
					BarArt.poly(ends, w, h, new int[]{fx(side, x0 - 9), cy - 15, fx(side, x0 + 2), cy - 13,
						fx(side, x0 + 2), cy - 5});
					BarArt.poly(ends, w, h, new int[]{fx(side, x0 - 9), cy + 15, fx(side, x0 + 2), cy + 13,
						fx(side, x0 + 2), cy + 5});
				}
			}
			cx = (x0 + x1) / 2;
			if (theme.crest)
			{
				BarArt.poly(ends, w, h, new int[]{cx - 13, y0, cx, y0 - 8, cx + 13, y0, cx, y0 + 6});
			}
			gem = new byte[w * h];
			if ("diamond".equals(fin))
			{
				for (int side = 0; side < 2; side++)
				{
					final int ax = side == 0 ? x0 - 1 : x1 + 1;
					BarArt.poly(gem, w, h, new int[]{ax - 4, cy, ax, cy - 5, ax + 4, cy, ax, cy + 5});
				}
			}
			if (theme.crest)
			{
				BarArt.poly(gem, w, h, new int[]{cx - 6, y0 - 1, cx, y0 - 5, cx + 6, y0 - 1, cx, y0 + 3});
			}
			medal = theme.medalArt != null;
			mr = 19;
			mcx = theme.sil.equals("point") ? x0 - 2 : x0 + 6;
			byte[] all = BarArt.maskOr(m, ends);
			if (medal)
			{
				ring = new byte[w * h];
				BarArt.disc(ring, w, h, mcx, cy, mr);
				all = BarArt.maskOr(all, ring);
			}
			else
			{
				ring = null;
			}
			whole = all;
			this.bx = bx;
			this.by = by;
		}

		/** An x on the left end, or mirrored onto the right end. */
		private int fx(int side, int x)
		{
			return side == 0 ? x : x0 + x1 - x;
		}
	}

	/** One opaque row of pixels from {@code xa} to {@code xb}, both included, inside the canvas. */
	private static void hline(int[] layer, int w, int h, int xa, int xb, int y, int c)
	{
		for (int x = Math.min(xa, xb); x <= Math.max(xa, xb); x++)
		{
			if (0 <= x && x < w && 0 <= y && y < h)
			{
				layer[y * w + x] = BarArt.opaque(c);
			}
		}
	}

	/** One opaque column of pixels from {@code ya} to {@code yb}, both included, inside the canvas. */
	private static void vline(int[] layer, int w, int h, int x, int ya, int yb, int c)
	{
		for (int y = Math.min(ya, yb); y <= Math.max(ya, yb); y++)
		{
			if (0 <= x && x < w && 0 <= y && y < h)
			{
				layer[y * w + x] = BarArt.opaque(c);
			}
		}
	}

	/**
	 * The reference's {@code frame_top}: the plate, its trim, the end pieces and gems, the studs and rivets, the
	 * medallion, the lip around the bar and the trough, on the kill shot or not.
	 */
	private static int[] frameTop(BarTheme theme, TopShapes s, int w, int h, int seed, boolean kill, int tx, int ty,
		int tw, int th)
	{
		final int[] out = new int[w * h];
		int[] plate = theme.plate;
		if (kill)
		{
			plate = new int[]{plate[0], plate[1], plate[2], plate[3], BarArt.KILL_EDGE};
		}
		BarArt.paint(out, BarArt.shade(s.m, w, h, plate, theme.bevel, theme.speckle, seed, s.bx, s.by));
		if (theme.trim != null)
		{
			final int[] t = kill ? new int[]{BarArt.WHITE, BarArt.KILL_EDGE, BarArt.KILL_GLOW} : theme.trim;
			BarArt.paintLine(out, w, h, BarArt.contour(s.m, w, h, theme.trimIn), t[0], t[1], t[2]);
		}
		if (theme.metal != null)
		{
			BarArt.paint(out, BarArt.shade(s.ends, w, h, theme.metal, 1, 0, seed, s.bx, s.by));
			if (theme.gem != null)
			{
				BarArt.paint(out, BarArt.shade(s.gem, w, h, theme.gem, 1, 0, seed, s.bx, s.by));
			}
		}
		final int x0 = s.x0;
		final int y0 = s.y0;
		final int x1 = s.x1;
		final int y1 = s.y1;
		if (theme.studs != null)
		{
			final int li = theme.studs[0];
			final int mi = theme.studs[1];
			final int da = theme.studs[2];
			final java.util.List<int[]> spots = new java.util.ArrayList<>();
			spots.add(new int[]{x0 + 4, y0 + 4});
			spots.add(new int[]{x1 - 6, y0 + 4});
			spots.add(new int[]{x0 + 4, y1 - 6});
			spots.add(new int[]{x1 - 6, y1 - 6});
			if (theme.rivets)
			{
				for (int x = x0 + 44; x < x1 - 40; x += 40)
				{
					spots.add(new int[]{x, y0 + 3});
					spots.add(new int[]{x, y1 - 5});
				}
			}
			for (int[] spot : spots)
			{
				for (int dx = 0; dx < 3; dx++)
				{
					for (int dy = 0; dy < 3; dy++)
					{
						final int c = dx + dy < 2 ? li : dx + dy > 2 ? da : mi;
						out[(spot[1] + dy) * w + spot[0] + dx] = BarArt.opaque(c);
					}
				}
			}
		}
		if (s.medal)
		{
			BarArt.paint(out, BarArt.shade(s.ring, w, h, theme.medalRing, 2, 0, seed, s.bx, s.by));
			final byte[] inner = new byte[w * h];
			BarArt.disc(inner, w, h, s.mcx, s.cy, s.mr - 5);
			final int d = theme.medalDisc;
			BarArt.paint(out, BarArt.shade(inner, w, h, new int[]{d, d, d, d, BarArt.BLACK}, 0, 0, seed, s.bx, s.by));
			final int icon = kill && theme.medalLights ? BarArt.KILL_GLOW : theme.medalIcon;
			BarArt.stamp(out, w, h, BarArt.icon(theme.medalArt), s.mcx, s.cy, icon, BarArt.BLACK);
		}
		final int tx1 = tx + tw;
		final int lipD = theme.lip != null ? theme.lip[0] : theme.plate[3];
		final int lipL = theme.lip != null ? theme.lip[1] : theme.plate[2];
		hline(out, w, h, tx - 1, tx1, ty - 1, lipD);
		vline(out, w, h, tx - 1, ty - 1, ty + th, lipD);
		hline(out, w, h, tx - 1, tx1, ty + th, lipL);
		vline(out, w, h, tx1, ty, ty + th, lipL);
		final int base = theme.trough[0];
		final int shadow = theme.trough[1];
		for (int y = ty; y < ty + th; y++)
		{
			for (int x = tx; x < tx1; x++)
			{
				out[y * w + x] = BarArt.opaque(base);
			}
		}
		hline(out, w, h, tx, tx1 - 1, ty, shadow);
		hline(out, w, h, tx, tx1 - 1, ty + 1, BarArt.mix(shadow, base, 1, 2));
		return out;
	}
}
