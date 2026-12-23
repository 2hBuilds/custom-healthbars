package com.customhealthbars;

import java.util.Arrays;
import java.util.Objects;

/**
 * One health bar theme as immutable data, value for value the reference's theme
 * ({@code docs/research/ks_theme_reference.py}, {@code docs/design/golden/index.json}): colours as {@code 0xRRGGBB},
 * -1 where a colour is absent, null where an array or a string is absent, the reference's defaults stored resolved.
 * The fields only the top boss bar uses are data for lot T2. Built from a {@link Spec}; the arrays are copied in, and
 * the package never writes to them.
 *
 * <p>Choice: the arrays are package-private final fields read in place (an accessor that copied them would allocate
 * in every skin build, and one with no caller in the plugin is not allowed).
 */
final class BarTheme
{
	/** The theme's name (the reference's {@code key}). */
	final String name;
	final String blurb;
	/** The reference's place in its list; the Game theme's is -1. */
	final int index;
	/** The silhouette of the top bar: rect, point, slant, chamfer or round. */
	final String sil;
	final int grow;
	final int ext;
	final int cut;
	final int rad;
	final int bevel;
	final int speckle;
	/** Top, bottom, light, dark, outline. */
	final int[] plate;
	final int[] trim;
	final int trimIn;
	final int[] metal;
	final String finial;
	final boolean crest;
	final int[] gem;
	final int[] studs;
	final boolean rivets;
	/** The medallion's emblem name; null for no medallion. */
	final String medalArt;
	final int[] medalRing;
	final int medalDisc;
	final int medalIcon;
	/** The emblem turns {@link BarArt#KILL_GLOW} on a kill shot. */
	final boolean medalLights;
	/** The empty part and its top row's shadow. */
	final int[] trough;
	final int[] lip;
	/** The fill's five stops: highlight, light, base, deep, shade. */
	final int[] fill;
	/** A second fill the first runs into from left to right; null for none. */
	final int[] fill2;
	/** The fill's texture: molten, veins, crystal, scan, candy, dots; null for none. */
	final String tex;
	final boolean gloss;
	final int cells;
	final int[] div;
	/** The theme's own chip ramp; null for the damage colour's. */
	final int[] chip;
	final int nameColour;
	final int nameShadow;
	final boolean nameCentred;
	final boolean numberRight;
	/**
	 * A picture theme's name is in the number's small font, so both stand on one line: for art whose name strip is too
	 * low for the bold font's letters.
	 */
	final boolean nameSmall;
	/** A picture theme whose damage piece and kill shot are painted: the damage colour setting changes nothing on it. */
	final boolean ownDamage;
	final int numberColour;
	/** The glow's colour; -1 for a soft shadow instead. */
	final int glow;
	final int glowS;
	/** The theme's accent colour: the emblem's icon takes it. */
	final int mark;
	/** The lit leading edge's strength per 10000; 0 for none. */
	final int lead;
	/** The silhouette over a monster; null for {@link #sil}. */
	final String ssil;
	/** The one-pixel frame's colour over a monster; -1 for none. */
	final int sline;
	/** The frame's width over a monster at Game size, and at Medium and Large. */
	final int sb;
	final int sbl;
	final int[] splate;
	final int[] strim;
	final int scells;
	/** The game's own bar: no frame, two flat colours, no growth. */
	final boolean plain;
	/**
	 * A picture theme's art (the resource folder's name, e.g. "dawn1"), drawn by its {@link PictureBar} instead of the skin;
	 * null for a drawn theme. A picture theme's fill, glow and emblem are not drawn; its damage colour is.
	 */
	final String picture;

	/** The mutable data a theme is built from; the defaults are the reference's. */
	static final class Spec
	{
		String name;
		String blurb;
		int index;
		String sil;
		int grow = 2;
		int ext = 12;
		int cut = 5;
		int rad = 8;
		int bevel = 1;
		int speckle;
		int[] plate;
		int[] trim;
		int trimIn = 2;
		int[] metal;
		String finial;
		boolean crest;
		int[] gem;
		int[] studs;
		boolean rivets;
		String medalArt;
		int[] medalRing;
		int medalDisc = -1;
		int medalIcon = -1;
		boolean medalLights;
		int[] trough;
		int[] lip;
		int[] fill;
		int[] fill2;
		String tex;
		boolean gloss;
		int cells;
		int[] div;
		int[] chip;
		int nameColour = -1;
		int nameShadow;
		boolean nameCentred;
		boolean numberRight;
		boolean nameSmall;
		boolean ownDamage;
		int numberColour = 0xFFFFFF;
		int glow = -1;
		int glowS;
		int mark = 0xFFFFFF;
		int lead = 7500;
		String ssil;
		int sline = -1;
		int sb = 1;
		int sbl = 1;
		int[] splate;
		int[] strim;
		int scells;
		boolean plain;
		String picture;
	}

