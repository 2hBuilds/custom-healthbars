package com.customhealthbars;

/**
 * Lot G3b: one monster picture for one (picture, inner w x h, damage colour) set: made when the skin is built
 * ({@link BarSkin#build} with pictures), shared by the monsters that use the skin. The seam the shared files name
 * ({@link BarSkin}, {@link BarSkins}, {@link BarSpot}, {@link BarOverlay}, {@link BarPreview}); {@link EngineSmall}
 * implements it. Package-private.
 */
interface SmallArt
{
	/** Why a picture is not drawn on a monster bar: 0 drawn, else an index into WHY. */
	String[] WHY = {
		null,
		"the picture's art did not load",
		"inner width %d is outside 30..176",
		"inner height %d is not 5, 7 or 9",
		"no picture %s for monster bars",
	};
	/** The reason codes. */
	int DRAWN = 0;
	int NO_ART = 1;
	int WIDTH = 2;
	int HEIGHT = 3;
	int NO_PICTURE = 4;
	/** The inner widths a monster picture is drawn at (the reference's range). */
	int MIN_W = 30;
	int MAX_W = 176;

	/** The monster picture of "dawn1", "starry1" or "inferno1"; null when {@link #why} is not 0. */
	static SmallArt of(String picture, int w, int h, int damage)
	{
		return why(picture, w, h) == DRAWN ? EngineSmall.of(picture, w, h, damage) : null;
	}

	/** The reason code for (picture, w, h): 0 when {@link #of} gives a picture. Allocates nothing. */
	static int why(String picture, int w, int h)
	{
		if (Engine.themeOf(picture) == null)
		{
			return NO_PICTURE;
		}
		if (Engine.theme(Engine.themeOf(picture)) == null)
		{
			return NO_ART;
		}
		if (w < MIN_W || w > MAX_W)
		{
			return WIDTH;
		}
		if (h != 5 && h != 7 && h != 9)
		{
			return HEIGHT;
		}
		return DRAWN;
	}

	/** The words of a reason, for the one debug line. */
	static String whyText(int why, String picture, int w, int h)
	{
		switch (why)
		{
			case WIDTH:
				return String.format(WHY[WIDTH], w);
			case HEIGHT:
				return String.format(WHY[HEIGHT], h);
			case NO_PICTURE:
				return String.format(WHY[NO_PICTURE], picture);
			case NO_ART:
				return WHY[NO_ART];
			default:
				return "drawn";
		}
	}

	/** The canvas's width: inner w + 2. */
	int width();

	/** The canvas's height: inner h + 2 (the strip), h + 5 (the glass's window route: 3 rows of light). */
	int height();

	/** A fresh per-monster painter for this art. */
	SmallBar bar();
}
