package com.customhealthbars;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.gameval.ItemID;

/**
 * Attacks that can hit several monsters at once. Their XP is a sum over every monster hit and cannot be split, so
 * the plugin calls no kill shot on them and learns nothing from them. Anything that might be one counts as one. From the
 * OSRS wiki's "Area-of-effect attacks" table and its Ancient Magicks XP, read 2026-12-08.
 */
final class MultiTarget
{
	/** Burst and barrage base Magic XP: smoke, shadow, blood, ice burst; smoke, shadow, blood, ice barrage. */
	static final int[] BURST_BASE_XP = {36, 37, 39, 40, 48, 49, 51, 52};

	/** Weapons whose every attack can hit several monsters: chinchompas, Scythe of vitur, Hallowfell. */
	private static final Set<Integer> AOE_WEAPONS = new HashSet<>(Arrays.asList(
		ItemID.CHINCHOMPA_CAPTURED, ItemID.CHINCHOMPA_BIG_CAPTURED, ItemID.CHINCHOMPA_BLACK,
		ItemID.SCYTHE_OF_VITUR, ItemID.SCYTHE_OF_VITUR_UNCHARGED, ItemID.SCYTHE_OF_VITUR_OR,
		ItemID.SCYTHE_OF_VITUR_UNCHARGED_OR, ItemID.SCYTHE_OF_VITUR_BL, ItemID.SCYTHE_OF_VITUR_UNCHARGED_BL,
		ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR, ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR_UNCHARGED,
		ItemID.HALLOWFELL
	));

	/** The Venator bow, charged or not, and its ornament kit: its shot may bounce, read from the arrows in the air. */
	private static final Set<Integer> VENATOR_WEAPONS = new HashSet<>(Arrays.asList(
		ItemID.VENATOR_BOW, ItemID.VENATOR_BOW_UNCHARGED, ItemID.VENATOR_BOW_ORNAMENT,
		ItemID.VENATOR_BOW_ORNAMENT_UNCHARGED, ItemID.ROTTEN_VENATOR_BOW
	));

	/**
	 * Weapons whose special attack can hit several monsters: Dinh's bulwark, the dragon and crystal halberds, the
	 * dragon 2h sword, the dragon crossbow, the rune thrownaxe and Vesta's spear.
	 */
	private static final Set<Integer> AOE_SPECIAL_WEAPONS = new HashSet<>(Arrays.asList(
		ItemID.DINHS_BULWARK, ItemID.DINHS_BULWARK_ORNAMENT, ItemID.ROTTEN_DINHS_BULWARK,
		ItemID.DRAGON_HALBERD, ItemID.BH_DRAGON_HALBERD_CORRUPTED,
		ItemID.CRYSTAL_HALBERD, ItemID.CRYSTAL_HALBERD_INACTIVE, ItemID.CRYSTAL_HALBERD_2500,
		ItemID.CRYSTAL_HALBERD_NEW, ItemID.CRYSTAL_HALBERD_1000, ItemID.CRYSTAL_HALBERD_900, ItemID.CRYSTAL_HALBERD_800,
		ItemID.CRYSTAL_HALBERD_700, ItemID.CRYSTAL_HALBERD_600, ItemID.CRYSTAL_HALBERD_500, ItemID.CRYSTAL_HALBERD_400,
		ItemID.CRYSTAL_HALBERD_300, ItemID.CRYSTAL_HALBERD_200, ItemID.CRYSTAL_HALBERD_100,
		ItemID.NZONE_CRYSTAL_HALBERD_NEW, ItemID.NZONE_CRYSTAL_HALBERD_1000, ItemID.NZONE_CRYSTAL_HALBERD_900,
		ItemID.NZONE_CRYSTAL_HALBERD_800, ItemID.NZONE_CRYSTAL_HALBERD_700, ItemID.NZONE_CRYSTAL_HALBERD_600,
		ItemID.NZONE_CRYSTAL_HALBERD_500, ItemID.NZONE_CRYSTAL_HALBERD_400, ItemID.NZONE_CRYSTAL_HALBERD_300,
		ItemID.NZONE_CRYSTAL_HALBERD_200, ItemID.NZONE_CRYSTAL_HALBERD_100,
		ItemID.DRAGON_2H_SWORD, ItemID.BH_DRAGON_2H_SWORD_CORRUPTED,
		ItemID.XBOWS_CROSSBOW_DRAGON, ItemID.BH_XBOWS_CROSSBOW_DRAGON_CORRUPTED,
		ItemID.RUNE_THROWNAXE,
		ItemID.VESTAS_SPEAR, ItemID.VESTAS_SPEAR_BH, ItemID.VESTAS_SPEAR_BH_INACTIVE
	));

	private MultiTarget()
	{
	}

	/** Whether the weapon is a Venator bow: no longer a plain multi-target weapon, read from the arrows in the air. */
	static boolean isVenator(int weaponId)
	{
		return VENATOR_WEAPONS.contains(weaponId);
	}

	/**
	 * Whether this tick's attack may have hit several monsters.
	 *
	 * @param weaponId     the item in the weapon slot, or -1
	 * @param specialUsed  a special attack was used this tick or the last
	 * @param ancientBook  the player is on the Ancient spellbook (the only book with burst and barrage)
	 * @param magicDelta   this tick's Magic XP change
	 * @param hitpointsDelta this tick's Hitpoints XP change
	 * @param ks           the bonus steps still possible for the target
	 */
	static boolean isMultiTarget(int weaponId, boolean specialUsed, boolean ancientBook, int magicDelta,
		int hitpointsDelta, long ks)
	{
		return AOE_WEAPONS.contains(weaponId)
			|| (specialUsed && AOE_SPECIAL_WEAPONS.contains(weaponId))
			|| (ancientBook && burstPossible(magicDelta, hitpointsDelta, ks));
	}

	/**
	 * Whether the tick's Magic and Hitpoints XP together fit a burst or barrage: base XP plus 2 per damage (4/3 when
	 * casting defensively), the damage part times the bonus - and, in case the game multiplies the base too, the base
	 * times the bonus as well - for some damage and k the Hitpoints XP allows.
	 */
	static boolean burstPossible(int magicDelta, int hitpointsDelta, long ks)
	{
		if (magicDelta <= 0)
		{
			return false;
		}
		for (int d = 0; d <= XpToDamage.MAX_DAMAGE; d++)
		{
			for (int k = 0; k <= XpToDamage.MAX_K; k++)
			{
				if ((ks & (1L << k)) == 0 || !XpToDamage.consistent(hitpointsDelta, d, k))
				{
					continue;
				}
				for (int base : BURST_BASE_XP)
				{
					if (magicFits(magicDelta, base, d, k))
					{
						return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * Magic XP in tenths for a cast of {@code base} XP doing {@code damage}: per damage 20 tenths (offensive) or the
	 * Hitpoints rates (defensive), with the bonus on the damage part only or on the whole cast.
	 */
	private static boolean magicFits(int magicDelta, int base, int damage, int k)
	{
		final int[] perDamage = {
			20 * damage,
			XpToDamage.hitpointsTenths133(damage, 0),
			XpToDamage.hitpointsTenths40(damage, 0),
		};
		for (int plain : perDamage)
		{
			final long damagePart = (long) plain * (40 + k) / 40;
			final long whole = (base * 10L + plain) * (40 + k) / 40;
			if (XpToDamage.shows((int) (base * 10L + damagePart), magicDelta) || XpToDamage.shows((int) whole, magicDelta))
			{
				return true;
			}
		}
		return false;
	}
}