	BarTheme(Spec s)
	{
		name = s.name;
		blurb = s.blurb;
		index = s.index;
		sil = s.sil;
		grow = s.grow;
		ext = s.ext;
		cut = s.cut;
		rad = s.rad;
		bevel = s.bevel;
		speckle = s.speckle;
		plate = copy(s.plate);
		trim = copy(s.trim);
		trimIn = s.trimIn;
		metal = copy(s.metal);
		finial = s.finial;
		crest = s.crest;
		gem = copy(s.gem);
		studs = copy(s.studs);
		rivets = s.rivets;
		medalArt = s.medalArt;
		medalRing = copy(s.medalRing);
		medalDisc = s.medalDisc;
		medalIcon = s.medalIcon;
		medalLights = s.medalLights;
		trough = copy(s.trough);
		lip = copy(s.lip);
		fill = copy(s.fill);
		fill2 = copy(s.fill2);
		tex = s.tex;
		gloss = s.gloss;
		cells = s.cells;
		div = copy(s.div);
		chip = copy(s.chip);
		nameColour = s.nameColour;
		nameShadow = s.nameShadow;
		nameCentred = s.nameCentred;
		numberRight = s.numberRight;
		nameSmall = s.nameSmall;
		ownDamage = s.ownDamage;
		numberColour = s.numberColour;
		glow = s.glow;
		glowS = s.glowS;
		mark = s.mark;
		lead = s.lead;
		ssil = s.ssil;
		sline = s.sline;
		sb = s.sb;
		sbl = s.sbl;
		splate = copy(s.splate);
		strim = copy(s.strim);
		scells = s.scells;
		plain = s.plain;
		picture = s.picture;
	}

	/** A {@link Spec} holding a copy of every field, for a theme made from this one ({@link BarTweaks#apply}). */
	Spec spec()
	{
		final Spec s = new Spec();
		s.name = name;
		s.blurb = blurb;
		s.index = index;
		s.sil = sil;
		s.grow = grow;
		s.ext = ext;
		s.cut = cut;
		s.rad = rad;
		s.bevel = bevel;
		s.speckle = speckle;
		s.plate = copy(plate);
		s.trim = copy(trim);
		s.trimIn = trimIn;
		s.metal = copy(metal);
		s.finial = finial;
		s.crest = crest;
		s.gem = copy(gem);
		s.studs = copy(studs);
		s.rivets = rivets;
		s.medalArt = medalArt;
		s.medalRing = copy(medalRing);
		s.medalDisc = medalDisc;
		s.medalIcon = medalIcon;
		s.medalLights = medalLights;
		s.trough = copy(trough);
		s.lip = copy(lip);
		s.fill = copy(fill);
		s.fill2 = copy(fill2);
		s.tex = tex;
		s.gloss = gloss;
		s.cells = cells;
		s.div = copy(div);
		s.chip = copy(chip);
		s.nameColour = nameColour;
		s.nameShadow = nameShadow;
		s.nameCentred = nameCentred;
		s.numberRight = numberRight;
		s.nameSmall = nameSmall;
		s.ownDamage = ownDamage;
		s.numberColour = numberColour;
		s.glow = glow;
		s.glowS = glowS;
		s.mark = mark;
		s.lead = lead;
		s.ssil = ssil;
		s.sline = sline;
		s.sb = sb;
		s.sbl = sbl;
		s.splate = copy(splate);
		s.strim = copy(strim);
		s.scells = scells;
		s.plain = plain;
		s.picture = picture;
		return s;
	}

	private static int[] copy(int[] a)
	{
		return a == null ? null : a.clone();
	}

	@Override
	public boolean equals(Object o)
	{
		if (this == o)
		{
			return true;
		}
		if (!(o instanceof BarTheme))
		{
			return false;
		}
		final BarTheme t = (BarTheme) o;
		return Objects.equals(name, t.name) && Objects.equals(blurb, t.blurb) && index == t.index
			&& Objects.equals(sil, t.sil) && grow == t.grow && ext == t.ext && cut == t.cut && rad == t.rad
			&& bevel == t.bevel && speckle == t.speckle && Arrays.equals(plate, t.plate) && Arrays.equals(trim, t.trim)
			&& trimIn == t.trimIn && Arrays.equals(metal, t.metal) && Objects.equals(finial, t.finial)
			&& crest == t.crest && Arrays.equals(gem, t.gem) && Arrays.equals(studs, t.studs) && rivets == t.rivets
			&& Objects.equals(medalArt, t.medalArt) && Arrays.equals(medalRing, t.medalRing)
			&& medalDisc == t.medalDisc && medalIcon == t.medalIcon && medalLights == t.medalLights
			&& Arrays.equals(trough, t.trough) && Arrays.equals(lip, t.lip) && Arrays.equals(fill, t.fill)
			&& Arrays.equals(fill2, t.fill2) && Objects.equals(tex, t.tex) && gloss == t.gloss && cells == t.cells
			&& Arrays.equals(div, t.div) && Arrays.equals(chip, t.chip) && nameColour == t.nameColour
			&& nameShadow == t.nameShadow && nameCentred == t.nameCentred && numberRight == t.numberRight
			&& nameSmall == t.nameSmall && ownDamage == t.ownDamage
			&& numberColour == t.numberColour && glow == t.glow && glowS == t.glowS && mark == t.mark
			&& lead == t.lead && Objects.equals(ssil, t.ssil) && sline == t.sline && sb == t.sb && sbl == t.sbl
			&& Arrays.equals(splate, t.splate) && Arrays.equals(strim, t.strim) && scells == t.scells
			&& plain == t.plain && Objects.equals(picture, t.picture);
	}

	@Override
	public int hashCode()
	{
		int h = Objects.hash(name, blurb, index, sil, grow, ext, cut, rad, bevel, speckle, trimIn, finial, crest, rivets,
			medalArt, medalDisc, medalIcon, medalLights, tex, gloss, cells, nameColour, nameShadow, nameCentred,
			nameSmall, ownDamage, numberRight, numberColour, glow, glowS, mark, lead, ssil, sline, sb, sbl, scells, plain, picture);
		for (int[] a : new int[][]{plate, trim, metal, gem, studs, medalRing, trough, lip, fill, fill2, div, chip,
			splate, strim})
		{
			h = 31 * h + Arrays.hashCode(a);
		}
		return h;
	}
}
