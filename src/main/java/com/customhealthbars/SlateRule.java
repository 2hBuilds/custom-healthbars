package com.customhealthbars;

/** When a monster is slated for death: the damage surely on its way reaches the most HP it can have. */
final class SlateRule
{
	private SlateRule()
	{
	}

	/**
	 * @param maxHp   the monster's max HP, null when RuneLite does not know it (never slated)
	 * @param lowSum  the low ends of its in-flight attacks, added up
	 * @param hpHigh  the highest HP it can have now
	 * @param blocked a guard rail or a setting keeps the plugin off here
	 */
	static boolean isSlated(Integer maxHp, int lowSum, int hpHigh, boolean blocked)
	{
		return !blocked && maxHp != null && maxHp > 0 && hpHigh >= 0 && lowSum >= hpHigh;
	}
}
