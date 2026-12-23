package com.customhealthbars;

/**
 * The "Boss bar theme" setting's choices: the monsters' look, then the game's own bar and the ten themes, each with its
 * {@link BarThemeChoice}, then the picture themes the boss bar alone offers (lot G1: the stained glass), which have no
 * {@link BarThemeChoice}. RuneLite stores the enum NAMES, so they are frozen at first release. STARRY_SKY: lot S1. INFERNO: lot I1.
 */
public enum BossThemeChoice
{
	SAME("Same as monsters", null, null),
	GAME(BarThemeChoice.GAME),
	RUNESTONE(BarThemeChoice.RUNESTONE),
	GILDED(BarThemeChoice.GILDED),
	DRAGON(BarThemeChoice.DRAGON),
	CROSSHAIR(BarThemeChoice.CROSSHAIR),
	CANDY_PINK(BarThemeChoice.CANDY_PINK),
	FROST(BarThemeChoice.FROST),
	GRIM_IRON(BarThemeChoice.GRIM_IRON),
	NEON_SYNTH(BarThemeChoice.NEON_SYNTH),
	ROYAL(BarThemeChoice.ROYAL),
	MINIMAL(BarThemeChoice.MINIMAL),
	STAINED_GLASS("Stained glass", BarThemeChoice.STAINED_GLASS, BarThemes.STAINED_GLASS),
	STARRY_SKY("Starry sky", BarThemeChoice.STARRY_SKY, BarThemes.STARRY_SKY),
	/** Lot I1: made before the monsters had it, so with no {@code choice}. The names here are those of {@link BarThemeChoice}. */
	INFERNO("Inferno", null, BarThemes.INFERNO);

	private final String label;
	/** The theme choice; null for {@link #SAME} (lot G3b and S3b: the monsters can choose both picture themes). */
	final BarThemeChoice choice;
	/** The boss bar's own theme; null for {@link #SAME}. */
	final BarTheme theme;

	BossThemeChoice(BarThemeChoice choice)
	{
		this(choice.toString(), choice, choice.theme);
	}

	BossThemeChoice(String label, BarThemeChoice choice, BarTheme theme)
	{
		this.label = label;
		this.choice = choice;
		this.theme = theme;
	}

	/**
	 * The boss bar's theme choice: the monsters' for {@link #SAME}, else this choice's; null for a picture theme, which
	 * has none ({@link #lookFor} gives its theme).
	 */
	BarThemeChoice themeFor(BarThemeChoice monsters)
	{
		return this == SAME ? monsters : choice;
	}

	/** The boss bar's theme: the monsters' for {@link #SAME}, else this choice's own (a picture theme's too). */
	BarTheme lookFor(BarThemeChoice monsters)
	{
		final BarThemeChoice c = themeFor(monsters);
		return c != null ? c.theme : theme;
	}

	/** The boss bar's tweaks text: the monsters' for {@link #SAME}, else the boss bar's own. */
	String tweaksFor(String monsters, String boss)
	{
		return this == SAME ? monsters : boss;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
