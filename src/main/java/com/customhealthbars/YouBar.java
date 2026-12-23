package com.customhealthbars;

import java.awt.Graphics2D;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;

/**
 * The bar over the player's own character in the theme of "Your bar's theme" (Game: nothing is drawn). It is drawn
 * while the game shows the player's bar, plus the fade the motion gives, with the Hitpoints level as its max and the
 * boosted level as its health. Never another player's. Placed and painted by a {@link BarOverlay} of its own, which
 * holds this theme's skins and snap. A steady frame makes nothing but RuneLite's own two objects.
 *
 * <p>Choice: while the game shows no bar the health is only noted, so that a change then opens no bar; the next bar
 * starts from the health noted last, and so trails the hit that opened it.
 */
final class YouBar
{
	private final Client client;
	private final CustomHealthbarsPlugin plugin;
	private final CustomHealthbarsConfig config;
	/** Places and paints the bar; never added to the overlay manager. */
	final BarOverlay painter;
	private final DamageTracker.State state = new DamageTracker.State(0L, -1, 100, 0, new HealPeriods());
	/** The bar while it shows, else null. */
	BarSpot spot;
	/** The health read last: built again only when a level changed. */
	private BarValues values;

	YouBar(Client client, CustomHealthbarsPlugin plugin, CustomHealthbarsConfig config, BarOverlay painter)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		this.painter = painter;
	}

	/** Whether a theme is picked for the player's own bar. */
	boolean themed()
	{
		return config.youTheme() != BarThemeChoice.GAME;
	}

	/** Whether the bar may be drawn: a theme is picked and the world and the game's bar art allow it. */
	boolean on()
	{
		return themed() && plugin.youAllowed();
	}

	/** This frame's bar, placed before any bar is painted; {@link #paint} paints it. */
	void place(int[] pixels, int frameWidth, int frameHeight, long now, boolean still)
	{
		final Player me = client.getLocalPlayer();
		final int max = client.getRealSkillLevel(Skill.HITPOINTS);
		if (me == null || max <= 0)
		{
			forget();
			return;
		}
		painter.choose();
		final int hp = Math.max(0, Math.min(max, client.getBoostedSkillLevel(Skill.HITPOINTS)));
		final int scale = me.getHealthScale();
		final int ratio = scale > 0 ? me.getHealthRatio() : -1;
		if (spot == null)
		{
			if (ratio < 0)
			{
				read(max, hp);
				return;
			}
			spot = new BarSpot(null, state);
			if (values != null)
			{
				spot.motion.see(values, false, now);
			}
		}
		if (ratio >= 0)
		{
			read(max, hp);
			state.bar = values;
		}
		spot.draw = false;
		if (!painter.awake(spot, scale, ratio, now, still))
		{
			spot = null;
			read(max, hp);
			return;
		}
		final LocalPoint lp = me.getLocalLocation();
		final WorldView wv = me.getWorldView();
		if (lp == null || wv == null)
		{
			return;
		}
		final int tile = Perspective.getFootprintTileHeight(client, lp, wv.getPlane(), 1);
		final Point anchor = Perspective.localToCanvas(client, wv.getId(), lp.getX(), lp.getY(),
			tile - (me.getLogicalHeight() + me.getAnimationHeightOffset()) - BarPlace.LIFT);
		if (anchor == null)
		{
			return;
		}
		painter.place(pixels, frameWidth, frameHeight, spot, ratio, scale, anchor.getX(), anchor.getY(), now, still);
	}

	private void read(int max, int hp)
	{
		if (values == null || values.max != max || values.hp != hp)
		{
			values = BarValues.of(max, hp, 0, 0, 0, false);
		}
	}

	void paint(Graphics2D g)
	{
		if (spot != null)
		{
			painter.paint(g, spot);
		}
	}

	/** Drops the bar, so that the next one starts afresh. */
	void forget()
	{
		spot = null;
		values = null;
	}

	/** Forgets the bar, the built skins and the latest snap. */
	void reset()
	{
		forget();
		painter.reset();
	}
}
