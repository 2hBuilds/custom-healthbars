package com.customhealthbars;

import java.util.List;
import net.runelite.api.Actor;

/**
 * What one frame reads of the game's top boss bar, in plain fields so that drawing it needs no client; one instance
 * is reused by {@link BossBarOverlay}. The box is the {@code HP} widget, the inner rectangle {@code INNER} (the strip
 * the player sees), both in canvas pixels.
 */
final class BossHud
{
	/** The game view's left column and width; both 0 when not read (a sample bar), and then no bar is widened. */
	int viewX;
	int viewW;
	int boxX;
	int boxY;
	int boxW;
	int boxH;
	int innerX;
	int innerY;
	int innerW;
	int innerH;
	/** The game's exact hitpoints and max (varbits 6099 and 6100). */
	int hp;
	int max;
	/** The boss's NPC id (the game's HPBAR_HUD_NPC varp). */
	int npcId;
	/** The tracker's values for the bar's monster; null when it is not tracked. */
	BarValues tracked;
	/** The monster's name with its tags removed; null for none. */
	String name;
	/**
	 * The tracker's values for the bar's monster: of the bars with this NPC id and values, the only one; of several,
	 * the one whose monster the player is attacking; null for none. Pure; no allocation.
	 */
	static BarValues tracked(List<BarSpot> bars, int npcId, Actor interacting)
	{
		BarValues found = null;
		int n = 0;
		for (int i = 0; i < bars.size(); i++)
		{
			final BarSpot spot = bars.get(i);
			if (spot.state.npcId == npcId && spot.state.bar != null)
			{
				n++;
				found = spot.state.bar;
				if (spot.npc == interacting && interacting != null)
				{
					return found;
				}
			}
		}
		return n == 1 ? found : null;
	}

	/**
	 * Whether Custom Healthbars may draw on the top bar: the health bar is on, the world allows Custom Healthbars (not
	 * {@link Guards#worldBlocked}: whether the plugin is active is no longer asked here, see {@link #ours}), the bar is
	 * a boss's with a base HP, and none of what was never measured is in play: the compact bar, the percentage text,
	 * the game's threshold marks, its second bar. Pure.
	 */
	static boolean shows(boolean healthBar, boolean worldAllowed, int boss, int base, int compact, int percentage,
		int lower, int upper, int hp1, int hp2, int extraBase, boolean boxShown, boolean innerShown,
		boolean thresholdShown, boolean extraShown)
	{
		return healthBar && worldAllowed && boss == 1 && base > 0 && compact == 0 && percentage == 0 && lower == 0
			&& upper == 0 && hp1 == 0 && hp2 == 0 && extraBase == 0 && boxShown && innerShown && !thresholdShown
			&& !extraShown;
	}

	/** {@link #blocked}: no boss bar on screen (not a boss, no base HP, the box hidden); not logged. */
	static final int NO_BAR = -1;

	/**
	 * Why Custom Healthbars may not draw on the top bar (lot GW, the not-drawn reason), from the same arguments as
	 * {@link #shows}: 0 exactly when {@link #shows} is true; else the first of {@link #NO_BAR} (not a boss, base HP 0,
	 * the box hidden), 1 the Health bar switch off, 2 the world blocks Custom Healthbars, 3 the compact bar, 4 the percentage
	 * text, 5 the threshold marks, 6 the second bar, 7 the inner bar hidden. Pure; no allocation.
	 */
	static int blocked(boolean healthBar, boolean worldAllowed, int boss, int base, int compact, int percentage,
		int lower, int upper, int hp1, int hp2, int extraBase, boolean boxShown, boolean innerShown,
		boolean thresholdShown, boolean extraShown)
	{
		if (boss != 1 || base <= 0 || !boxShown)
		{
			return NO_BAR;
		}
		if (!healthBar)
		{
			return 1;
		}
		if (!worldAllowed)
		{
			return 2;
		}
		if (compact != 0)
		{
			return 3;
		}
		if (percentage != 0)
		{
			return 4;
		}
		if (lower != 0 || upper != 0 || thresholdShown)
		{
			return 5;
		}
		if (hp1 != 0 || hp2 != 0 || extraBase != 0 || extraShown)
		{
			return 6;
		}
		return innerShown ? 0 : 7;
	}

	/**
	 * Whether the top bar has anything of Custom Healthbars' to draw: a theme always does (the health, the trail, the name,
	 * the number); the Game strip only while the plugin is active, since all it draws
	 * comes from the tracker. Pure; no allocation.
	 */
	static boolean ours(boolean plain, boolean active)
	{
		return !plain || active;
	}
}
