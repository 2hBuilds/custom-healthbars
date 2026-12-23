package com.customhealthbars;

/**
 * The "Theme" setting's choices: the game's own bar, then the ten themes of design kit 2, then (lot G3b) the stained
 * glass, (lot S3b) the Starry sky and (lot E4) the Inferno, each appended last (RuneLite stores the names).
 */
public enum BarThemeChoice
{
	GAME("Game", BarThemes.GAME),
	RUNESTONE("Runestone", BarThemes.RUNESTONE),
	GILDED("Gilded", BarThemes.GILDED),
	DRAGON("Dragon", BarThemes.DRAGON),
	CROSSHAIR("Crosshair", BarThemes.CROSSHAIR),
	CANDY_PINK("Candy Pink", BarThemes.CANDY_PINK),
	FROST("Frost", BarThemes.FROST),
	GRIM_IRON("Grim Iron", BarThemes.GRIM_IRON),
	NEON_SYNTH("Neon Synth", BarThemes.NEON_SYNTH),
	ROYAL("Royal", BarThemes.ROYAL),
	MINIMAL("Minimal", BarThemes.MINIMAL),
	/** Lot G3b: the stained glass "Dawn to dusk" over monsters (appended last: RuneLite stores the names). */
	STAINED_GLASS("Stained glass", BarThemes.STAINED_GLASS),
	/** Lot S3b: the Starry sky "starry1" over monsters (appended last; the name is permanent once released). */
	STARRY_SKY("Starry sky", BarThemes.STARRY_SKY),
	/** Lot E4: the Inferno "inferno1" over monsters (appended last; the name is permanent once released). */
	INFERNO("Inferno", BarThemes.INFERNO);

	private final String label;
	final BarTheme theme;

	BarThemeChoice(String label, BarTheme theme)
	{
		this.label = label;
		this.theme = theme;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
