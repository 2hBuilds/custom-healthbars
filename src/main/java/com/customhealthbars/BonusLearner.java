package com.customhealthbars;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The bonus-XP steps k possible for each NPC id. The evidence is the player's own landed hits: each hit of known damage
 * next to the XP it gave removes every k that could not have produced that pair, starting from all of 0..60 (an
 * unknown bonus only under-estimates); a pair no k explains means a stray reading, and the evidence starts again. For an
 * id in the wiki's table the table decides, so the first hit is read exactly. Kept per NPC id: the bonus belongs to the
 * monster.
 *
 * <p>Choice: one stray hit never overrules what is believed. {@link #PROOF} clean hits in a row that all agree on another
 * bonus do, for the table's value and for a learnt one alike; one hit that fits clears the doubt. (Before 2026-12-22 one
 * hit was enough and nothing could undo it: Yama was read at 1.8 times his real damage for a whole fight.)
 */
final class BonusLearner
{
	/** The most ids kept; past that new ids are not learnt (about 20 characters each when saved). */
	static final int MAX_IDS = 4000;

	/** The clean hits in a row that must agree before what is believed about an id is replaced. */
	static final int PROOF = 5;

	/** Marks a saved id whose table value was overruled by proof; an older build skips such an entry. */
	private static final String PROVEN = "+";

	private final Map<Integer, Integer> table;
	private final Map<Integer, Long> masks = new TreeMap<>();
	/** The hits in a row that contradict what is believed about an id: {the k they agree on, how many}. Not saved. */
	private final Map<Integer, long[]> doubts = new TreeMap<>();

	/** A learner with no table: every id starts from all k. */
	BonusLearner()
	{
		this(Collections.emptyMap());
	}

	BonusLearner(Map<Integer, Integer> table)
	{
		this.table = table;
	}

	/** Whether the id's bonus is beyond the steps the plugin reads (k above 60): no kill shot is called on such a monster. */
	boolean beyondRange(int npcId)
	{
		final Integer k = table.get(npcId);
		return k != null && k > XpToDamage.MAX_K;
	}

	/** What the player's own hits allow for an id, as bits: every k until a hit says otherwise. */
	private long evidence(int npcId)
	{
		final Long mask = masks.get(npcId);
		return mask == null ? XpToDamage.ALL_KS : mask;
	}

	/** The table's k for an id as a bit, or 0 when the table has none the plugin reads. */
	private long tableBit(int npcId)
	{
		final Integer k = table.get(npcId);
		return k != null && k <= XpToDamage.MAX_K ? 1L << k : 0;
	}

	/** The k possible for an id, as bits: the table's k while the evidence allows it, else the evidence. */
	long mask(int npcId)
	{
		final long evidence = evidence(npcId);
		final long wiki = tableBit(npcId) & evidence;
		return wiki != 0 ? wiki : evidence;
	}

	/** The k still possible for an id. */
	Set<Integer> possible(int npcId)
	{
		final long mask = mask(npcId);
		final Set<Integer> ks = new TreeSet<>();
		for (int k = 0; k <= XpToDamage.MAX_K; k++)
		{
			if ((mask & (1L << k)) != 0)
			{
				ks.add(k);
			}
		}
		return ks;
	}

	/**
	 * One clean hit: the only hitsplat of the tick on a monster with one untouched attack on its way. Unlike
	 * {@link #narrow} it is told of a hit below what was read too, which is how a wrong bonus shows. True when what is
	 * believed about the id was replaced (worth saving).
	 */
	boolean clean(int npcId, int xpDelta, int landedDamage)
	{
		if (XpToDamage.anyConsistent(xpDelta, landedDamage, mask(npcId)))
		{
			doubts.remove(npcId);
			return false;
		}
		long ks = 0;
		for (int k = 0; k <= XpToDamage.MAX_K; k++)
		{
			if (XpToDamage.consistent(xpDelta, landedDamage, k))
			{
				ks |= 1L << k;
			}
		}
		if (ks == 0)
		{
			return false;
		}
		final long[] doubt = doubts.computeIfAbsent(npcId, id -> new long[]{XpToDamage.ALL_KS, 0});
		final boolean agrees = (doubt[0] & ks) != 0;
		doubt[0] = agrees ? doubt[0] & ks : ks;
		doubt[1] = agrees ? doubt[1] + 1 : 1;
		if (doubt[1] < PROOF)
		{
			return false;
		}
		doubts.remove(npcId);
		if ((doubt[0] & tableBit(npcId)) != 0)
		{
			masks.remove(npcId);
		}
		else if (masks.containsKey(npcId) || masks.size() < MAX_IDS)
		{
			masks.put(npcId, doubt[0]);
		}
		else
		{
			return false;
		}
		return true;
	}

	/** Adds one landed hit to the evidence; true when the evidence changed (worth saving). A table id needs proof. */
	boolean narrow(int npcId, int xpDelta, int landedDamage)
	{
		if ((mask(npcId) & tableBit(npcId)) != 0)
		{
			return false;
		}
		final long old = evidence(npcId);
		long next = 0;
		for (int k = 0; k <= XpToDamage.MAX_K; k++)
		{
			if ((old & (1L << k)) != 0 && XpToDamage.consistent(xpDelta, landedDamage, k))
			{
				next |= 1L << k;
			}
		}
		if (next == 0)
		{
			next = XpToDamage.ALL_KS;
		}
		if (next == old)
		{
			return false;
		}
		if (next == XpToDamage.ALL_KS)
		{
			masks.remove(npcId);
		}
		else if (masks.containsKey(npcId) || masks.size() < MAX_IDS)
		{
			masks.put(npcId, next);
		}
		else
		{
			return false;
		}
		return true;
	}

	/** Compact text: {@code id:mask} in hexadecimal, a table id's with a plus, comma separated, ids ascending. */
	String serialize()
	{
		final StringBuilder text = new StringBuilder();
		for (Map.Entry<Integer, Long> entry : masks.entrySet())
		{
			if (text.length() > 0)
			{
				text.append(',');
			}
			text.append(entry.getKey()).append(':').append(Long.toHexString(entry.getValue()));
			if (tableBit(entry.getKey()) != 0)
			{
				text.append(PROVEN);
			}
		}
		return text.toString();
	}

	/**
	 * Reads {@link #serialize()}'s text on top of a table; anything it cannot read is skipped, and so is an entry for a
	 * table id without its plus: a build before 2026-12-22 overruled the table on a single hit.
	 */
	static BonusLearner parse(String text, Map<Integer, Integer> table)
	{
		final BonusLearner learner = new BonusLearner(table);
		if (text == null || text.isEmpty())
		{
			return learner;
		}
		for (String part : text.split(","))
		{
			final int colon = part.indexOf(':');
			if (colon <= 0)
			{
				continue;
			}
			try
			{
				final int id = Integer.parseInt(part.substring(0, colon).trim());
				String bits = part.substring(colon + 1).trim();
				final boolean proven = bits.endsWith(PROVEN);
				if (learner.tableBit(id) != 0 && !proven)
				{
					continue;
				}
				bits = proven ? bits.substring(0, bits.length() - PROVEN.length()) : bits;
				final long mask = Long.parseUnsignedLong(bits, 16) & XpToDamage.ALL_KS;
				if (mask != 0 && mask != XpToDamage.ALL_KS && learner.masks.size() < MAX_IDS)
				{
					learner.masks.put(id, mask);
				}
			}
			catch (NumberFormatException e)
			{
				// a damaged entry is skipped; that id's evidence starts again
			}
		}
		return learner;
	}
}
