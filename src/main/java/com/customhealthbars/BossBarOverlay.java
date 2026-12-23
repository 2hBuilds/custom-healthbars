package com.customhealthbars;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.function.LongSupplier;
import javax.inject.Inject;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Custom Healthbars on the game's top boss bar, drawn after interface 303 (so after the bar's own text), in the boss bar's look
 * ({@link #look}). In a theme other than Game the theme's plaque covers the bar's box: the frame, the boss's name, the
 * fill with the game's exact HP, the damage on its way, the unsure part, the trail and the kill shot from the tracker
 * when the plugin is active and the bar's monster is tracked, and the HP number. With the Game theme only the strip is drawn over the game's bar while it
 * has something to say, and the game's own text is put back on top. A picture theme draws its picture
 * ({@link PictureBar}) on a box 42 high of any inner width from 60 to 1200 (composed at that width), and the Game look
 * on any other box or when its theme is refused (with one debug line saying why): moving at art time (at most 25
 * pictures a second, the chip, the hit's fade, the kill breathing, the Light tweak), still with "Reduce motion". Nothing is drawn unless
 * {@link BossHud#shows} and {@link BossHud#ours}. Per frame nothing is allocated but RuneLite's own two Points of
 * {@code getCanvasLocation}: the values, the skin, the texts and their widths are made when something changes.
 *
 * <p>Choice: an empty name counts as no name.
 * <p>Choice: the game's text copied back on the Game theme is drawn with the graphics' own composite, not faded.
 * <p>Choice: the debug line's "theme changed" compares the theme by identity (the choices hold one object each).
 */
class BossBarOverlay extends Overlay
{
	private static final Logger log = LoggerFactory.getLogger(BossBarOverlay.class);
	/** The game's own colours on the top bar: health, empty and its own trail. */
	private static final int GAME_HEALTH = 0x00C800;
	private static final int GAME_EMPTY = 0xC80000;
	private static final int GAME_TRAIL = 0x009000;
	/** The smallest box (the game's is 330, or 200 in a small window) and strip that are drawn on. */
	private static final int MIN_BOX = 150;
	private static final int MIN_STRIP = 20;
	/** A pause in the shows longer than this starts a fresh motion. */
	private static final long FRESH_AFTER_MS = 1000L;
	/**
	 * Why the boss bar's picture is not drawn, by reason code ({@link BossHud#blocked}, {@link #whyNot}); the sizes are
	 * the box's width and height, the inner width D and the fitted range.
	 */
	private static final String[] WHY = {
		"drawn",
		"the Health bar switch is off",
		"Custom Healthbars is off on this world",
		"the game's compact boss bar is on",
		"the game's percentage text is on",
		"the game's threshold marks are on",
		"the game's second bar is shown",
		"the game's inner bar is hidden",
		"the picture's art did not load (or is switched off for a test)",
		"the box is %1$d x %2$d, not 42 high",
		"the box is %1$d wide: the picture's width %3$d is outside %4$d..%5$d",
		"the box's top is at y %2$d: the picture's rise needs it at y %6$d or lower",
	};
	/** A reason no code has: the next reason is noted (and logged) whatever it is. */
	private static final int NOT_NOTED = Integer.MIN_VALUE;
	/** What the debug line "boss bar: box" says of the picture. */
	private static final String FITTED = "fitted";
	private static final String NATIVE = "native";
	/** A box's width less its fitted width at the native size (330 and 320), for the log with no bar. */
	private static final int FIT_INSET = 10;
	/** The inner widths a picture is drawn at; outside them the Game look. */
	private static final int FIT_MIN = 60;
	private static final int FIT_MAX = 1200;
	private static final String NO_PICTURE = "no picture";

	private final Client client;
	private final CustomHealthbarsPlugin plugin;
	private final CustomHealthbarsConfig config;
	private final BossHud hud = new BossHud();
	/** The chosen theme with the player's tweaks, made again only when either changed. */
	private final BarTweaks.Kept kept = new BarTweaks.Kept();

	/** This frame's numbers of the bar, the kept skin, motion and values. */
	final BarFrame frame = new BarFrame();
	BarSkin skin;
	BarMotion motion = new BarMotion();
	BarValues values;
	private int keptMax;
	private int keptHp;
	private int keptSure;
	private int keptUnsure;
	private boolean keptKill;
	/** The last show's boss and time: a new boss, or the bar back after a pause, starts a fresh motion. */
	private int shownNpcId;
	private long shownAt;
	private boolean shownBefore;

	/** The kept texts and their widths. */
	private String number;
	private BarValues numberValues;
	private BarNumber numberMode;
	private Font numberFont;
	private int numberWidth;
	private String nameMeasured;
	private int nameWidth;

	/** The name widget's text last cleaned. */
	private String rawName;

	/**
	 * Lot S1: the chosen picture's bar ({@link #bar(String)}: made for the picture chosen only; null before or when its
	 * theme is refused); the test hook that takes the art as absent.
	 */
	PictureBar bar;
	/** {@link Engine#stretch} as {@link #bar} was made. */
	private boolean barStretch;
	boolean artAbsent;
	/** The frames' clock in milliseconds (a test hook: tests pass exact times through {@link #show}). */
	LongSupplier clock = () -> System.nanoTime() / 1_000_000L;
	/**
	 * The glass's view of the motion: the motion object it last saw (another one is a fresh motion), the landing it
	 * last saw, and the previous glass frame's health, kill, chip and unsure (a landed hit's "before"; -1 for none).
	 */
	private BarMotion glassMotion;
	private long seenLanded = EngineMath.NEVER;
	private int lastHealth = -1;
	private boolean lastKill;
	private int lastChip;
	private int lastUnsure;
	private Color glassNameFace;
	private Color glassNumberFace;
	/**
	 * Lot GW, a box of any width: the inner width the picture last drew at (-1 for none; a change drops the fades).
	 */
	private int glassD = -1;
	/** The bar {@link #glassD} belongs to (lot S1: a picture switch is a width change). */
	private PictureBar fitBar;
	/** The reason last noted ({@link #note}), the box size noted with it, and the lines written (test hooks). */
	int why = NOT_NOTED;
	private int whyW;
	private int whyH;
	int whyLogs;

	/** The game's text on the Game theme: one image kept for the strip's width. */
	private BufferedImage gameText;
	private int[] gameTextPixels;

	/** What the last debug line said. */
	private int loggedX = Integer.MIN_VALUE;
	private int loggedY;
	private int loggedW;
	private int loggedH;
	private BarTheme loggedTheme;
	private String loggedFit;

	@Inject
	BossBarOverlay(Client client, CustomHealthbarsPlugin plugin, CustomHealthbarsConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.MANUAL);
		drawAfterInterface(InterfaceID.HPBAR_HUD);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		final Widget box = client.getWidget(InterfaceID.HpbarHud.HP);
		final Widget inner = client.getWidget(InterfaceID.HpbarHud.INNER);
		final boolean healthBar = config.healthBar();
		final boolean worldAllowed = plugin.worldAllowed();
		final int boss = client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS);
		final int base = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
		final int compact = client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_COMPACT_ENABLED);
		final int percentage = client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_PERCENTAGE_ENABLED);
		final int lower = client.getVarbitValue(VarbitID.HPBAR_HUD_LOWER_THRESHOLD);
		final int upper = client.getVarbitValue(VarbitID.HPBAR_HUD_UPPER_THRESHOLD);
		final int hp1 = client.getVarbitValue(VarbitID.HPBAR_HUD_HP_1);
		final int hp2 = client.getVarbitValue(VarbitID.HPBAR_HUD_HP_2);
		final int extraBase = client.getVarbitValue(VarbitID.HPBAR_HUD_EXTRA_BASE);
		final boolean boxShown = shown(box);
		final boolean innerShown = shown(inner);
		final boolean thresholdShown = shown(client.getWidget(InterfaceID.HpbarHud.HEALTH_BAR_LOWER_THRESHOLD))
			|| shown(client.getWidget(InterfaceID.HpbarHud.HEALTH_BAR_UPPER_THRESHOLD));
		final boolean extraShown = shown(client.getWidget(InterfaceID.HpbarHud.INNER_EXTRA));
		// blocked(...) != 0 exactly when !shows(...) (test GW15); the reason is asked only on a blocked frame
		if (!BossHud.shows(healthBar, worldAllowed, boss, base, compact, percentage, lower, upper, hp1, hp2, extraBase,
			boxShown, innerShown, thresholdShown, extraShown))
		{
			final int why = BossHud.blocked(healthBar, worldAllowed, boss, base, compact, percentage, lower, upper, hp1,
				hp2, extraBase, boxShown, innerShown, thresholdShown, extraShown);
			if (why != 0 && why != BossHud.NO_BAR && look().picture != null)
			{
				note(why, 0, 0);
			}
			return null;
		}
		final boolean active = plugin.active();
		final BarTheme theme = look();
		// a picture theme reads the box's place first (its rise is checked); the place is read once either way
		Point boxAt = null;
		if (theme.picture != null)
		{
			boxAt = box.getCanvasLocation();
			final int why = whyNot(theme.picture, box.getWidth(), box.getHeight(), boxAt.getY());
			note(why, box.getWidth(), why == 11 ? boxAt.getY() : box.getHeight());
		}
		if (!BossHud.ours(theme.plain || theme.picture != null && !picture(box.getWidth(), box.getHeight(),
			boxAt == null ? 0 : boxAt.getY()), active))
		{
			return null;
		}
		if (boxAt == null)
		{
			boxAt = box.getCanvasLocation();
		}
		final Point innerAt = inner.getCanvasLocation();
		hud.boxX = boxAt.getX();
		hud.boxY = boxAt.getY();
		hud.boxW = box.getWidth();
		hud.boxH = box.getHeight();
		// where the game puts its boss bar on this screen, for "Test bars"
		plugin.sawBossBox(client.isResized(), client.getCanvasWidth(), client.getCanvasHeight(), hud.boxX, hud.boxY,
			hud.boxW, hud.boxH);
		hud.innerX = innerAt.getX();
		hud.innerY = innerAt.getY();
		hud.innerW = inner.getWidth();
		hud.innerH = inner.getHeight();
		hud.hp = client.getVarbitValue(VarbitID.HPBAR_HUD_HP);
		hud.max = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
		hud.npcId = client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC);
		hud.viewX = client.getViewportXOffset();
		hud.viewW = client.getViewportWidth();
		if (active)
		{
			final Player me = client.getLocalPlayer();
			hud.tracked = BossHud.tracked(plugin.bars(), hud.npcId, me == null ? null : me.getInteracting());
		}
		else
		{
			hud.tracked = null;
		}
		final Widget nameWidget = client.getWidget(InterfaceID.HpbarHud.CREATURE_NAME);
		final String raw = nameWidget == null ? null : nameWidget.getText();
		if (raw != rawName)
		{
			rawName = raw;
			final String clean = raw == null ? null : Text.removeTags(raw);
			hud.name = clean == null || clean.isEmpty() ? null : clean;
		}
		final BufferProvider buffer = client.getBufferProvider();
		final int[] pixels = buffer == null ? null : buffer.getPixels();
		show(graphics, pixels, buffer == null ? 0 : buffer.getWidth(), buffer == null ? 0 : buffer.getHeight(), hud,
			clock.getAsLong(), config.reduceMotion());
		return null;
	}

	/** Whether the game has a boss bar on screen now, whether or not Custom Healthbars draws on it. */
	boolean realBar()
	{
		return shown(client.getWidget(InterfaceID.HpbarHud.HP)) && client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP) > 0;
	}

	private static boolean shown(Widget w)
	{
		return w != null && !w.isHidden();
	}

	/**
	 * The boss bar's look: "Boss bar theme" with "Boss bar tweaks", or the monsters' theme and tweaks for "Same as
	 * monsters". The kept object while the config's values are the same objects or equal texts.
	 */
	BarTheme look()
	{
		final BossThemeChoice boss = config.bossTheme();
		return kept.of(boss.lookFor(config.barTheme()), boss.tweaksFor(config.barTweaks(), config.bossTweaks()));
	}

	/** The chip's colour for the look last made ({@link #look}): its damage colour, else the damage colour. */
	private int chip()
	{
		return kept.chip(config.damageColour().getRGB() & 0xFFFFFF);
	}

	/**
	 * Draws one frame of the top bar from plain numbers. In a theme: the plaque with its corner {@code left} and
	 * {@code top} from the box's, then the name and the number. With the Game theme: the strip on
	 * {@code INNER}'s rectangle, then the game's own text (every pixel of that rectangle in {@code pixels} that is not
	 * one of the bar's three colours) copied back over it.
	 *
	 * @param pixels the drawn frame (needed by the Game theme only)
	 * @param now    the frame's time in milliseconds
	 * @param still  reduce motion
	 */
	void show(Graphics2D g, int[] pixels, int frameWidth, int frameHeight, BossHud hud, long now, boolean still)
	{
		final BarTheme theme = look();
		final int chip = chip();
		final BarNumber mode = config.barNumber();
		final BarValues t = hud.tracked;
		final int sure = t == null ? 0 : t.sure;
		final int unsure = t == null ? 0 : t.unsure;
		final boolean kill = t != null && t.kill && t.sure >= hud.hp;
		if (!shownBefore || hud.npcId != shownNpcId || now - shownAt > FRESH_AFTER_MS)
		{
			motion = new BarMotion();
		}
		shownBefore = true;
		shownNpcId = hud.npcId;
		shownAt = now;
		if (values == null || hud.max != keptMax || hud.hp != keptHp || sure != keptSure || unsure != keptUnsure
			|| kill != keptKill)
		{
			if (values != null && hud.max != keptMax)
			{
				motion = new BarMotion();
			}
			keptMax = hud.max;
			keptHp = hud.hp;
			keptSure = sure;
			keptUnsure = unsure;
			keptKill = kill;
			values = BarValues.of(hud.max, hud.hp, sure, sure + unsure, 0, kill);
		}
		if (theme.picture != null)
		{
			final int why = whyNot(theme.picture, hud.boxW, hud.boxH, hud.boxY);
			note(why, hud.boxW, why == 11 ? hud.boxY : hud.boxH);
			if (why == 0)
			{
				glass(g, hud, theme, chip, mode, now, still);
			}
			else
			{
				// R1: a frame without the glass leaves no health behind for the glass's next hit; lot S2: nor a fade
				// (the next picture frame starts afresh: its bar forgets)
				lastHealth = -1;
				fitBar = null;
				game(g, pixels, frameWidth, frameHeight, hud, BarThemes.GAME, chip, now, still);
			}
		}
		else
		{
			// lot S2: a frame of another theme leaves no fade behind for the picture's next frame
			lastHealth = -1;
			fitBar = null;
			if (theme.plain)
			{
				game(g, pixels, frameWidth, frameHeight, hud, theme, chip, now, still);
			}
			else
			{
				plaque(g, hud, theme, chip, mode, now, still);
			}
		}
	}

	/**
	 * Whether the chosen picture is drawn on a box of this size (lot GW): a box as high as the picture's
	 * ({@link PictureBar#boxHeight}) whose fitted width ({@link PictureBar#fitWidth}) is in 60..1200, and the art loaded.
	 */
	boolean picture(int boxW, int boxH)
	{
		return whyNot(look().picture, boxW, boxH) == 0;
	}

	/** {@link #picture(int, int)}, and the box's top low enough for the picture's rise (lot S1). */
	boolean picture(int boxW, int boxH, int boxY)
	{
		return picture(boxW, boxH) && boxY >= bar.rise();
	}

	/**
	 * Why the chosen picture is not drawn on a box of this size: 0 drawn; 8 its art absent (no bar); 9 not as high as
	 * the picture's box; 10 the fitted width outside 60..1200; 8 the art switched off for a test; checked in that order.
	 */
	int whyNot(String picture, int boxW, int boxH)
	{
		final PictureBar b = bar(picture);
		if (b == null)
		{
			return 8;
		}
		if (boxH != b.boxHeight())
		{
			return 9;
		}
		final int fit = b.fitWidth(boxW);
		if (fit < FIT_MIN || fit > FIT_MAX)
		{
			return 10;
		}
		if (artAbsent)
		{
			return 8;
		}
		return 0;
	}

	/** {@link #whyNot(String, int, int)}, then 11 when the box's top is above the picture's rise (lot S1). */
	int whyNot(String picture, int boxW, int boxH, int boxY)
	{
		final int why = whyNot(picture, boxW, boxH);
		return why == 0 && boxY < bar.rise() ? 11 : why;
	}

	/**
	 * The bar of a picture: the kept one when it is that picture's, else a fresh one ({@link PictureBar#of}; null when
	 * its art is absent: nothing is kept for pictures not chosen). A new bar is a fresh start for the picture route:
	 * no health before, no fade, no width.
	 */
	private PictureBar bar(String picture)
	{
		final boolean stretch = Engine.stretch;
		if (bar == null || barStretch != stretch || !bar.picture().equals(picture))
		{
			barStretch = stretch;
			bar = PictureBar.of(picture);
			// belt and braces: glass()'s "d != glassD || bar != fitBar" block resets these before they are read
			// (so a fault in these lines is masked by that block: no frame can show it)
			lastHealth = -1;
			seenLanded = motion.landedAt();
			glassD = -1;
			fitBar = null;
		}
		return bar;
	}

	/**
	 * Notes why the boss bar's picture is not drawn ({@link #whyNot}, {@link BossHud#blocked}): when the reason (or, for
	 * a box's size, the size) differs from the noted one, ONE debug line for a reason above 0, and {@link #whyLogs}
	 * rises; 0 is noted silently (a later reason logs again); {@link BossHud#NO_BAR} is not noted.
	 */
	void note(int why, int boxW, int boxH)
	{
		if (why == BossHud.NO_BAR)
		{
			return;
		}
		final boolean sized = why == 9 || why == 10 || why == 11;
		if (why == this.why && (!sized || boxW == whyW && boxH == whyH))
		{
			return;
		}
		this.why = why;
		whyW = boxW;
		whyH = boxH;
		if (why > 0 && why < WHY.length)
		{
			whyLogs++;
			final PictureBar b = bar;
			log.debug("boss bar: picture not drawn: {}", String.format(WHY[why], boxW, boxH,
				b == null ? boxW - FIT_INSET : b.fitWidth(boxW), FIT_MIN, FIT_MAX,
				b == null ? 0 : b.rise()));
		}
	}

	/**
	 * A picture theme on the game's box (as high as the picture's box, fitted width d from 60 to 1200; drawn
	 * {@link #drawnWidth} wide, centred on it): the moving frame
	 * ({@link PictureBar#moving} at the art time of {@code now}, the chip's time quantised the same way, a landed hit
	 * recorded first), or with "Reduce motion" (or for a picture that does not move) the still frame
	 * of the state ({@link PictureBar#frame}), at the Light tweak's light, with the art's box on the game's; the name
	 * and the number on the art's plate. A frame is composed only when its key changed (for the moving frame, the art time
	 * too: at most 25 a second); otherwise the same image is drawn again.
	 *
	 * <p>A landed hit is recorded when the motion's landing is one not seen before, the health dropped since the last
	 * picture frame and the landing is at most {@link PictureBar#fadeMs} old (the glass 300 ms, the Starry sky 350):
	 * {@code (art(landed), health before, health after, kill, chip and unsure before)} from this overlay's own frames. A
	 * fresh motion (a new boss, a pause, a max HP change) drops every fade; so does a change of the box's width (lot GW),
	 * of the picture (lot S1) or a frame without the picture (another theme, or a box it is not drawn on: lot S2).
	 *
	 * <p>Lot GW: every value is in pixels of d, and the bar composes its frame at d. The number
	 * follows the drawn bar's columns. Lot S1: every place and size is the bar's ({@link PictureBar}).
	 */
	private void glass(Graphics2D g, BossHud hud, BarTheme theme, int chip, BarNumber mode, long now,
		boolean still)
	{
		final PictureBar bar = bar(theme.picture);
		final boolean pstill = still || !bar.moves();
		final int n = bar.fieldWidth();
		// the drawn bar's columns: the game's box, or wider with "Full art"; all that follows stands on these
		final int width = drawnWidth(bar, hud);
		final int left = hud.boxX - (width - hud.boxW) / 2;
		// the fitted width and the art's field: every value below is in pixels of d
		final int d = bar.fitWidth(width);
		motion.see(values, true, now);
		motion.fill(frame, values, true, d, now, pstill);
		final int light = kept.light();
		if (motion != glassMotion)
		{
			glassMotion = motion;
			bar.forget();
			lastHealth = -1;
			seenLanded = motion.landedAt();
		}
		if (d != glassD || bar != fitBar)
		{
			// a width change drops every fade (the lead's decision 1): the first frame at d is the reference's
			glassD = d;
			fitBar = bar;
			bar.forget();
			bar.widthFor(d);
			lastHealth = -1;
		}
		boolean hit = false;
		long landed = EngineMath.NEVER;
		if (!pstill)
		{
			landed = motion.landedAt();
			if (landed != seenLanded)
			{
				seenLanded = landed;
				hit = frame.health < lastHealth && now - landed <= bar.fadeMs();
			}
		}
		// the bar composes at d itself, the values in px of d
		if (pstill)
		{
			bar.frame(frame.health, frame.chip, frame.unsure, frame.kill, chip, light);
		}
		else
		{
			if (hit)
			{
				bar.landed(BarMotion.art(landed), lastHealth, frame.health, lastKill, lastChip, lastUnsure, chip);
			}
			bar.moving(BarMotion.art(now), frame.health, frame.chip, frame.unsure, frame.kill, chip, light,
				BarMotion.art(motion.chipAt()));
		}
		lastHealth = frame.health;
		lastKill = frame.kill;
		lastChip = frame.chip;
		lastUnsure = frame.unsure;
		final int cx = left - bar.boxLeft();
		final int cy = hud.boxY - bar.boxTop();
		final int wd = bar.width();
		logPlace(g, hud, theme, d, d == n ? NATIVE : FITTED, cx, cy, wd, bar.height());
		final float alpha = frame.alpha;
		bar.draw(g, cx, cy, alpha);
		final int textY = hud.boxY + bar.textY();
		if (hud.name != null)
		{
			final Font nameFont = theme.nameSmall ? FontManager.getRunescapeSmallFont()
				: FontManager.getRunescapeBoldFont();
			BarPaint.lettering(g, hud.name, nameFont, left + bar.nameX(), textY,
				glassName(theme), Color.BLACK, false, alpha);
		}
		final String text = numberText(mode);
		if (text != null)
		{
			final Font font = FontManager.getRunescapeSmallFont();
			if (font != numberFont)
			{
				numberFont = font;
				numberWidth = g.getFontMetrics(font).stringWidth(text);
			}
			// its end the picture's own distance in from the box's right end (10 for the glass, 9 for the Starry sky)
			BarPaint.lettering(g, text, font, left + width - bar.numberEnd() - numberWidth, textY,
				glassNumber(theme), Color.BLACK, false, alpha);
		}
	}

	/**
	 * The width the picture's box is drawn at: the game's box's, or with "Full art" the art's own box where that is
	 * wider, grown by the same on both sides only as far as the art (which reaches {@link PictureBar#boxLeft} past its
	 * box on each side) stays in the game view. Never narrower than the game's box.
	 */
	private int drawnWidth(PictureBar bar, BossHud hud)
	{
		if (config.bossWidth() != CustomHealthbarsConfig.BossWidth.ART)
		{
			return hud.boxW;
		}
		final int grow = bar.fieldWidth() - bar.fitWidth(hud.boxW);
		final int room = Math.min(hud.boxX - hud.viewX, hud.viewX + hud.viewW - hud.boxX - hud.boxW) - bar.boxLeft();
		return hud.boxW + Math.max(0, Math.min(grow, 2 * room));
	}

	/** The name's and the number's colours on the glass, kept while the theme's colours are the same. */
	private Color glassName(BarTheme theme)
	{
		if (glassNameFace == null || glassNameFace.getRGB() != (0xFF000000 | theme.nameColour))
		{
			glassNameFace = new Color(theme.nameColour);
		}
		return glassNameFace;
	}

	private Color glassNumber(BarTheme theme)
	{
		if (glassNumberFace == null || glassNumberFace.getRGB() != (0xFF000000 | theme.numberColour))
		{
			glassNumberFace = new Color(theme.numberColour);
		}
		return glassNumberFace;
	}

	private void plaque(Graphics2D g, BossHud hud, BarTheme theme, int chip, BarNumber mode, long now,
		boolean still)
	{
		if (hud.boxH != BarSkin.TOP_BOX || hud.boxW < MIN_BOX)
		{
			return;
		}
		final BarSkin s = skinFor(theme, chip, hud.boxW);
		motion.see(values, true, now);
		motion.fill(frame, values, true, s.inner, now, still);
		final int cx = hud.boxX - s.left;
		final int cy = hud.boxY - s.top;
		logPlace(g, hud, theme, hud.boxW, NO_PICTURE, cx, cy, s.width, s.height);
		BarPaint.draw(g, s, cx, cy, frame);
		final float alpha = frame.alpha;
		if (hud.name != null)
		{
			final Font bold = FontManager.getRunescapeBoldFont();
			if (hud.name != nameMeasured)
			{
				nameMeasured = hud.name;
				nameWidth = g.getFontMetrics(bold).stringWidth(hud.name);
			}
			final int x = cx + s.nameX - (theme.nameCentred ? nameWidth / 2 : 0);
			BarPaint.lettering(g, hud.name, bold, x, cy + s.nameY, s.nameFace, s.nameBack, false, alpha);
		}
		final String text = numberText(mode);
		if (text != null)
		{
			final Font font = theme.numberRight ? FontManager.getRunescapeSmallFont() : FontManager.getRunescapeFont();
			if (font != numberFont)
			{
				numberFont = font;
				numberWidth = g.getFontMetrics(font).stringWidth(text);
			}
			final int x = theme.numberRight ? cx + s.numberX - numberWidth : cx + s.numberX - numberWidth / 2;
			BarPaint.lettering(g, text, font, x, cy + s.numberY, s.numberFace, Color.BLACK, !theme.numberRight, alpha);
		}
	}

	private void game(Graphics2D g, int[] pixels, int frameWidth, int frameHeight, BossHud hud, BarTheme theme, int chip,
		long now, boolean still)
	{
		if (hud.innerH != BarSkin.TOP_STRIP || hud.innerW < MIN_STRIP || pixels == null)
		{
			return;
		}
		final BarSkin s = skinFor(theme, chip, hud.innerW);
		motion.see(values, false, now);
		motion.fill(frame, values, false, s.inner, now, still);
		if (frame.alpha <= 0)
		{
			return;
		}
		final int w = hud.innerW;
		final int h = BarSkin.TOP_STRIP;
		if (gameText == null || gameText.getWidth() != w)
		{
			gameText = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
			gameTextPixels = ((DataBufferInt) gameText.getRaster().getDataBuffer()).getData();
		}
		for (int r = 0; r < h; r++)
		{
			final int y = hud.innerY + r;
			for (int c = 0; c < w; c++)
			{
				final int x = hud.innerX + c;
				int keep = 0;
				if (x >= 0 && y >= 0 && x < frameWidth && y < frameHeight && y * frameWidth + x < pixels.length)
				{
					final int rgb = pixels[y * frameWidth + x] & 0xFFFFFF;
					if (rgb != GAME_HEALTH && rgb != GAME_EMPTY && rgb != GAME_TRAIL)
					{
						keep = 0xFF000000 | rgb;
					}
				}
				gameTextPixels[r * w + c] = keep;
			}
		}
		logPlace(g, hud, theme, hud.boxW, NO_PICTURE, hud.innerX, hud.innerY, w, h);
		BarPaint.draw(g, s, hud.innerX, hud.innerY, frame);
		g.drawImage(gameText, hud.innerX, hud.innerY, null);
	}

	/** The kept skin, built again only when the theme, the colour or the width changed. */
	private BarSkin skinFor(BarTheme theme, int chip, int width)
	{
		if (skin == null || !skin.isForTop(theme, chip, width))
		{
			final long start = System.nanoTime();
			skin = BarSkin.top(theme, chip, width);
			log.debug("bar skin: {} top w{} in {} us", theme.name, width, (System.nanoTime() - start) / 1000L);
		}
		return skin;
	}

	/** The number's text, made again only when the values or the mode changed. */
	private String numberText(BarNumber mode)
	{
		if (values != numberValues || mode != numberMode)
		{
			numberValues = values;
			numberMode = mode;
			final String text = BarText.top(values, mode);
			if (text == null || !text.equals(number))
			{
				number = text;
				numberFont = null;
			}
		}
		return number;
	}

	/**
	 * One debug line when the box's place or size or the theme changed since the last frame: the box, its inner width
	 * D (d: the drawn picture's fitted width, else the box's), whether the picture is fitted, native or not drawn, and what was drawn where.
	 */
	private void logPlace(Graphics2D g, BossHud hud, BarTheme theme, int d, String fit, int x, int y, int w, int h)
	{
		if (hud.boxX == loggedX && hud.boxY == loggedY && hud.boxW == loggedW && hud.boxH == loggedH
			&& theme == loggedTheme && fit.equals(loggedFit))
		{
			return;
		}
		loggedX = hud.boxX;
		loggedY = hud.boxY;
		loggedW = hud.boxW;
		loggedH = hud.boxH;
		loggedTheme = theme;
		loggedFit = fit;
		log.debug("boss bar: box {} {} {}x{} D {} {} drawn {} {} {}x{} clip {}", hud.boxX, hud.boxY, hud.boxW, hud.boxH,
			d, fit, x, y, w, h,
			g.getClipBounds());
	}

	/** The plugin is switched off: the picture's bar goes too, for its glow pictures are freed with the engine's. */
	void close()
	{
		reset();
		bar = null;
	}

	/** Forgets the skin, the motion and the kept texts. */
	void reset()
	{
		skin = null;
		motion = new BarMotion();
		values = null;
		shownBefore = false;
		lastHealth = -1;
		glassD = -1;
		why = NOT_NOTED;
		number = null;
		numberValues = null;
		numberMode = null;
		numberFont = null;
		nameMeasured = null;
		rawName = null;
		hud.name = null;
		loggedX = Integer.MIN_VALUE;
	}
}
