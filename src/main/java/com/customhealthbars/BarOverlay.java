package com.customhealthbars;

import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws Custom Healthbars' health bar, in the chosen theme and size, over the game's own bar on every tracked monster that has
 * damage on its way, a kill shot, a held kill or a trail of damage that just landed, and in a theme other than Game
 * whenever the game shows its bar on a tracked monster (so that the game's bar never shows beside ours; a monster
 * whose max HP is unknown then gets the bar from the game's ratio alone): the chip in the look's damage colour, else
 * the theme's own, else the damage colour, moved by each monster's {@link BarMotion} (or snapped, with "Reduce motion"). Where the
 * game's bar is in the drawn frame it takes that exact place; elsewhere the place is estimated from the monster's
 * anchor and the last snap. Drawn under the interfaces, first of its layer, so it reads the frame before other
 * overlays draw over the game's bar. Per drawn bar, RuneLite's own calls make two objects a frame (the LocalPoint of
 * getLocalLocation and the Point of localToCanvas); a monster whose bar is not showing costs nothing.
 *
 * <p>Choice: a change of theme or size forgets every skin built so far, so that trying themes does not pile them up.
 * <p>Choice: the bar over the player's own character has another theme, so {@link YouBar} holds a second one of this
 * class (its skins, its snap, its {@link #choose}), which is never added to the overlay manager; this one draws it.
 */
class BarOverlay extends Overlay
{
	private static final Logger log = LoggerFactory.getLogger(BarOverlay.class);

	private final Client client;
	private final CustomHealthbarsPlugin plugin;
	private final CustomHealthbarsConfig config;
	/** The sample bars of "Test bars", with their own top-bar overlay; null in {@link YouBar}'s own painter. */
	final BarDemo demo;
	/** The bar over the player's own character; null in its own painter. */
	final YouBar you;
	/** Whether this is the player's own bar's painter, which reads "Your bar's theme". */
	private final boolean own;
	private final BarSkins skins = new BarSkins();
	private final BarPlace.Latest latest = new BarPlace.Latest();
	/** The snap of bars above a second bar, kept apart from {@link #latest}. */
	private final BarPlace.Latest stacked = new BarPlace.Latest();
	/** The chosen theme with the player's tweaks, made again only when either changed. */
	final BarTweaks.Kept kept = new BarTweaks.Kept();
	private static final int NUMBER_GAP = 3;

	private final int[] found = new int[4];
	/** This frame's theme, size and damage colour ({@link #choose}). */
	BarTheme theme;
	private BarSize size;
	private int chipRgb;
	/** The small font's ascent, taken when the first number is painted; 0 before. */
	private int textHeight;
	/** Lot G3b: this frame's time (ms) and "Reduce motion", as the last {@link #awake} was given them. */
	private long frameNow;
	private boolean frameStill;

	@Inject
	BarOverlay(Client client, CustomHealthbarsPlugin plugin, CustomHealthbarsConfig config)
	{
		this(client, plugin, config, false);
	}

	private BarOverlay(Client client, CustomHealthbarsPlugin plugin, CustomHealthbarsConfig config, boolean own)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		this.own = own;
		this.demo = own ? null : new BarDemo(new BossBarOverlay(client, plugin, config));
		this.you = own ? null : new YouBar(client, plugin, config, new BarOverlay(client, plugin, config, true));
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.UNDER_WIDGETS);
		setPriority(PRIORITY_LOW);
		choose();
	}

	/** Reads the theme, its size and the damage colour from the config, once a frame; the theme compared by value. */
	void choose()
	{
		final BarTheme chosen = own ? kept.of(config.youTheme().theme, "")
			: kept.of(config.barTheme().theme, config.barTweaks());
		final BarSize grown = config.barSize();
		if (chosen != theme)
		{
			// an equal theme in another object is held (so later frames meet the identity), its skins kept
			if (!chosen.equals(theme))
			{
				skins.clear();
			}
			theme = chosen;
		}
		if (grown != size)
		{
			skins.clear();
			size = grown;
		}
		final int chip = kept.chip(config.damageColour().getRGB() & 0xFFFFFF);
		if (chip != chipRgb)
		{
			skins.clear();
		}
		chipRgb = chip;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		final long now = System.nanoTime() / 1_000_000L;
		if (plugin.testBars())
		{
			testBars(graphics, now);
		}
		else
		{
			demo.stop();
		}
		final boolean monsters = config.healthBar() && plugin.barsAllowed();
		final boolean mine = config.healthBar() && you.on();
		if (!mine)
		{
			you.forget();
		}
		if (!monsters && !mine)
		{
			return null;
		}
		final BufferProvider frame = client.getBufferProvider();
		if (frame == null)
		{
			return null;
		}
		choose();
		final int[] pixels = frame.getPixels();
		final int frameWidth = frame.getWidth();
		final int frameHeight = frame.getHeight();
		final boolean still = config.reduceMotion();
		final List<BarSpot> bars = monsters ? plugin.bars() : Collections.emptyList();
		for (int i = 0; i < bars.size(); i++)
		{
			final BarSpot spot = bars.get(i);
			final NPC npc = spot.npc;
			spot.draw = false;
			if (!awake(spot, npc.getHealthScale(), npc.getHealthRatio(), now, still))
			{
				continue;
			}
			final LocalPoint lp = npc.getLocalLocation();
			final WorldView wv = npc.getWorldView();
			if (lp == null || wv == null)
			{
				continue;
			}
			final int tile = Perspective.getFootprintTileHeight(client, lp, wv.getPlane(), npc.getFootprintSize());
			final Point anchor = Perspective.localToCanvas(client, wv.getId(), lp.getX(), lp.getY(),
				tile - (npc.getLogicalHeight() + npc.getAnimationHeightOffset()) - BarPlace.LIFT);
			if (anchor == null)
			{
				continue;
			}
			place(pixels, frameWidth, frameHeight, spot, npc.getHealthRatio(), npc.getHealthScale(), anchor.getX(),
				anchor.getY(), now, still);
		}
		if (mine)
		{
			you.place(pixels, frameWidth, frameHeight, now, still);
		}
		for (int i = 0; i < bars.size(); i++)
		{
			paint(graphics, bars.get(i));
		}
		if (mine)
		{
			you.paint(graphics);
		}
		return null;
	}

	/**
	 * One frame of "Test bars". A real boss bar on screen, read from the game itself and so whatever draws first,
	 * unticks the box and no sample is drawn: a frame never holds both.
	 */
	private void testBars(Graphics2D g, long now)
	{
		if (demo.realBar())
		{
			plugin.testBarsOff();
			return;
		}
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		final boolean resized = client.isResized();
		final int canvasWidth = client.getCanvasWidth();
		int[] box = plugin.seenBossBox(resized, canvasWidth, client.getCanvasHeight());
		if (box == null)
		{
			box = BarDemo.place(resized, canvasWidth);
		}
		demo.draw(g, this, box, client.getViewportXOffset(), client.getViewportWidth(), now, config.reduceMotion());
	}

	/**
	 * Shows a monster's motion its values now, picks its skin and fills this frame's numbers of its bar, the sections
	 * on the skin's bar rectangle; whether the bar is drawn at all (its alpha above 0). Every tracked monster is shown
	 * its values every frame, so that damage with no chip still starts a trail; calling it twice with the same values
	 * and time changes nothing. In a theme other than Game a bar the game shows is always covered ({@code cover}); a
	 * monster with no values then gets its health from the game's ratio alone: no chip, no trail, no beat, alpha 1.
	 *
	 * @param scale the game's health scale, the bar's width when above 0
	 * @param ratio the game's health ratio (-1 when it shows no bar)
	 */
	boolean awake(BarSpot spot, int scale, int ratio, long now, boolean still)
	{
		// lot G3b: the frame's time and "Reduce motion", for the monster pictures painted after the placing
		frameNow = now;
		frameStill = still;
		final BarValues v = spot.state.bar;
		final boolean cover = !theme.plain && ratio >= 0;
		if (v == null && !cover)
		{
			return false;
		}
		if (scale > 0 && scale != spot.width && !spot.measured)
		{
			spot.width = scale;
			plugin.sawWidth(spot.state.npcId, scale);
		}
		BarSkin skin = spot.skin;
		if (skin == null || !skin.isFor(theme, chipRgb, spot.width, BarFind.HEIGHT, size))
		{
			skin = skins.get(theme, chipRgb, spot.width, BarFind.HEIGHT, size);
			spot.skin = skin;
		}
		if (v == null)
		{
			spot.frame.health = BarPixels.fromRatio(ratio, scale, skin.inner);
			spot.frame.chip = 0;
			spot.frame.unsure = 0;
			spot.frame.trail = 0;
			spot.frame.shine = 0f;
			spot.frame.flash = 0f;
			spot.frame.beat = -1f;
			spot.frame.kill = false;
			spot.frame.alpha = 1f;
			return true;
		}
		spot.motion.see(v, cover, now);
		spot.motion.fill(spot.frame, v, cover, skin.inner, now, still);
		return spot.frame.alpha > 0;
	}

	/**
	 * One monster's bar, while it shows: on the game's bar where it is found near the estimate, else at the estimate
	 * moved by the remembered snap; with a second bar under it, found at whatever width it has; kept in the spot's
	 * {@code x} and {@code y}, and {@code draw} says whether it is
	 * to be painted. Every bar is placed before any is painted ({@link #paint}), since a glow painted for one
	 * monster would tint another's game bar in the frame and hide it from the search.
	 *
	 * @param ratio the game's health ratio (-1 when it shows no bar)
	 * @param scale the game's health scale, the bar's width when above 0
	 * @param now   the frame's time in milliseconds
	 * @param still reduce motion: snap, no pulse
	 */
	void place(int[] pixels, int frameWidth, int frameHeight, BarSpot spot, int ratio, int scale, int anchorX,
		int anchorY, long now, boolean still)
	{
		final int ey = BarPlace.top(anchorY);
		final boolean two = ratio >= 0
			&& BarFind.stacked(pixels, frameWidth, frameHeight, anchorX, ey, found);
		if (two)
		{
			if (!spot.measured || spot.width != found[2])
			{
				plugin.sawHealthWidth(spot.state.npcId, found[2]);
			}
			spot.measured = true;
			spot.width = found[2];
			spot.greens = found[3];
		}
		else if (spot.measured && (ratio < 0 || scale == spot.width))
		{
			// the second bar is gone: the health bar is back where any other's is
			spot.measured = false;
			spot.snapped = false;
		}
		if (!awake(spot, spot.measured ? spot.width : scale, spot.measured ? spot.greens : ratio, now, still))
		{
			spot.draw = false;
			return;
		}
		final int width = spot.width;
		final int ex = BarPlace.left(anchorX, width);
		final int x;
		final int y;
		final boolean moved;
		if (two)
		{
			x = found[0];
			y = found[1];
			// a place above a second bar is this monster's alone, never the guess for others
			moved = BarPlace.found(spot, stacked, x - ex, y - ey);
		}
		else if (!spot.measured && ratio >= 0 && BarFind.near(pixels, frameWidth, frameHeight, ex, ey, width, found))
		{
			x = found[0];
			y = found[1];
			moved = BarPlace.found(spot, latest, x - ex, y - ey);
		}
		else
		{
			moved = BarPlace.lost(spot);
			x = ex + BarPlace.dx(spot, latest);
			y = ey + BarPlace.dy(spot, latest);
		}
		if (moved)
		{
			log.debug("bar place: npc {} found {} dx {} dy {}", spot.state.npcId, spot.found, x - ex, y - ey);
		}
		spot.x = x;
		spot.y = y;
		spot.draw = true;
	}

	/**
	 * Paints a placed bar: the skin's frame image has its corner the skin's {@code left} and {@code top} left of and
	 * above the game's rectangle; then, with the "Number" setting on and the monster's values known, its number 3 px
	 * right of the frame image, centred on its height, in the game's small font.
	 *
	 * <p>Choice: the number's height is the small font's ascent, taken once, from the first graphics that paints one.
	 */
	void paint(Graphics2D g, BarSpot spot)
	{
		if (spot.draw)
		{
			final BarSkin skin = spot.skin;
			final int barX = spot.x - skin.left;
			final int barY = spot.y - skin.top;
			if (skin.small != null)
			{
				picture(g, spot, skin, barX, barY);
			}
			else
			{
				spot.small = null;
				BarPaint.draw(g, skin, barX, barY, spot.frame);
			}
			final String text = text(spot, config.barNumber());
			if (text != null)
			{
				final Font font = FontManager.getRunescapeSmallFont();
				if (textHeight == 0)
				{
					textHeight = g.getFontMetrics(font).getAscent();
				}
				BarPaint.number(g, text, font, barX + skin.width + NUMBER_GAP, numberTop(skin, barY, textHeight),
					spot.frame.alpha);
			}
		}
	}

	/**
	 * The number's top row: centred on the bar's own rows (a picture's frame and inner rows, without the light rows
	 * below a window-route picture; the whole frame image otherwise).
	 */
	static int numberTop(BarSkin skin, int barY, int textHeight)
	{
		final int rows = skin.small != null ? skin.innerHeight + 2 : skin.height;
		return barY + (rows - textHeight) / 2;
	}

	/**
	 * Lot G3b: a monster picture ({@link SmallArt}) instead of the skin's images: the spot's painter (a new one when the
	 * skin's picture is another), the landed-hit record as the boss bar keeps it, ONE image draw under the bar's alpha.
	 * A landed hit is recorded (not with "Reduce motion") when the motion's
	 * landing is one not seen before, the health dropped since the last picture frame and the landing is at most
	 * {@link BarMotion#HIT_FADE_MS} old: {@code (art(landed), health before, health after, kill, chip and unsure before)}. A
	 * new motion object or a new painter drops every fade. A quiet bar composes nothing and makes no object.
	 */
	private void picture(Graphics2D g, BarSpot spot, BarSkin skin, int barX, int barY)
	{
		final long now = frameNow;
		final boolean still = frameStill;
		final BarFrame f = spot.frame;
		final BarMotion motion = spot.motion;
		if (spot.small == null || spot.small.art() != skin.small)
		{
			if (spot.small != null)
			{
				log.debug("bar picture: npc {} gets a new painter ({} composes by the last)", spot.npcId,
					spot.small.composes());
			}
			spot.small = skin.small.bar();
			spot.lastHealth = -1;
		}
		final SmallBar bar = spot.small;
		if (motion != spot.seenMotion)
		{
			spot.seenMotion = motion;
			bar.forget();
			spot.lastHealth = -1;
			spot.seenLanded = motion.landedAt();
		}
		if (!still)
		{
			final long landed = motion.landedAt();
			if (landed != spot.seenLanded)
			{
				spot.seenLanded = landed;
				if (f.health < spot.lastHealth && now - landed <= BarMotion.HIT_FADE_MS)
				{
					bar.landed(BarMotion.art(landed), spot.lastHealth, f.health, spot.lastKill, spot.lastChip,
						spot.lastUnsure);
				}
			}
		}
		final BufferedImage image = bar.frame(BarMotion.art(now), f.health, f.chip, f.unsure, f.kill, kept.light(),
			BarMotion.art(motion.chipAt()), still);
		spot.lastHealth = f.health;
		spot.lastKill = f.kill;
		spot.lastChip = f.chip;
		spot.lastUnsure = f.unsure;
		PictureBar.drawAt(g, image, barX, barY, f.alpha);
	}

	/** The monster's number text: built again only when its hitpoints, max or the mode changed; null for none. */
	private static String text(BarSpot spot, BarNumber mode)
	{
		final BarValues v = spot.state.bar;
		final int hp = v == null ? -1 : v.hp;
		final int max = v == null ? 0 : v.max;
		if (hp != spot.textHp || max != spot.textMax || mode != spot.textMode)
		{
			spot.textHp = hp;
			spot.textMax = max;
			spot.textMode = mode;
			spot.text = BarText.of(v, mode);
		}
		return spot.text;
	}

	/** Forgets the built skins and the latest snap. */
	void reset()
	{
		skins.clear();
		latest.dx = 0;
		latest.dy = 0;
		if (you != null)
		{
			you.reset();
		}
	}
}
