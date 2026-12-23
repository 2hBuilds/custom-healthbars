package com.customhealthbars;

import java.util.Set;
import net.runelite.api.WorldType;

/**
 * The guard rails: where the plugin stays off. Generic rules only, the same for every monster: worlds whose XP
 * multipliers it cannot account for, and - unless the player turns them on - instanced areas and any time the game's
 * boss health bar is showing, where the boss rules bite.
 */
final class Guards
{
	private Guards()
	{
	}

	/** Seasonal (Leagues), Deadman and tournament worlds multiply XP in ways the plugin cannot read. */
	static boolean worldBlocked(Set<WorldType> types)
	{
		return types != null && (types.contains(WorldType.SEASONAL) || types.contains(WorldType.DEADMAN)
			|| types.contains(WorldType.TOURNAMENT_WORLD));
	}

	/** Whether the plugin may predict here. */
	static boolean active(Set<WorldType> types, boolean inInstance, boolean bossBarShown, boolean inInstances,
		boolean withBossBar)
	{
		return !worldBlocked(types) && (inInstances || !inInstance) && (withBossBar || !bossBarShown);
	}
}
