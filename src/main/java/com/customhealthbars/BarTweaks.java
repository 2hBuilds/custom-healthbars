package com.customhealthbars;

import java.util.Locale;
import java.util.Objects;

/**
 * The player's tweaks on top of a theme, the "Theme tweaks" setting read: a fill colour, a glow, an emblem, the
 * damage colour and (lot G2, picture themes) the light the glass throws. Immutable; the reference's E16
 * ({@code docs/research/ks_theme_reference.py}: {@code hex6}, {@code parse_tweaks}, {@code tweak}, {@code damage_of},
 * {@code chip_for}) ported line for line, plus the word {@code light=}.
 */
final class BarTweaks
{
	/** A glow taken away, and the theme's own glow. */
	static final int GLOW_OFF = -1;
	static final int THEME = -2;
	/** The emblems a tweak may put on the medallion, and the word for none. */
	static final String[] EMBLEMS = {"skull", "cross", "flame", "heart", "snow", "star"};
	static final String NO_EMBLEM = "none";
	/** The light a picture theme throws below its box: its default (the picture's own) and its largest value. */
	static final int LIGHT_DEFAULT = 100;
	static final int LIGHT_MAX = 150;
	/** Nothing set. */
	static final BarTweaks NONE = new BarTweaks(-1, THEME, null, -1, LIGHT_DEFAULT);
	/** The strength of a glow given to a theme that had none. */
	private static final int NEW_GLOW_STRENGTH = 80;
	private static final String HEX = "0123456789abcdef";

	/** The fill colour; -1 for the theme's. */
	final int fill;
	/** The glow colour, {@link #GLOW_OFF} or {@link #THEME}. */
	final int glow;
	/** The emblem: null for the theme's, {@link #NO_EMBLEM} or one of {@link #EMBLEMS}. */
	final String emblem;
	/** The damage colour (the chip, its unsure stripes and its trail); -1 for the damage colour. */
	final int damage;
	/** The light a picture theme throws below its box, 0..{@link #LIGHT_MAX}; {@link #LIGHT_DEFAULT} when not set. */
	final int light;

	private BarTweaks(int fill, int glow, String emblem, int damage, int light)
	{
		this.fill = fill;
		this.glow = glow;
		this.emblem = emblem;
		this.damage = damage;
		this.light = light;
	}

	/** Six hex digits (lower case) as a colour; -1 for anything else. */
	private static int hex6(String s)
	{
		if (s.length() != 6)
		{
			return -1;
		}
		int v = 0;
		for (int i = 0; i < s.length(); i++)
		{
			final int d = HEX.indexOf(s.charAt(i));
			if (d < 0)
			{
				return -1;
			}
			v = v * 16 + d;
		}
		return v;
	}

	/**
	 * The "Theme tweaks" text: words "fill=RRGGBB", "glow=off" or "glow=RRGGBB", "emblem=none" or "emblem=" and one of
	 * {@link #EMBLEMS}, "damage=RRGGBB", "light=N" (one to nine ASCII digits, clamped to 0..150), separated by blanks,
	 * in any order and any case; a word that is none of these is skipped; of two words for one part the later wins.
	 * Null reads as empty.
	 *
	 * <p>Blanks are the reference's seven ({@code words_of}); nothing else splits, and nothing is trimmed.
	 * <p>"light=" is the picture themes' word: the theme reference does not know it and skips it, as any word it does
	 * not know (the lead's decision 3 of lot G2).
	 */
	static BarTweaks parse(String text)
	{
		if (text == null)
		{
			return NONE;
		}
		int fill = -1;
		int glow = THEME;
		String emblem = null;
		int damage = -1;
		int light = LIGHT_DEFAULT;
		final String lower = text.toLowerCase(Locale.ROOT);
		final int n = lower.length();
		int from = 0;
		while (from < n)
		{
			if (isBlank(lower.charAt(from)))
			{
				from++;
				continue;
			}
			int to = from;
			while (to < n && !isBlank(lower.charAt(to)))
			{
				to++;
			}
			final String word = lower.substring(from, to);
			from = to;
			final int at = word.indexOf('=');
			if (at < 0)
			{
				continue;
			}
			final String key = word.substring(0, at);
			final String value = word.substring(at + 1);
			if (key.equals("fill"))
			{
				final int c = hex6(value);
				if (c >= 0)
				{
					fill = c;
				}
			}
			else if (key.equals("glow"))
			{
				if (value.equals("off"))
				{
					glow = GLOW_OFF;
				}
				else
				{
					final int c = hex6(value);
					if (c >= 0)
					{
						glow = c;
					}
				}
			}
			else if (key.equals("emblem"))
			{
				if (value.equals(NO_EMBLEM) || isEmblem(value))
				{
					emblem = value;
				}
			}
			else if (key.equals("damage"))
			{
				final int c = hex6(value);
				if (c >= 0)
				{
					damage = c;
				}
			}
			else if (key.equals("light"))
			{
				final int v = lightOf(value);
				if (v >= 0)
				{
					light = v;
				}
			}
		}
		return make(fill, glow, emblem, damage, light);
	}

