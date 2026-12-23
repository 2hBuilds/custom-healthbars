package com.customhealthbars;

/**
 * The Game theme and the ten themes of design kit 2, value for value from {@code docs/design/golden/index.json}'s
 * {@code themes} (the reference's list).
 *
 * <p>Choice: Game's fill is five stops of the game's green and its trough two of the game's red; only {@code fill[2]}
 * and {@code trough[0]} are drawn.
 */
final class BarThemes
{
	static final BarTheme GAME = game();
	static final BarTheme RUNESTONE = runestone();
	static final BarTheme GILDED = gilded();
	static final BarTheme DRAGON = dragon();
	static final BarTheme CROSSHAIR = killShot();
	static final BarTheme CANDY_PINK = candyPink();
	static final BarTheme FROST = frost();
	static final BarTheme GRIM_IRON = grimIron();
	static final BarTheme NEON_SYNTH = neonSynth();
	static final BarTheme ROYAL = royal();
	static final BarTheme MINIMAL = minimal();
	/** Lot G1: the first picture theme, the stained glass "Dawn to dusk" (the top boss bar only, for now). */
	static final BarTheme STAINED_GLASS = stainedGlass();
	/** Lot S1: the second picture theme, the Starry sky "starry1" (the top boss bar only, still until lot S2). */
	static final BarTheme STARRY_SKY = starrySky();
	/** Lot I1: the third picture theme, the Inferno "inferno1". */
	static final BarTheme INFERNO = inferno();

	private BarThemes()
	{
	}

