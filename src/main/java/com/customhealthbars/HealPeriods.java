package com.customhealthbars;

import java.util.Map;
import java.util.TreeMap;

/**
 * What is learnt about each NPC id's healing speed: for every period (an index: 0 for "never heals", 10 to 200 for a
 * clock of that many ticks), how many lives of that monster type could not have had it. A period that two lives have
 * ruled out is no longer allowed. No client here, and it only holds plain numbers.
 *
 * <p>Choice: the indexes 1 to 9 are no period at all, so they are never allowed and never counted.
 */
final class HealPeriods
{
	/** The lives that must rule a period out before it is not allowed any more. */
	static final int LIVES_TO_RULE_OUT = 2;

	/** The most ids kept; past that a new id is not taken. */
	static final int MAX_IDS = 100;

	/** The flags of one id: index 0, then each period up to {@link NpcHp#MAX_PERIOD}. */
	static final int SIZE = NpcHp.MAX_PERIOD + 1;

	private final Map<Integer, byte[]> counts = new TreeMap<>();

	private static boolean isPeriod(int index)
	{
		return index == 0 || index >= NpcHp.MIN_PERIOD && index < SIZE;
	}

	/**
	 * The periods still allowed for the id (201 flags): null while the id has no count at all; from its first
	 * counted life on, an array (all true until a period reaches {@link #LIVES_TO_RULE_OUT} lives).
	 */
	boolean[] allowed(int npcId)
	{
		final byte[] each = counts.get(npcId);
		if (each == null)
		{
			return null;
		}
		final boolean[] flags = new boolean[SIZE];
		for (int i = 0; i < SIZE; i++)
		{
			flags[i] = isPeriod(i) && each[i] < LIVES_TO_RULE_OUT;
		}
		return flags;
	}

	/** One life's verdict (201 flags of the periods it rules out); true when a count changed. */
	boolean add(int npcId, boolean[] ruledOut)
	{
		byte[] each = counts.get(npcId);
		final boolean fresh = each == null;
		if (fresh)
		{
			if (counts.size() >= MAX_IDS)
			{
				return false;
			}
			each = new byte[SIZE];
		}
		boolean changed = false;
		for (int i = 0; i < SIZE && i < ruledOut.length; i++)
		{
			if (ruledOut[i] && isPeriod(i) && each[i] < LIVES_TO_RULE_OUT)
			{
				each[i]++;
				changed = true;
			}
		}
		if (changed && fresh)
		{
			counts.put(npcId, each);
		}
		return changed;
	}

	/** Everything learnt for the id goes; true when there was something. */
	boolean forget(int npcId)
	{
		return counts.remove(npcId) != null;
	}

	/** Compact text: {@code id:} and a digit (0 to 2) for index 0 and each of 10 to 200, comma separated. */
	String serialize()
	{
		final StringBuilder text = new StringBuilder();
		for (Map.Entry<Integer, byte[]> entry : counts.entrySet())
		{
			if (text.length() > 0)
			{
				text.append(',');
			}
			text.append(entry.getKey()).append(':');
			for (int i = 0; i < SIZE; i++)
			{
				if (isPeriod(i))
				{
					text.append((char) ('0' + entry.getValue()[i]));
				}
			}
		}
		return text.toString();
	}

	/** Reads {@link #serialize()}'s text; a damaged entry is skipped and null or empty text is an empty learner. */
	static HealPeriods parse(String text)
	{
		final HealPeriods periods = new HealPeriods();
		if (text == null || text.isEmpty())
		{
			return periods;
		}
		for (String part : text.split(","))
		{
			final int colon = part.indexOf(':');
			if (colon <= 0 || periods.counts.size() >= MAX_IDS)
			{
				continue;
			}
			final String digits = part.substring(colon + 1).trim();
			try
			{
				final int id = Integer.parseInt(part.substring(0, colon).trim());
				final byte[] each = new byte[SIZE];
				int at = 0;
				boolean any = false;
				for (int i = 0; i < SIZE; i++)
				{
					if (isPeriod(i))
					{
						final int digit = at < digits.length() ? digits.charAt(at) - '0' : -1;
						if (digit < 0 || digit > LIVES_TO_RULE_OUT)
						{
							throw new NumberFormatException("not a count");
						}
						each[i] = (byte) digit;
						any |= digit > 0;
						at++;
					}
				}
				if (any && at == digits.length())
				{
					periods.counts.put(id, each);
				}
			}
			catch (NumberFormatException e)
			{
				// a damaged entry is skipped; that id starts again
			}
		}
		return periods;
	}
}