	/** One to nine ASCII digits as a light clamped to 0..{@link #LIGHT_MAX}; -1 for anything else. */
	private static int lightOf(String s)
	{
		if (s.isEmpty() || s.length() > 9)
		{
			return -1;
		}
		int v = 0;
		for (int i = 0; i < s.length(); i++)
		{
			final char c = s.charAt(i);
			if (c < '0' || c > '9')
			{
				return -1;
			}
			v = v * 10 + (c - '0');
		}
		return Math.min(v, LIGHT_MAX);
	}

	/** The reference's BLANKS: a space, tab, line feed, carriage return, vertical tab, form feed or no-break space. */
	private static boolean isBlank(char c)
	{
		return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u000B' || c == '\f' || c == '\u00A0';
	}

	private static boolean isEmblem(String name)
	{
		for (String e : EMBLEMS)
		{
			if (e.equals(name))
			{
				return true;
			}
		}
		return false;
	}

	private static BarTweaks make(int fill, int glow, String emblem, int damage, int light)
	{
		return fill < 0 && glow == THEME && emblem == null && damage < 0 && light == LIGHT_DEFAULT ? NONE
			: new BarTweaks(fill, glow, emblem, damage, light);
	}

	/**
	 * The canonical text: the set parts only, in the order fill, glow, emblem, damage, light (only when not
	 * {@link #LIGHT_DEFAULT}), one blank between; empty for none.
	 */
	String format()
	{
		final StringBuilder b = new StringBuilder();
		if (fill >= 0)
		{
			b.append("fill=").append(hex(fill));
		}
		if (glow != THEME)
		{
			b.append(b.length() > 0 ? " " : "").append("glow=").append(glow == GLOW_OFF ? "off" : hex(glow));
		}
		if (emblem != null)
		{
			b.append(b.length() > 0 ? " " : "").append("emblem=").append(emblem);
		}
		if (damage >= 0)
		{
			b.append(b.length() > 0 ? " " : "").append("damage=").append(hex(damage));
		}
		if (light != LIGHT_DEFAULT)
		{
			b.append(b.length() > 0 ? " " : "").append("light=").append(light);
		}
		return b.toString();
	}

	private static String hex(int rgb)
	{
		return String.format(Locale.ROOT, "%06X", rgb & 0xFFFFFF);
	}

	/** A copy with another fill: a colour, or -1 for the theme's. */
	BarTweaks withFill(int rgb)
	{
		return make(rgb, glow, emblem, damage, light);
	}

	/** A copy with another glow: a colour, {@link #GLOW_OFF} or {@link #THEME}. */
	BarTweaks withGlow(int rgb)
	{
		return make(fill, rgb, emblem, damage, light);
	}