	private static BarTheme game()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Game";
		s.blurb = "The game's own bar with the damage on its way added.";
		s.index = -1;
		s.sil = "rect";
		s.grow = 0;
		s.bevel = 0;
		s.trough = new int[]{0xFF0000, 0xFF0000};
		s.fill = new int[]{0x00FF00, 0x00FF00, 0x00FF00, 0x00FF00, 0x00FF00};
		s.lead = 0;
		s.sb = 0;
		s.sbl = 0;
		s.plain = true;
		return new BarTheme(s);
	}

	private static BarTheme runestone()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Runestone";
		s.blurb = "Carved stone with bronze studs. Sits in the game's own world.";
		s.sil = "rect";
		s.bevel = 2;
		s.speckle = 6;
		s.plate = new int[]{0x6E6557, 0x4A4339, 0x978C7A, 0x2A251F, 0x120F0B};
		s.studs = new int[]{0xF0C078, 0xB27A34, 0x5E3A14};
		s.trough = new int[]{0x1A1612, 0x080604};
		s.fill = new int[]{0xC8F79A, 0x66D63E, 0x2FA51F, 0x1E7A16, 0x124A0E};
		s.nameColour = 0xFF981F;
		s.mark = 0xFFE9A8;
		s.sline = 0x120F0B;
		s.sbl = 2;
		s.splate = new int[]{0x857B6A, 0x5A5246, 0xA89D8A, 0x332D26, 0x120F0B};
		s.scells = 4;
		return new BarTheme(s);
	}

	private static BarTheme gilded()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Gilded";
		s.blurb = "Black lacquer, gold trim, ruby cells, gem finials and a crest.";
		s.index = 1;
		s.sil = "rect";
		s.plate = new int[]{0x1E1C26, 0x0E0D12, 0x3C3848, 0x050507, 0x000000};
		s.trim = new int[]{0xFFE9A0, 0xD9A520, 0x8A5A0C};
		s.metal = new int[]{0xFFE38A, 0xB07A12, 0xFFF6C8, 0x6E4608, 0x2A1A02};
		s.finial = "diamond";
		s.crest = true;
		s.gem = new int[]{0xFF8A8A, 0xB01020, 0xFFD0D0, 0x5A0810, 0x2A0206};
		s.trough = new int[]{0x1C0608, 0x090203};
		s.fill = new int[]{0xFFA08E, 0xF0483A, 0xC81E22, 0x8E1218, 0x580A10};
		s.cells = 10;
		s.div = new int[]{0xC8921C, 0x5E3C06};
		s.nameColour = 0xFFD766;
		s.nameCentred = true;
		s.ssil = "point";
		s.sline = 0xE8B838;
		s.sbl = 2;
		s.splate = new int[]{0xFFE38A, 0xB07A12, 0xFFF6C8, 0x6E4608, 0x2A1A02};
		s.scells = 4;
		return new BarTheme(s);
	}

	private static BarTheme dragon()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Dragon";
		s.blurb = "Red metal with pointed ends, a flame medallion, a molten fill.";
		s.index = 2;
		s.sil = "point";
		s.ext = 15;
		s.bevel = 2;
		s.speckle = 4;
		s.plate = new int[]{0x8A1812, 0x420907, 0xD2402E, 0x1E0403, 0x0A0101};
		s.medalArt = "flame";
		s.medalRing = new int[]{0xFFE38A, 0xB07A12, 0xFFF6C8, 0x6E4608, 0x2A1A02};
		s.medalDisc = 0x1C0504;
		s.medalIcon = 0xFFA63A;
		s.trough = new int[]{0x160303, 0x060101};
		s.fill = new int[]{0xFFE9A0, 0xFFA234, 0xF04E1A, 0xB8200E, 0x6A0E08};
		s.tex = "molten";
		s.nameColour = 0xFFD08A;
		s.glow = 0xFF5A1E;
		s.glowS = 45;
		s.mark = 0xFFF2C0;
		s.sline = 0x2A0605;
		s.sbl = 2;
		s.splate = new int[]{0xB82A1C, 0x5E0E0A, 0xF0604A, 0x2A0605, 0x0A0101};
		return new BarTheme(s);
	}

	private static BarTheme killShot()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Crosshair";
		s.blurb = "The plugin's own: navy steel, slanted, a crosshair that lights on a kill shot.";
		s.index = 3;
		s.sil = "slant";
		s.plate = new int[]{0x1A2740, 0x0A1020, 0x3A5686, 0x04070E, 0x02040A};
		s.trim = new int[]{0x9CC4FF, 0x2F6BFF, 0x1438A0};
		s.medalArt = "cross";
		s.medalRing = new int[]{0xC4D0E4, 0x55688A, 0xF2F7FF, 0x26344E, 0x05080F};
		s.medalDisc = 0x060B16;
		s.medalIcon = 0x7FB2FF;
		s.medalLights = true;
		s.trough = new int[]{0x070C16, 0x020408};
		s.fill = new int[]{0xDCFFEC, 0x6CF0A8, 0x22C777, 0x128A52, 0x0A5A36};
		s.nameColour = 0xE8F0FF;
		s.sline = 0x0B1426;
		s.sbl = 2;
		s.splate = new int[]{0x3A5686, 0x16223A, 0x7FA0D8, 0x070C16, 0x02040A};
		s.strim = new int[]{0x9CC4FF, 0x2F6BFF, 0x1438A0};
		return new BarTheme(s);
	}

	private static BarTheme candyPink()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Candy Pink";
		s.blurb = "Glossy pink in a thick plum outline, a heart badge, a pink glow.";
		s.index = 4;
		s.sil = "round";
		s.grow = 3;
		s.plate = new int[]{0x641450, 0x2E0626, 0xA83C8E, 0x16020F, 0x12020E};
		s.trim = new int[]{0xFFE0F6, 0xFF78DC, 0xB8329A};
		s.trimIn = 1;
		s.medalArt = "heart";
		s.medalRing = new int[]{0xFFD0F2, 0xE0409F, 0xFFFFFF, 0x8A1A66, 0x2A0420};
		s.medalDisc = 0x3A0830;
		s.medalIcon = 0xFF6AC8;
		s.trough = new int[]{0x2C0A24, 0x120410};
		s.fill = new int[]{0xFFF0FA, 0xFFA6E0, 0xFF4FBE, 0xD82898, 0x8A1466};
		s.tex = "candy";
		s.gloss = true;
		s.chip = new int[]{0xE6F4FF, 0x9CD0FF, 0x468CFF, 0x2460D8, 0x123A96};
		s.nameColour = 0xFFFFFF;
		s.nameShadow = 0x7A1466;
		s.glow = 0xFF50CD;
		s.glowS = 95;
		s.sline = 0xFF8ADF;
		s.sbl = 2;
		s.splate = new int[]{0xA83C8E, 0x4A0C3C, 0xFFB0EC, 0x2A0420, 0x12020E};
		return new BarTheme(s);
	}

	private static BarTheme frost()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Frost";
		s.blurb = "Cut silver with engraved lettering, a snowflake, a crystal fill.";
		s.index = 5;
		s.sil = "chamfer";
		s.grow = 3;
		s.bevel = 2;
		s.plate = new int[]{0xE2ECF5, 0x93AAC0, 0xFFFFFF, 0x56697F, 0x182330};
		s.medalArt = "snow";
		s.medalRing = new int[]{0xF4FAFF, 0x8FA6BC, 0xFFFFFF, 0x4A5C72, 0x182330};
		s.medalDisc = 0x0C1A2A;
		s.medalIcon = 0xBFEFFF;
		s.trough = new int[]{0x0C1A2A, 0x04090F};
		s.lip = new int[]{0x56697F, 0xFFFFFF};
		s.fill = new int[]{0xFFFFFF, 0xC4F0FF, 0x5CC8F0, 0x2A8EC8, 0x165A8E};
		s.tex = "crystal";
		s.chip = new int[]{0xEDE0FF, 0xB896FF, 0x7A4FE8, 0x4A28B0, 0x2A1470};
		s.nameColour = 0x16222E;
		s.nameShadow = 0xFFFFFF;
		s.sline = 0xEAF4FF;
		s.sbl = 2;
		s.splate = new int[]{0xE2ECF5, 0x93AAC0, 0xFFFFFF, 0x56697F, 0x182330};
		return new BarTheme(s);
	}

	private static BarTheme grimIron()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Grim Iron";
		s.blurb = "Riveted iron with spikes, a skull, veined blood.";
		s.index = 6;
		s.sil = "rect";
		s.bevel = 2;
		s.speckle = 5;
		s.plate = new int[]{0x5A5C63, 0x2C2D32, 0x8A8D96, 0x121316, 0x050506};
		s.metal = new int[]{0x5A5C63, 0x2C2D32, 0x8A8D96, 0x121316, 0x050506};
		s.finial = "spikes";
		s.studs = new int[]{0xA8ABB4, 0x5A5C63, 0x121316};
		s.rivets = true;
		s.medalArt = "skull";
		s.medalRing = new int[]{0x5A5C63, 0x2C2D32, 0x8A8D96, 0x121316, 0x050506};
		s.medalDisc = 0x0A0A0C;
		s.medalIcon = 0xEDE5CC;
		s.trough = new int[]{0x100405, 0x040102};
		s.fill = new int[]{0xF58474, 0xCC2A20, 0x8E1212, 0x5E0A0C, 0x340507};
		s.tex = "veins";
		s.nameColour = 0xEDE5CC;
		s.mark = 0xEDE5CC;
		s.sline = 0x08080A;
		s.sbl = 2;
		s.splate = new int[]{0x5A5C63, 0x2C2D32, 0x8A8D96, 0x121316, 0x050506};
		return new BarTheme(s);
	}

	private static BarTheme neonSynth()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Neon Synth";
		s.blurb = "A dark slab with neon lines, slanted, pink into violet, scan lines.";
		s.index = 7;
		s.sil = "slant";
		s.ext = 11;
		s.bevel = 0;
		s.plate = new int[]{0x180B2E, 0x0A0416, 0x180B2E, 0x0A0416, 0x04020A};
		s.trim = new int[]{0xFFB0F4, 0xFF4FD8, 0x9A28E0};
		s.trimIn = 1;
		s.trough = new int[]{0x0C0518, 0x04020A};
		s.lip = new int[]{0x04020A, 0x3A1C6A};
		s.fill = new int[]{0xFFDCF8, 0xFF86E4, 0xFF3CC8, 0xC81EA0, 0x780E64};
		s.fill2 = new int[]{0xE6D8FF, 0xB694FF, 0x8C46FF, 0x5A1EC8, 0x300E78};
		s.tex = "scan";
		s.cells = 16;
		s.chip = new int[]{0xE6FFFF, 0x96F6FF, 0x3CE6FF, 0x12A8D0, 0x0A688A};
		s.nameColour = 0x8CF4FF;
		s.numberRight = true;
		s.numberColour = 0xFFB0F4;
		s.glow = 0xC040FF;
		s.glowS = 90;
		s.sline = 0xFF4FD8;
		return new BarTheme(s);
	}

	private static BarTheme royal()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Royal";
		s.blurb = "Sapphire enamel with gold trim, a star, pointed ends, a silver-white fill.";
		s.index = 8;
		s.sil = "point";
		s.ext = 13;
		s.plate = new int[]{0x2242A0, 0x0E1E52, 0x5278E6, 0x060E2A, 0x030716};
		s.trim = new int[]{0xFFE9A0, 0xD9A520, 0x8A5A0C};
		s.medalArt = "star";
		s.medalRing = new int[]{0xFFE38A, 0xB07A12, 0xFFF6C8, 0x6E4608, 0x2A1A02};
		s.medalDisc = 0x0A1640;
		s.medalIcon = 0xFFE38A;
		s.trough = new int[]{0x081030, 0x030716};
		s.fill = new int[]{0xFFFFFF, 0xF0F4FF, 0xC6D0F0, 0x909ECC, 0x5E6CA0};
		s.tex = "dots";
		s.nameColour = 0xFFE38A;
		s.mark = 0xFFE38A;
		s.sline = 0xF2D478;
		s.sbl = 2;
		s.splate = new int[]{0xFFE38A, 0xB07A12, 0xFFF6C8, 0x6E4608, 0x2A1A02};
		return new BarTheme(s);
	}

	private static BarTheme minimal()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Minimal";
		s.blurb = "No frame at all: white cells on a dark strip, the number beside the name.";
		s.index = 9;
		s.sil = "rect";
		s.grow = 0;
		s.bevel = 0;
		s.plate = new int[]{0x16181D, 0x101216, 0x16181D, 0x101216, 0x0A0B0E};
		s.trough = new int[]{0x24272F, 0x24272F};
		s.lip = new int[]{0x101216, 0x101216};
		s.fill = new int[]{0xFFFFFF, 0xF6F8FC, 0xE8ECF4, 0xD2D8E4, 0xBAC2D2};
		s.cells = 20;
		s.nameColour = 0xC8CED8;
		s.numberRight = true;
		s.mark = 0xFF5A5A;
		s.lead = 0;
		s.sb = 0;
		s.sbl = 0;
		s.scells = 4;
		return new BarTheme(s);
	}

	/**
	 * The stained glass "Dawn to dusk": a picture theme ({@code picture} "dawn1", drawn by {@link EngineBar} from the glass
	 * theme), so only its lettering and line colours, its trough (for an emblem tweak's disc) and its index are
	 * read; the name in a pale gold on the art's dark name plate, the number white at the plate's right end.
	 */
	private static BarTheme stainedGlass()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Stained glass";
		s.blurb = "Dawn to dusk in leaded glass: lit to the edge of the health, cracked where the damage is on its way.";
		s.index = 10;
		s.sil = "rect";
		s.trough = new int[]{0x181818, 0x080808};
		s.fill = new int[]{0xF2E7C4, 0xE8C37A, 0xC9933F, 0x8E6224, 0x553812};
		s.nameColour = 0xF2D9A0;
		s.numberRight = true;
		s.nameSmall = true;
		s.mark = 0xFFE9A8;
		s.lead = 0;
		s.picture = "dawn1";
		return new BarTheme(s);
	}

	/**
	 * The Starry sky: a picture theme ({@code picture} "starry1", drawn by {@link EngineBar} from the starry theme), so
	 * only its lettering and line colours, its trough and its index are read; the colours are the monster bars' (the
	 * reference's small colours: surface, deep, navy, teal, star; the line in the gate's pale cyan).
	 */
	private static BarTheme starrySky()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Starry sky";
		s.blurb = "A night sky in a glass tube: stars and aurora lit to the edge of the health, dark where it is lost.";
		s.index = 11;
		s.sil = "rect";
		s.trough = new int[]{0x0D0F12, 0x050607};
		s.fill = new int[]{0x68C4DE, 0x2E80D6, 0x1A46A0, 0x28AABE, 0xE1FFF8};
		s.nameColour = 0xE1FFF8;
		s.numberRight = true;
		s.nameSmall = true;
		s.ownDamage = true;
		s.mark = 0xC8FFFA;
		s.lead = 0;
		s.picture = "starry1";
		return new BarTheme(s);
	}

	/**
	 * The Inferno: a picture theme ({@code picture} "inferno1", drawn by {@link EngineBar} from the inferno theme); the
	 * fill is ramp.png's bytes at grey 255, 192, 128 and 64 and the burn line (254, 158, 56); the name in the ramp's 255.
	 */
	private static BarTheme inferno()
	{
		final BarTheme.Spec s = new BarTheme.Spec();
		s.name = "Inferno";
		s.blurb = "A log fire along the health: it burns to the edge, the lost length falls to ash.";
		s.index = 12;
		s.sil = "rect";
		s.trough = new int[]{0x0E0A08, 0x060504};
		s.fill = new int[]{0xFEB247, 0xEF731D, 0xB84011, 0x651C06, 0xFE9E38};
		s.nameColour = 0xFEB247;
		s.numberRight = true;
		s.mark = 0xFFD9A0;
		s.lead = 0;
		s.picture = "inferno1";
		return new BarTheme(s);
	}
}