	/** A copy with another emblem: a name, {@link #NO_EMBLEM}, or null for the theme's. */
	BarTweaks withEmblem(String name)
	{
		return make(fill, glow, name, damage, light);
	}

	/** A copy with another damage colour: a colour, or -1 for the damage colour. */
	BarTweaks withDamage(int rgb)
	{
		return make(fill, glow, emblem, rgb, light);
	}

	/** A copy with another light, clamped to 0..{@link #LIGHT_MAX}. */
	BarTweaks withLight(int value)
	{
		return make(fill, glow, emblem, damage, Math.max(0, Math.min(LIGHT_MAX, value)));
	}

	/** The colour handed to a skin as its chip colour: the damage colour when set, else the damage colour. */
	int chip(int damageRgb)
	{
		return damage >= 0 ? damage : damageRgb;
	}

	/**
	 * The theme with these tweaks. A fill colour becomes its five-tone ramp (a second ramp goes). Glow off takes the
	 * glow away (the bar then has its shadow); a colour gives a glow at the theme's own strength, or 80 for a theme that
	 * had none. Emblem "none" takes the medallion away; a name puts that emblem on the theme's medallion, and gives a
	 * theme without one a medallion: its ring the theme's metal, else its splate, else its plate; its disc the trough's
	 * base; its emblem in the mark colour. A damage colour becomes the chip's own ramp, over any the theme has (the
	 * reference's {@code chip_for}). The Game theme, and any theme with nothing set but the light (which is not part of
	 * the theme), is returned itself.
	 */
	BarTheme apply(BarTheme theme)
	{
		if (theme.plain || fill < 0 && glow == THEME && emblem == null && damage < 0)
		{
			return theme;
		}
		final BarTheme.Spec t = theme.spec();
		if (fill >= 0)
		{
			t.fill = BarArt.rampFrom(fill);
			t.fill2 = null;
		}
		if (glow != THEME)
		{
			if (glow == GLOW_OFF)
			{
				t.glow = -1;
				t.glowS = 0;
			}
			else
			{
				t.glow = glow;
				t.glowS = theme.glow >= 0 ? theme.glowS : NEW_GLOW_STRENGTH;
			}
		}
		if (emblem != null)
		{
			if (emblem.equals(NO_EMBLEM))
			{
				t.medalArt = null;
				t.medalRing = null;
				t.medalDisc = -1;
				t.medalIcon = -1;
				t.medalLights = false;
			}
			else if (theme.medalArt != null)
			{
				t.medalArt = emblem;
			}
			else
			{
				t.medalArt = emblem;
				t.medalRing = theme.metal != null ? theme.metal : theme.splate != null ? theme.splate : theme.plate;
				t.medalDisc = theme.trough[0];
				t.medalIcon = theme.mark;
				t.medalLights = false;
			}
		}
		if (damage >= 0)
		{
			t.chip = BarArt.rampFrom(damage);
		}
		return new BarTheme(t);
	}

	/**
	 * The tweaked theme an overlay draws with, made again only when the base theme is another object or the text is
	 * not equal to the kept one; nothing is allocated when neither changed. The parsed tweaks are kept with it, for the
	 * chip's colour. One per overlay: each lives on its own thread.
	 */
	static final class Kept
	{
		private BarTheme base;
		private String text;
		private BarTheme made;
		private BarTweaks tweaks = NONE;

		BarTheme of(BarTheme base, String text)
		{
			if (made == null || base != this.base || !Objects.equals(text, this.text))
			{
				this.base = base;
				this.text = text;
				tweaks = parse(text);
				made = tweaks.apply(base);
			}
			return made;
		}

		/** The chip's colour for the tweaks last read: their damage colour, else {@code damageRgb}. Allocates nothing. */
		int chip(int damageRgb)
		{
			return tweaks.chip(damageRgb);
		}

		/** The light of the tweaks last read (0..150, 100 when not set). Allocates nothing. */
		int light()
		{
			return tweaks.light;
		}
	}
}
