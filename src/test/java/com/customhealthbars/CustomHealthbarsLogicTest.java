package com.customhealthbars;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The frozen tests of the build prompt's section 7 that need no client: T1-T10, T12 (the world rule) and T13. The
 * XP a hit earns is simulated here on its own, from the measured rule (tenths of XP, 40/3 per damage, times
 * {@code 1 + k/40}, rounded down, on top of a carried 0-9 tenths), not from the plugin's code.
 */
public class CustomHealthbarsLogicTest
{
	private static int visibleXp(int damage, int k, int carry)
	{
		return (carry + damage * (40 + k) / 3) / 10;
	}

	private static Set<Integer> ks(int from, int to)
	{
		final Set<Integer> ks = new HashSet<>();
		for (int k = from; k <= to; k++)
		{
			ks.add(k);
		}
		return ks;
	}

	@Test
	public void t1TheBarGivesTheHpRange()
	{
		assertEquals(new HpRange(49, 51), HpRange.fromBar(15, 30, 100));
		assertEquals(new HpRange(1, 3), HpRange.fromBar(1, 30, 100));
		assertEquals(new HpRange(12, 12), HpRange.fromBar(12, 30, 30));
		assertEquals(new HpRange(145, 149), HpRange.fromBar(29, 30, 150));
		assertEquals(new HpRange(0, 0), HpRange.fromBar(0, 30, 100));
	}

	@Test
	public void t2WithNoBonusTheRangeHoldsTheDamageAndIsNarrow()
	{
		final Set<Integer> none = Collections.singleton(0);
		for (int d = 0; d <= 150; d++)
		{
			for (int carry = 0; carry <= 9; carry++)
			{
				final int xp = visibleXp(d, 0, carry);
				final DamageRange range = XpToDamage.range(xp, none);
				assertNotNull("d=" + d + " carry=" + carry, range);
				assertTrue("d=" + d + " carry=" + carry + " " + range, range.low <= d && d <= range.high);
				assertTrue("d=" + d + " " + range, range.high - range.low <= 2);
			}
		}
	}

	@Test
	public void t3AnUnknownBonusNeverOverEstimates()
	{
		final Set<Integer> unknown = ks(0, 60);
		for (int d = 1; d <= 150; d++)
		{
			for (int k = 0; k <= 20; k++)
			{
				for (int carry = 0; carry <= 9; carry++)
				{
					final DamageRange range = XpToDamage.range(visibleXp(d, k, carry), unknown);
					assertNotNull(range);
					assertTrue("d=" + d + " k=" + k + " carry=" + carry + " " + range, range.low <= d && d <= range.high);
				}
			}
		}
	}

	@Test
	public void t4TheLearnerFindsTheBonusFromFourHits()
	{
		final BonusLearner learner = new BonusLearner();
		final int npcId = 415;
		for (int d : new int[]{17, 23, 31, 44})
		{
			learner.narrow(npcId, visibleXp(d, 5, 3), d);
			assertTrue("after d=" + d + ": " + learner.possible(npcId), learner.possible(npcId).contains(5));
		}
		assertEquals(Collections.singleton(5), learner.possible(npcId));
	}

	@Test
	public void t5SlatedExactlyWhenTheDamageReachesTheHp()
	{
		final HpRange bar = HpRange.fromBar(12, 30, 30);
		assertEquals(new HpRange(12, 12), bar);
		assertTrue(slatedWith(30, bar, 12));
		assertFalse(slatedWith(30, bar, 11));
	}

	private static boolean slatedWith(int max, HpRange bar, int inFlight)
	{
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.attack(key, 100, max, 16, new DamageRange(inFlight, inFlight), 50, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		return tracker.refresh(key, bar, true, false, false, 50);
	}

	@Test
	public void t6AnUnknownMaxIsNeverSlated()
	{
		assertFalse(SlateRule.isSlated(null, 99, 0, false));
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.attack(key, 100, null, 132, new DamageRange(99, 99), 50, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		assertFalse(tracker.refresh(key, null, true, false, false, 50));
		assertFalse(tracker.refresh(key, null, true, true, false, 51));
	}

	@Test
	public void t7MultiTargetAttacksAreRecognised()
	{
		final long unknown = XpToDamage.ALL_KS;
		for (int chin : new int[]{ItemID.CHINCHOMPA_CAPTURED, ItemID.CHINCHOMPA_BIG_CAPTURED, ItemID.CHINCHOMPA_BLACK})
		{
			assertTrue(MultiTarget.isMultiTarget(chin, false, false, 0, 20, unknown));
		}
		assertTrue(MultiTarget.isVenator(ItemID.VENATOR_BOW));
		assertFalse(MultiTarget.isMultiTarget(ItemID.VENATOR_BOW, false, false, 0, 20, unknown));
		assertTrue(MultiTarget.isMultiTarget(ItemID.SCYTHE_OF_VITUR, false, false, 0, 20, unknown));
		for (int d = 1; d <= 60; d++)
		{
			final int hitpoints = visibleXp(d, 0, 0);
			assertTrue("ice barrage d=" + d,
				MultiTarget.isMultiTarget(-1, false, true, 52 + 2 * d, hitpoints, 1L));
			assertTrue("ice barrage d=" + d + " unknown bonus",
				MultiTarget.isMultiTarget(-1, false, true, 52 + 2 * d, hitpoints, unknown));
		}
		// a magic shortbow, no special: single target
		assertFalse(MultiTarget.isMultiTarget(ItemID.MAGIC_SHORTBOW, false, false, 0, 20, unknown));
		// the dragon crossbow is single-target except for its special attack
		assertFalse(MultiTarget.isMultiTarget(ItemID.XBOWS_CROSSBOW_DRAGON, false, false, 0, 20, unknown));
		assertTrue(MultiTarget.isMultiTarget(ItemID.XBOWS_CROSSBOW_DRAGON, true, false, 0, 20, unknown));
		// a powered staff on the Ancient book: Magic XP is 2 per damage with no base, so not a burst
		assertFalse(MultiTarget.isMultiTarget(-1, false, true, 2 * 15, visibleXp(15, 0, 0), 1L));
	}

	private static void total(int hitpointsXp, int states, int k, int hits, int low, int high)
	{
		assertEquals("low of " + hitpointsXp + " in " + hits, low, MultiHit.lowTotal(hitpointsXp, states, k));
		assertEquals("high of " + hitpointsXp + " in " + hits, high, MultiHit.highTotal(hitpointsXp, states, k, hits));
	}

	@Test
	public void theTotalOfSeveralHitsIsBoundedByTheHitpointsXp()
	{
		// recorded casts and a shot: totals 93, 20, 15, 33 and 11
		total(124, XpCarry.ALL, 0, 4, 93, 93);
		total(27, XpCarry.ALL, 0, 3, 20, 21);
		total(20, XpCarry.ALL, 0, 3, 15, 15);
		total(44, XpCarry.ALL, 0, 2, 33, 33);
		total(14, XpCarry.ALL, 0, 3, 10, 11);
		total(5, XpCarry.ALL, 1, 3, 3, 4);
		// the leftover known to be 0
		total(28, 1, 0, 1, 21, 21);
	}

	@Test
	public void theExactTotalOnlyWhenItDivides()
	{
		assertEquals(93, MultiHit.exactTotal(238, 52, 2));
		assertEquals(21, MultiHit.exactTotal(94, 52, 2));
		assertEquals(11, MultiHit.exactTotal(44, 0, 4));
		assertEquals(-1, MultiHit.exactTotal(17, 0, 4));
		assertEquals(-1, MultiHit.exactTotal(53, 52, 2));
		assertEquals(-1, MultiHit.exactTotal(50, 52, 2));
	}

	@Test
	public void sureDamageIsTheTotalLessWhatTheOthersCanTake()
	{
		final int[] ab = {0, 1};
		assertEquals(-7, MultiHit.sure(33, ab, new int[]{10, 40}, 0));
		assertEquals(23, MultiHit.sure(33, ab, new int[]{10, 40}, 1));
		final int[] aba = {0, 1, 0};
		assertTrue(MultiHit.sure(11, aba, new int[]{130, 130}, 0) < 0);
		assertTrue(MultiHit.sure(11, aba, new int[]{130, 130}, 1) < 0);
		assertEquals(6, MultiHit.sure(11, aba, new int[]{6, 5}, 0));
		assertEquals(-1, MultiHit.sure(11, aba, new int[]{6, 5}, 1));
		assertEquals(MultiHit.NONE, MultiHit.sure(11, aba, new int[]{6, -1}, 0));
	}

	@Test
	public void theMagicXpHasToFitAnIceBarrage()
	{
		assertTrue(MultiHit.fitsIceBarrage(238, 93, 93, 0));
		// a powered staff's XP, a blood barrage's and an ice blitz's
		assertFalse(MultiHit.fitsIceBarrage(42, 21, 21, 0));
		assertFalse(MultiHit.fitsIceBarrage(93, 21, 21, 0));
		assertFalse(MultiHit.fitsIceBarrage(88, 21, 21, 0));
		// bonus 1: the bonus on the damage only, or on the whole cast
		assertTrue(MultiHit.fitsIceBarrage(93, 20, 20, 1));
		assertTrue(MultiHit.fitsIceBarrage(94, 20, 20, 1));
	}

	@Test
	public void aQuietEntryNeverTeachesAndIsNeverOdd()
	{
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.attackSure(key, 100, 50, new DamageRange(6, 6), 100);
		final DamageTracker.Hit more = tracker.ownHit(key, 100, 50, 9, 102);
		assertFalse(more.landing.odd);
		assertEquals(null, more.landing.settled);

		final long other = DamageTracker.key(-1, 8);
		tracker.attackSure(other, 100, 50, new DamageRange(20, 20), 100);
		final InFlight flight = tracker.get(other).flight;
		assertEquals(20, flight.lowSum());
		final DamageTracker.Hit first = tracker.ownHit(other, 100, 50, 12, 102);
		assertFalse(first.landing.odd);
		assertEquals(null, first.landing.settled);
		assertEquals(8, flight.lowSum());
		final DamageTracker.Hit second = tracker.ownHit(other, 100, 50, 8, 103);
		assertFalse(second.landing.odd);
		assertEquals(null, second.landing.settled);
		assertEquals(0, flight.lowSum());
	}

	@Test
	public void t8OwnHitsplatsUseTheEntryUp()
	{
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.attack(key, 100, 50, 16, new DamageRange(12, 12), 100, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		tracker.ownHit(key, 100, 50, 7, 102);
		tracker.refresh(key, HpRange.fromBar(-1, 30, 50), false, false, false, 102);
		assertFalse(tracker.get(key).flight.isEmpty());
		assertEquals(5, tracker.get(key).lowSum);
		tracker.ownHit(key, 100, 50, 5, 103);
		tracker.refresh(key, HpRange.fromBar(-1, 30, 50), false, false, false, 103);
		assertTrue(tracker.get(key).flight.isEmpty());
		assertEquals(0, tracker.get(key).lowSum);
	}

	@Test
	public void t9AnEntryWithNoHitsplatIsDroppedAndTheMarkReverts()
	{
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		final HpRange bar = HpRange.fromBar(12, 30, 30);
		tracker.attack(key, 100, 30, 16, new DamageRange(12, 12), 100, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		assertTrue(tracker.refresh(key, bar, true, false, false, 100));
		assertTrue(tracker.refresh(key, bar, true, false, false, 107));
		assertFalse(tracker.get(key).flight.isEmpty());
		tracker.refresh(key, bar, true, false, false, 108);
		assertTrue("dropped at 108", tracker.get(key).flight.isEmpty());
		boolean slated = true;
		for (int tick = 108; tick <= 113; tick++)
		{
			slated = tracker.refresh(key, bar, true, false, false, tick);
		}
		assertFalse("reverted by 113", slated);
	}

	@Test
	public void t10AHealRaisesTheHpAgain()
	{
		final NpcHp hp = new NpcHp(30, 0);
		hp.damage(18, 0);
		assertEquals(12, hp.high(0));
		hp.heal(5, 0);
		assertEquals(17, hp.high(0));

		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.ownHit(key, 100, 30, 18, 10);
		tracker.heal(key, 5, 10);
		tracker.attack(key, 100, 30, 16, new DamageRange(12, 12), 15, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		assertFalse(tracker.refresh(key, HpRange.fromBar(-1, 30, 30), false, false, false, 15));
		assertEquals(17, tracker.get(key).hpHigh);
	}

	@Test
	public void t12SeasonalDeadmanAndTournamentWorldsAreOff()
	{
		assertTrue(Guards.worldBlocked(EnumSet.of(WorldType.SEASONAL, WorldType.MEMBERS)));
		assertTrue(Guards.worldBlocked(EnumSet.of(WorldType.DEADMAN)));
		assertTrue(Guards.worldBlocked(EnumSet.of(WorldType.TOURNAMENT_WORLD)));
		assertFalse(Guards.worldBlocked(EnumSet.of(WorldType.MEMBERS)));
		assertFalse(Guards.active(EnumSet.of(WorldType.SEASONAL), false, false, true, true));
		assertFalse(SlateRule.isSlated(30, 99, 1, true));
	}

	@Test
	public void guardsInstancesAndTheBossBarAreOffByDefault()
	{
		final EnumSet<WorldType> normal = EnumSet.of(WorldType.MEMBERS);
		assertTrue(Guards.active(normal, false, false, false, false));
		assertFalse(Guards.active(normal, true, false, false, false));
		assertTrue(Guards.active(normal, true, false, true, false));
		assertFalse(Guards.active(normal, false, true, false, false));
		assertTrue(Guards.active(normal, false, true, false, true));
	}

	@Test
	public void anExactReadingReplacesWhateverWasCounted()
	{
		final NpcHp hp = new NpcHp(2500, 0);
		hp.damage(1000, 5);
		hp.read(new HpRange(700, 715), 10);
		assertEquals("damage nobody saw: the bar's highest", 715, hp.high(10));
		hp.exact(703, 11);
		assertEquals(703, hp.high(11));
		assertEquals("and while an attack flies", 703, hp.high(11 + NpcHp.LANDS_WITHIN));
		assertEquals(703, hp.low(11));
		hp.exact(710, 12);
		assertEquals("up as well as down", 710, hp.high(12));
		hp.damage(10, 13);
		assertEquals(700, hp.high(13));
		hp.exact(2500, 14);
		assertEquals(2500, hp.high(14));
		assertEquals("such a life teaches nothing about healing", null, hp.verdict(14));
	}

	@Test
	public void t13TheLearnerSurvivesSavingAndReading()
	{
		final BonusLearner learner = new BonusLearner();
		for (int d : new int[]{17, 23, 31, 44})
		{
			learner.narrow(415, visibleXp(d, 5, 3), d);
		}
		learner.narrow(7792, visibleXp(20, 0, 0), 20);
		learner.narrow(9, visibleXp(40, 12, 6), 40);
		final BonusLearner read = BonusLearner.parse(learner.serialize(), Collections.emptyMap());
		for (int id : new int[]{415, 7792, 9, 1234})
		{
			assertEquals("id " + id, learner.possible(id), read.possible(id));
		}
		assertEquals(learner.serialize(), read.serialize());
		assertEquals(ks(0, 60), BonusLearner.parse("garbage,12:zz,:5", Collections.emptyMap()).possible(12));
	}

	@Test
	public void aContradictionStartsTheIdAgainFromEveryBonus()
	{
		final BonusLearner learner = new BonusLearner();
		learner.narrow(1, visibleXp(40, 0, 0), 40);
		assertFalse(learner.possible(1).contains(30));
		learner.narrow(1, visibleXp(40, 40, 0), 40);
		assertEquals(ks(0, 60), learner.possible(1));
	}

	@Test
	public void aMeleeHitLandingOnItsOwnXpTickIsNotCountedTwice()
	{
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.ownHit(key, 100, 30, 12, 40);
		tracker.attack(key, 100, 30, 16, new DamageRange(12, 13), 40, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		assertTrue(tracker.get(key).flight.isEmpty());
		tracker.ownHit(key, 100, 30, 12, 44);
		tracker.attack(key, 100, 30, 16, new DamageRange(12, 13), 44, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		assertFalse(tracker.refresh(key, HpRange.fromBar(7, 30, 30), true, false, false, 44));
	}

	@Test
	public void reviewABarrageIsSeenEvenIfTheBonusMultipliesTheSpellsBaseXp()
	{
		// k = 5 learnt; ice barrage hitting for 30 in all, the whole cast times 1.125
		final long k5 = 1L << 5;
		final int hitpoints = visibleXp(30, 5, 0);
		final int magic = (int) Math.floor((52 + 2 * 30) * 1.125);
		assertTrue(MultiTarget.isMultiTarget(-1, false, true, magic, hitpoints, k5));
	}

	@Test
	public void reviewAMaxThatArrivesAfterTheFirstSightingIsTaken()
	{
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.ownHit(key, 100, null, 0, 10);
		tracker.attack(key, 100, 12, 16, new DamageRange(12, 12), 11, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		assertTrue(tracker.refresh(key, HpRange.fromBar(-1, 30, 12), false, false, false, 11));
	}

	@Test
	public void theWikiTableReadsTheFirstHitExactly()
	{
		final Map<Integer, Integer> table = BonusTable.parse("# comment\n3029 0\n239 3\nbad line\n9 x\n");
		assertEquals(2, table.size());
		final BonusLearner learner = new BonusLearner(table);
		assertEquals(Collections.singleton(0), learner.possible(3029));
		assertEquals(Collections.singleton(3), learner.possible(239));
		assertEquals(ks(0, 60), learner.possible(12345));
		// a goblin one-shot: 5 damage, the first hit on the type, is read as exactly 5
		final DamageRange first = XpToDamage.range(visibleXp(5, 0, 4), learner.possible(3029));
		assertEquals(5, first.low);
	}

	@Test
	public void aWrongWikiValueIsDisprovedAndLearntAgain()
	{
		final Map<Integer, Integer> table = new HashMap<>();
		table.put(77, 0);
		final BonusLearner learner = new BonusLearner(table);
		// the monster really has k = 8 (x1.2): a 40 hit does not fit k = 0, but one hit proves nothing
		assertFalse(learner.narrow(77, visibleXp(40, 8, 0), 40));
		for (int hit = 1; hit < BonusLearner.PROOF; hit++)
		{
			assertFalse(learner.clean(77, visibleXp(40, 8, 0), 40));
			assertEquals("after " + hit, Collections.singleton(0), learner.possible(77));
		}
		assertTrue(learner.clean(77, visibleXp(40, 8, 0), 40));
		assertFalse("the table's value is ruled out", learner.possible(77).contains(0));
		assertTrue(learner.possible(77).contains(8));
		final BonusLearner read = BonusLearner.parse(learner.serialize(), table);
		assertEquals("the disproof survives saving", learner.possible(77), read.possible(77));
		for (int d : new int[]{17, 23, 31, 44, 52})
		{
			learner.narrow(77, visibleXp(d, 8, 3), d);
		}
		assertTrue(learner.possible(77).contains(8));
		assertFalse(learner.possible(77).contains(0));
	}

	@Test
	public void aSavedGuessFromAnOlderBuildNeverOverrulesTheTable()
	{
		// what the user's client held on 2026-12-22: Yama "no bonus", against the table's 82.5 %
		final Map<Integer, Integer> table = new HashMap<>();
		table.put(14176, 33);
		final BonusLearner learner = BonusLearner.parse("14176:1,14179:1", table);
		assertEquals(Collections.singleton(33), learner.possible(14176));
		assertEquals("an id the table lacks keeps what was learnt", Collections.singleton(0), learner.possible(14179));
		assertEquals("the next save drops it", "14179:1", learner.serialize());
	}

	@Test
	public void strayHitsThatDisagreeOrAreBrokenByAGoodOneProveNothing()
	{
		final Map<Integer, Integer> table = new HashMap<>();
		table.put(77, 33);
		final BonusLearner learner = new BonusLearner(table);
		for (int round = 0; round < 3; round++)
		{
			for (int hit = 1; hit < BonusLearner.PROOF; hit++)
			{
				assertFalse(learner.clean(77, visibleXp(40, 0, 0), 40));
			}
			assertFalse("a hit that fits clears the doubt", learner.clean(77, visibleXp(40, 33, 0), 40));
		}
		for (int hit = 0; hit < 4 * BonusLearner.PROOF; hit++)
		{
			assertFalse(learner.clean(77, visibleXp(40, hit % 2 == 0 ? 0 : 60, 0), 40));
		}
		assertEquals(Collections.singleton(33), learner.possible(77));
	}

	@Test
	public void aWrongLearntBonusIsUnlearntFromHitsBelowWhatWasRead()
	{
		// believed "no bonus", really x1.825: every hit lands far below the reading, so nothing ever settles
		final BonusLearner learner = BonusLearner.parse("77:1", Collections.emptyMap());
		int hits = 0;
		for (int d : new int[]{18, 38, 57, 42, 19})
		{
			assertEquals("before hit " + hits, Collections.singleton(0), learner.possible(77));
			assertEquals(++hits == BonusLearner.PROOF, learner.clean(77, visibleXp(d, 33, 4), d));
		}
		assertTrue(learner.possible(77).contains(33));
		assertFalse(learner.possible(77).contains(0));
	}

	@Test
	public void aProvenBonusGivesWayToTheTableWhenHitsFitTheTableAgain()
	{
		final Map<Integer, Integer> table = new HashMap<>();
		table.put(77, 33);
		final BonusLearner learner = BonusLearner.parse("77:1+", table);
		assertEquals("proven, so kept", Collections.singleton(0), learner.possible(77));
		assertEquals("77:1+", learner.serialize());
		for (int hit = 0; hit < BonusLearner.PROOF; hit++)
		{
			learner.clean(77, visibleXp(40, 33, 0), 40);
		}
		assertEquals(Collections.singleton(33), learner.possible(77));
		assertEquals("", learner.serialize());
	}

	@Test
	public void theOnlyAttackIsNamedWhateverItsNumber()
	{
		final InFlight flight = new InFlight();
		flight.add(new DamageRange(33, 33), 10, 44, 1L, XpCarry.ALL, 1, true);
		final InFlight.Landing low = flight.land(18);
		assertEquals("below what was read: not settled", null, low.settled);
		assertEquals("but it is the one attack", 44, low.only.xpDelta);
		assertEquals("a second hit on it is not", null, flight.land(5).only);
	}

	@Test
	public void oldVagueLearningNoLongerOverridesTheTable()
	{
		// the first build saved goblins as "0, 1 or 2": that agrees with the table's 0, so 0 it is
		final Map<Integer, Integer> table = new HashMap<>();
		table.put(3029, 0);
		table.put(3030, 0);
		final BonusLearner learner = BonusLearner.parse("3029:7,3030:1ff", table);
		assertEquals(Collections.singleton(0), learner.possible(3029));
		assertEquals(Collections.singleton(0), learner.possible(3030));
	}

	@Test
	public void followingTheTenthsReadsEveryHitExactlyOnceCalibrated()
	{
		final int[] hits = {2, 3, 1, 4, 2, 5, 3, 1, 2, 4, 5, 1, 3, 2, 4, 1, 5, 2, 3, 4, 1, 2, 5, 3, 4, 2, 1, 3, 5, 4};
		for (int startCarry = 0; startCarry <= 9; startCarry++)
		{
			int carry = startCarry;
			int states = XpCarry.ALL;
			int exact = 0;
			for (int i = 0; i < hits.length; i++)
			{
				final int d = hits[i];
				final int tenths = XpToDamage.hitpointsTenths40(d, 0);
				final int visible = (carry + tenths) / 10;
				carry = (carry + tenths) % 10;
				final DamageRange range = XpCarry.range(visible, 1L, states, 0, 0);
				assertTrue("never wrong: hit " + i, range.low <= d && d <= range.high);
				if (i >= 10)
				{
					assertEquals("exact once calibrated: carry=" + startCarry + " hit " + i, range.low, range.high);
					exact++;
				}
				states = XpCarry.settle(states, visible, 1L, d);
				assertTrue(states != 0);
			}
			assertEquals(hits.length - 10, exact);
		}
	}

	@Test
	public void oneHitpointsFormula()
	{
		// 399 tenths was the 13.3 model: 30 damage is exactly 400 tenths, so 39 is no reading of it
		assertTrue(XpToDamage.consistent(40, 30, 0));
		assertFalse(XpToDamage.consistent(39, 30, 0));
		final DamageRange range = XpToDamage.range(27, Collections.singleton(0));
		assertEquals(20, range.low);
		assertEquals(20, range.high);
		assertEquals(1023, XpCarry.ALL);
	}

	@Test
	public void theFireGiantRunFollowsTheTenths()
	{
		// recording 3, a bonus-1 fire giant: the damages and the Hitpoints XP each hit gave
		final int[] damages = {3, 8, 19, 3, 18, 19, 15, 14, 4, 7, 9, 4, 20, 3, 6, 4};
		final int[] gains = {4, 11, 26, 4, 24, 26, 21, 19, 5, 10, 12, 5, 28, 4, 8, 5};
		final long ks = 1L << 1;
		int states = XpCarry.ALL;
		for (int i = 0; i < damages.length; i++)
		{
			final DamageRange range = XpCarry.range(gains[i], ks, states, 0, 0);
			assertTrue("hit " + i + " " + range, range.low <= damages[i] && damages[i] <= range.high);
			if (i == 4)
			{
				assertEquals(new DamageRange(17, 18), range);
				// its Strength XP (74) tells the two apart
				assertEquals(new DamageRange(18, 18), XpCarry.range(24, ks, states, 74, 0));
			}
			else
			{
				assertEquals("hit " + i + " " + range, range.low, range.high);
			}
			states = XpCarry.settle(states, gains[i], ks, damages[i]);
			assertTrue("hit " + i, states != 0);
		}
		assertEquals(768, states);
	}

	@Test
	public void poisonAndOtherPlayersHitsComeOffTheHp()
	{
		// the recorded fire giant #5570 (150 HP): 137 of own damage, then two poison hitsplats of 6, then a hit read as 1
		assertTrue(poisonedGiantIsSlated(true));
		assertFalse(poisonedGiantIsSlated(false));
		final DamageTracker tracker = new DamageTracker();
		tracker.otherDamage(DamageTracker.key(-1, 99), 6, 10);
		assertTrue(tracker.get(DamageTracker.key(-1, 99)) == null);
	}

	private static boolean poisonedGiantIsSlated(boolean withPoison)
	{
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		int tick = 10;
		for (int amount : new int[]{40, 40, 40, 17})
		{
			tracker.ownHit(key, 2078, 150, amount, tick);
			tick++;
		}
		tick++;
		if (withPoison)
		{
			tracker.otherDamage(key, 6, tick);
			tracker.otherDamage(key, 6, tick);
		}
		tracker.attack(key, 2078, 150, 1, new DamageRange(1, 1), tick, XpToDamage.ALL_KS, XpCarry.ALL, 0);
		return tracker.refresh(key, null, false, false, false, tick);
	}

	@Test
	public void aSpellsBaseXpIsNeverReadAsABiggerStaffHit()
	{
		// every combat spell's base XP, in tenths: strikes to surges, Ancients, god spells, Iban, dart, crumble undead
		final int[] bases = {55, 75, 95, 115, 135, 165, 195, 225, 245, 255, 285, 300, 315, 345, 350, 360, 370, 375, 390,
			400, 420, 425, 430, 440, 450, 460, 480, 490, 500, 510, 520};
		for (int base : bases)
		{
			for (int k = 0; k <= 20; k++)
			{
				final long ks = 1L << k;
				for (int d = 0; d <= 40; d++)
				{
					final int damagePart = 20 * d * (40 + k) / 40;
					final int[] magicTenths = {base + damagePart, (base + 20 * d) * (40 + k) / 40};
					for (int hpCarry = 0; hpCarry <= 9; hpCarry++)
					{
						final int hp = (hpCarry + XpToDamage.hitpointsTenths40(d, k)) / 10;
						for (int tenths : magicTenths)
						{
							for (int magicCarry = 0; magicCarry <= 9; magicCarry++)
							{
								final DamageRange range = XpCarry.range(hp, ks, XpCarry.ALL, 0, (magicCarry + tenths) / 10);
								assertTrue("base " + base + " k " + k + " d " + d + ": " + range,
									range == null || range.low <= d);
							}
						}
					}
				}
			}
		}
	}

	@Test
	public void aKillingHitIsFlaggedAndASecondHitsplatIsOdd()
	{
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.attack(key, 100, 5, 7, new DamageRange(5, 5), 10, 1L, XpCarry.ALL, 1);
		final DamageTracker.Hit kill = tracker.ownHit(key, 100, 5, 5, 11);
		assertTrue(kill.killing);
		assertNotNull(kill.landing.settled);

		final DamageTracker two = new DamageTracker();
		two.attack(key, 100, 50, 26, new DamageRange(20, 20), 10, 1L, XpCarry.ALL, 1);
		final DamageTracker.Hit first = two.ownHit(key, 100, 50, 12, 11);
		assertFalse(first.killing);
		assertFalse(first.landing.odd);
		assertTrue("a second hitsplat on one attack", two.ownHit(key, 100, 50, 8, 11).landing.odd);
	}

	@Test
	public void aBonusBeyondTheStepsReadIsNeverMarked()
	{
		final Map<Integer, Integer> table = new HashMap<>();
		table.put(5, 120);
		assertTrue(new BonusLearner(table).beyondRange(5));
		assertFalse(new BonusLearner(table).beyondRange(6));
	}

	@Test
	public void theShippedTableLoadsWithKnownMonsters()
	{
		final Map<Integer, Integer> table = BonusTable.load();
		assertTrue("ids: " + table.size(), table.size() > 3000);
		assertEquals(Integer.valueOf(3), table.get(239));
		assertEquals(Integer.valueOf(0), table.get(3029));
		assertEquals(Integer.valueOf(0), table.get(415));
	}

	// ---- lot 3: the healing clock ----

	/** The row of a recorded life: its ticks, the player's own damage, other damage and the bar's ratio. */
	private static int[][] life(int recording, int index, int firstTick)
	{
		for (int[][] each : RecordedLives.LIVES)
		{
			if (each[0][0] == recording && each[0][1] == index && each[1][0] == firstTick)
			{
				return each;
			}
		}
		throw new AssertionError("no such life " + recording + " " + index + " " + firstTick);
	}

	/** Feeds one row the way the plugin is told it: the damage, then the bar's reading when there is one. */
	private static void feed(NpcHp hp, int[] row, int max)
	{
		if (row[1] + row[2] > 0)
		{
			hp.damage(row[1] + row[2], row[0]);
		}
		if (row[3] > 0)
		{
			hp.read(HpRange.fromBar(row[3], 30, max), row[0]);
		}
	}

	/** The life's rows up to {@code upTo} (inclusive) fed to a new tracking. */
	private static NpcHp fed(int[][] life, int upTo)
	{
		final NpcHp hp = new NpcHp(life[0][2], life[1][0]);
		for (int i = 1; i < life.length && life[i][0] <= upTo; i++)
		{
			feed(hp, life[i], life[0][2]);
		}
		return hp;
	}

	@Test
	public void aMonsterNeverHitHasNothingToHeal()
	{
		final NpcHp hp = new NpcHp(30, 0);
		assertEquals(30, hp.high(500));
		assertEquals(30, hp.low(500));
		assertFalse(hp.hasReading());
		hp.damage(18, 10);
		assertEquals(12, hp.high(10));
		assertEquals(12, hp.low(10));
	}

	@Test
	public void theChanceOfAnUnseenHealGrowsWithTheTicks()
	{
		final NpcHp hp = new NpcHp(100, 0);
		hp.damage(60, 0);
		assertEquals(40, hp.high(9));
		assertEquals(41, hp.high(10));
		assertEquals(41, hp.high(55));
		assertEquals(42, hp.high(56));
		assertEquals(50, hp.high(401));
		assertEquals(51, hp.high(402));
		assertEquals(40, hp.low(300));
	}

	@Test
	public void aBarAtTheCountProvesNoHealYet()
	{
		final NpcHp hp = new NpcHp(30, 0);
		hp.damage(18, 0);
		hp.read(new HpRange(12, 12), 50);
		assertEquals(12, hp.high(59));
		assertEquals(13, hp.high(60));
		assertEquals(13, hp.high(162));
		assertEquals(14, hp.high(163));
	}

	@Test
	public void aBarAboveTheCountProvesAHeal()
	{
		final NpcHp hp = new NpcHp(30, 0);
		hp.damage(18, 0);
		hp.read(new HpRange(13, 13), 40);
		assertEquals(13, hp.high(40));
		assertEquals(13, hp.high(56));
		assertEquals(14, hp.high(57));
		assertEquals(13, hp.low(57));
	}

	@Test
	public void damageNobodySawRestartsTheClock()
	{
		final NpcHp hp = new NpcHp(30, 0);
		hp.damage(5, 0);
		hp.read(new HpRange(10, 10), 20);
		assertEquals(10, hp.high(24));
		assertEquals(10, hp.high(29));
		assertEquals(11, hp.high(30));
	}

	@Test
	public void healingNoClockAllowsIsNeverRead()
	{
		final NpcHp hp = new NpcHp(30, 0);
		hp.damage(18, 0);
		hp.read(new HpRange(12, 12), 5);
		hp.read(new HpRange(20, 20), 8);
		assertEquals(30, hp.high(12));
		assertEquals(0, hp.low(12));
		hp.quiet(58);
		assertEquals(30, hp.high(58));
		assertEquals(0, hp.low(58));
		hp.quiet(59);
		assertEquals(30, hp.low(59));
		assertFalse(hp.hasReading());
		hp.damage(10, 60);
		assertEquals(20, hp.high(60));
	}

	@Test
	public void aGiantWhoseSpeedIsNotKnownIsHeld()
	{
		// your session: a 111-HP fire giant first hit at tick 350, hit down to a count of 9; its bar at tick 412 says
		// 10-11. It healed 1 HP unseen, or 2: two heals in 62 ticks cannot be ruled out without its healing speed
		final NpcHp hp = new NpcHp(111, 350);
		hp.damage(102, 350);
		hp.read(new HpRange(10, 11), 412);
		assertEquals(10, hp.low(412));
		assertEquals(11, hp.high(416));
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 7);
		tracker.ownHit(key, 2080, 111, 102, 350);
		tracker.attack(key, 2080, 111, 14, new DamageRange(10, 10), 412, 1L, XpCarry.ALL, 1);
		assertFalse("held", tracker.refresh(key, new HpRange(10, 11), true, false, false, 412));
	}

	@Test
	public void theFireGiantOfTick895IsHeld()
	{
		// recording 3, fire giant 5573 (150 HP): it regenerated 1 HP unseen, so the 7 left it at 1 HP, not dead
		final int[][] giant = life(3, 5573, 808);
		assertEquals(8, fed(giant, 895).high(899));
		assertEquals(7, fed(giant, 895).low(895));
		assertEquals(1, fed(giant, 899).high(903));
	}

	@Test
	public void theDustDevilOfTick1449IsHeld()
	{
		// recording 2, dust devil 6428 (130 HP): it regenerated 2 HP unseen, so the punch of 2 left it at 1 HP
		final int[][] devil = life(2, 6428, 1332);
		assertEquals(3, fed(devil, 1449).high(1453));
		assertEquals(1, fed(devil, 1453).high(1457));
	}

	@Test
	public void killsTheBarPinsAreStillRead()
	{
		assertEquals(21, fed(life(1, 5557, 394), 563).high(567));
		assertEquals(6, fed(life(3, 5570, 384), 443).high(447));
		assertEquals(4, fed(life(1, 24415, 810), 817).high(821));
		assertEquals(9, fed(life(3, 5571, 112), 183).high(187));
	}

	@Test
	public void noRecordedHitIsEverMarkedWrong()
	{
		int killsMarked = 0;
		int killsHeld = 0;
		int othersAsked = 0;
		int othersMarked = 0;
		for (int[][] life : RecordedLives.LIVES)
		{
			final int max = life[0][2];
			final NpcHp hp = new NpcHp(max, life[1][0]);
			boolean damaged = false;
			for (int i = 1; i < life.length; i++)
			{
				final int[] row = life[i];
				if (row[1] > 0 && damaged)
				{
					final boolean marked = row[1] >= hp.high(row[0] + 3);
					if (i == life.length - 1)
					{
						killsMarked += marked ? 1 : 0;
						killsHeld += marked ? 0 : 1;
					}
					else
					{
						othersAsked++;
						othersMarked += marked ? 1 : 0;
					}
				}
				feed(hp, row, max);
				damaged |= row[1] + row[2] > 0;
				if (row[3] > 0)
				{
					assertTrue("unreadable at " + row[0] + " in life " + life[0][1], hp.low(row[0]) >= 1);
				}
			}
		}
		assertEquals(19, killsMarked);
		assertEquals(16, killsHeld);
		assertEquals(347, othersAsked);
		assertEquals(0, othersMarked);
	}

	/** A verdict of lot 5 as flags: the periods from..to (inclusive) ruled out, plus index 0 when asked. */
	private static boolean[] ruling(boolean zero, int from, int to)
	{
		final boolean[] flags = new boolean[HealPeriods.SIZE];
		flags[0] = zero;
		for (int i = from; i <= to; i++)
		{
			flags[i] = true;
		}
		return flags;
	}

	/** Asserts that exactly the given range (and index 0 when {@code zero}) is true among 0 and 10 to 200. */
	private static void assertOnly(String what, boolean[] flags, boolean zero, int from, int to)
	{
		assertEquals(what + " [0]", zero, flags[0]);
		for (int i = NpcHp.MIN_PERIOD; i <= NpcHp.MAX_PERIOD; i++)
		{
			assertEquals(what + " [" + i + "]", i >= from && i <= to, flags[i]);
		}
	}

	@Test
	public void twoLivesRuleAPeriodOut()
	{
		final HealPeriods periods = new HealPeriods();
		assertEquals(null, periods.allowed(5));
		assertTrue(periods.add(5, ruling(false, 10, 49)));
		assertTrue(periods.allowed(5)[30]);
		assertTrue(periods.add(5, ruling(false, 10, 59)));
		final boolean[] two = periods.allowed(5);
		assertFalse(two[30]);
		assertTrue(two[55]);
		assertTrue(two[0]);
		assertTrue(two[100]);
		assertTrue(periods.add(5, ruling(false, 10, 59)));
		assertFalse(periods.allowed(5)[55]);
		assertEquals(null, periods.allowed(6));
		assertTrue(periods.forget(5));
		assertEquals(null, periods.allowed(5));
		assertFalse(periods.forget(5));
	}

	@Test
	public void whatIsLearntSurvivesSavingAndLoading()
	{
		final HealPeriods periods = new HealPeriods();
		periods.add(5, ruling(false, 10, 49));
		periods.add(5, ruling(false, 10, 59));
		final String text = periods.serialize();
		assertTrue(text.startsWith("5:"));
		assertEquals(2 + 192, text.length());
		assertTrue(text.substring(2).matches("[0-2]{192}"));
		final boolean[] before = periods.allowed(5);
		final boolean[] after = HealPeriods.parse(text).allowed(5);
		for (int i = 0; i < HealPeriods.SIZE; i++)
		{
			assertEquals("index " + i, before[i], after[i]);
		}
		assertEquals(null, HealPeriods.parse(null).allowed(5));
		assertEquals("", HealPeriods.parse("").serialize());
		assertEquals("", HealPeriods.parse("x:12,7:abc,,9:").serialize());
		final HealPeriods full = new HealPeriods();
		for (int id = 1; id <= HealPeriods.MAX_IDS; id++)
		{
			assertTrue(full.add(id, ruling(true, 10, 20)));
		}
		assertFalse(full.add(HealPeriods.MAX_IDS + 1, ruling(true, 10, 20)));
		assertEquals(null, full.allowed(HealPeriods.MAX_IDS + 1));
		assertTrue(full.add(1, ruling(true, 10, 20)));
	}

	@Test
	public void aLifeRulesOutThePeriodsThatCannotExplainIt()
	{
		final NpcHp healed = new NpcHp(30, 0);
		healed.damage(18, 0);
		healed.read(new HpRange(12, 12), 40);
		healed.read(new HpRange(13, 13), 60);
		healed.damage(13, 70);
		final boolean[] one = healed.verdict(70);
		assertTrue(one[0]);
		for (int i = 10; i <= 40; i++)
		{
			assertTrue("ruled out " + i, one[i]);
		}
		for (int i = 41; i <= 200; i++)
		{
			assertFalse("kept " + i, one[i]);
		}
		final NpcHp plain = new NpcHp(30, 0);
		plain.damage(18, 0);
		plain.read(new HpRange(12, 12), 40);
		plain.damage(12, 70);
		final boolean[] none = plain.verdict(70);
		assertFalse(none[0]);
		for (int i = 10; i <= 70; i++)
		{
			assertTrue("ruled out " + i, none[i]);
		}
		for (int i = 71; i <= 200; i++)
		{
			assertFalse("kept " + i, none[i]);
		}
		final NpcHp unseen = new NpcHp(30, 0);
		unseen.damage(5, 0);
		unseen.read(new HpRange(10, 10), 20);
		unseen.damage(10, 30);
		assertEquals(null, unseen.verdict(30));
		final NpcHp alive = new NpcHp(30, 0);
		alive.damage(18, 0);
		alive.read(new HpRange(12, 12), 40);
		alive.damage(5, 50);
		assertEquals(null, alive.verdict(50));
		assertEquals(null, new NpcHp(30, 0).verdict(50));
	}

	@Test
	public void aLifeThatMayHaveLostAHealTeachesNothing()
	{
		final NpcHp full = new NpcHp(30, 0);
		full.damage(1, 0);
		full.read(new HpRange(30, 30), 20);
		full.damage(30, 21);
		assertEquals(null, full.verdict(21));
		final NpcHp fast = new NpcHp(30, 0);
		fast.damage(1, 0);
		fast.damage(30, 10);
		assertNotNull(fast.verdict(10));
		final NpcHp tooFast = new NpcHp(30, 0);
		tooFast.damage(1, 0);
		tooFast.damage(30, 11);
		assertEquals(null, tooFast.verdict(11));
		final NpcHp slow = new NpcHp(30, 0);
		slow.damage(5, 0);
		slow.damage(25, 50);
		assertNotNull(slow.verdict(50));
		final NpcHp tooSlow = new NpcHp(30, 0);
		tooSlow.damage(5, 0);
		tooSlow.damage(25, 51);
		assertEquals(null, tooSlow.verdict(51));
		final NpcHp back = new NpcHp(30, 0);
		back.damage(18, 0);
		back.heal(18, 5);
		back.damage(30, 9);
		assertEquals(null, back.verdict(9));
		final NpcHp almost = new NpcHp(30, 0);
		almost.damage(18, 0);
		almost.heal(17, 5);
		almost.damage(29, 9);
		assertNotNull(almost.verdict(9));
	}

	@Test
	public void aForgottenMonsterTeachesNothing()
	{
		final NpcHp hp = new NpcHp(30, 0);
		hp.damage(18, 0);
		hp.read(new HpRange(12, 12), 0);
		hp.quiet(51);
		hp.damage(18, 60);
		hp.read(new HpRange(12, 12), 60);
		hp.read(new HpRange(13, 13), 100);
		hp.damage(13, 110);
		assertEquals(null, hp.verdict(110));
	}

	@Test
	public void aSaveOfTheWrongLengthIsSkipped()
	{
		final StringBuilder longer = new StringBuilder("8:");
		for (int i = 0; i < 193; i++)
		{
			longer.append('1');
		}
		assertEquals(null, HealPeriods.parse("8:0120120120").allowed(8));
		assertEquals(null, HealPeriods.parse(longer.toString()).allowed(8));
		final HealPeriods good = new HealPeriods();
		good.add(9, ruling(true, 10, 20));
		final HealPeriods both = HealPeriods.parse("8:0120120120," + good.serialize() + "," + longer);
		assertEquals(null, both.allowed(8));
		assertTrue(both.allowed(9) != null);
		assertEquals(good.serialize(), both.serialize());
	}

	@Test
	public void aLearntSpeedMakesTheOldGiantSure()
	{
		final boolean[] allowed = new boolean[HealPeriods.SIZE];
		for (int i = 77; i <= 200; i++)
		{
			allowed[i] = true;
		}
		final NpcHp hp = new NpcHp(111, 350);
		hp.allow(allowed);
		hp.damage(102, 350);
		hp.read(new HpRange(10, 11), 412);
		assertEquals(10, hp.high(416));
		assertEquals(10, hp.high(460));
		assertEquals(11, hp.high(470));
		assertFalse(hp.contradicted());
	}

	@Test
	public void aMonsterThatContradictsWhatWasLearntUsesEveryClock()
	{
		final boolean[] allowed = new boolean[HealPeriods.SIZE];
		for (int i = 150; i <= 200; i++)
		{
			allowed[i] = true;
		}
		final NpcHp hp = new NpcHp(30, 0);
		hp.allow(allowed);
		hp.damage(18, 0);
		hp.read(new HpRange(12, 12), 5);
		hp.read(new HpRange(13, 13), 20);
		assertEquals(13, hp.high(24));
		assertFalse(hp.contradicted());
		hp.read(new HpRange(14, 14), 40);
		assertEquals(14, hp.high(44));
		assertTrue(hp.contradicted());
	}

	/**
	 * One sweep of lot 3's rule over every recorded life, in order. Each life is told what {@code known} allows; with
	 * {@code learn} the lives teach {@code known} as the sweep goes.
	 */
	private static int[] sweep(HealPeriods known, boolean learn)
	{
		int killsMarked = 0;
		int killsHeld = 0;
		int othersAsked = 0;
		int othersMarked = 0;
		int contradictions = 0;
		final java.util.List<int[][]> lives = new java.util.ArrayList<>(java.util.Arrays.asList(RecordedLives.LIVES));
		lives.sort((a, b) -> a[0][0] != b[0][0] ? Integer.compare(a[0][0], b[0][0])
			: Integer.compare(a[a.length - 1][0], b[b.length - 1][0]));
		for (int[][] life : lives)
		{
			final int max = life[0][2];
			final NpcHp hp = new NpcHp(max, life[1][0]);
			hp.allow(known.allowed(max));
			boolean damaged = false;
			for (int i = 1; i < life.length; i++)
			{
				final int[] row = life[i];
				if (row[1] > 0 && damaged)
				{
					final boolean marked = row[1] >= hp.high(row[0] + 3);
					if (i == life.length - 1)
					{
						killsMarked += marked ? 1 : 0;
						killsHeld += marked ? 0 : 1;
					}
					else
					{
						othersAsked++;
						othersMarked += marked ? 1 : 0;
					}
				}
				feed(hp, row, max);
				damaged |= row[1] + row[2] > 0;
			}
			if (hp.contradicted())
			{
				contradictions++;
				if (learn)
				{
					known.forget(max);
				}
			}
			else if (learn)
			{
				final boolean[] verdict = hp.verdict(life[life.length - 1][0]);
				if (verdict != null)
				{
					known.add(max, verdict);
				}
			}
		}
		return new int[]{killsMarked, killsHeld, othersAsked, othersMarked, contradictions};
	}

	@Test
	public void learningMarksMoreRecordedKillsAndNoneWrong()
	{
		final HealPeriods known = new HealPeriods();
		final int[] first = sweep(known, true);
		assertEquals(20, first[0]);
		assertEquals(15, first[1]);
		assertEquals(347, first[2]);
		assertEquals(0, first[3]);
		assertEquals(0, first[4]);
		assertOnly("116", known.allowed(116), false, 46, 59);
		assertOnly("150", known.allowed(150), false, 77, 200);
		final int[] second = sweep(known, false);
		assertEquals(25, second[0]);
		assertEquals(10, second[1]);
		assertEquals(347, second[2]);
		assertEquals(0, second[3]);
	}

	private static void assertBar(BarValues bar, int hp, int sure, int unsure, boolean kill, boolean hold)
	{
		assertNotNull(bar);
		final String was = bar.toString();
		assertEquals(was, hp, bar.hp);
		assertEquals(was, sure, bar.sure);
		assertEquals(was, unsure, bar.unsure);
		assertEquals(was, kill, bar.kill);
		assertEquals(was, hold, bar.hold);
	}

	@Test
	public void barValuesFromTheTrackersNumbers()
	{
		// every row printed by docs/research/ks_bar_reference.py, values()
		assertBar(BarValues.of(100, 72, 0, 0, 0, false), 72, 0, 0, false, false);
		assertBar(BarValues.of(100, 72, 27, 27, 0, false), 72, 27, 0, false, false);
		assertBar(BarValues.of(100, 72, 27, 31, 0, false), 72, 27, 4, false, false);
		assertBar(BarValues.of(100, 22, 22, 22, 0, true), 22, 22, 0, true, false);
		assertBar(BarValues.of(100, 22, 30, 30, 0, true), 22, 22, 0, true, false);
		assertBar(BarValues.of(100, 22, 22, 22, 0, false), 22, 22, 0, false, true);
		assertBar(BarValues.of(100, 72, 0, 0, 40, false), 72, 0, 40, false, false);
		assertBar(BarValues.of(100, 72, 10, 10, 90, false), 72, 10, 62, false, false);
		assertBar(BarValues.of(100, 0, 5, 5, 0, false), 0, 0, 0, false, false);
		assertBar(BarValues.of(100, 130, 0, 0, 0, false), 100, 0, 0, false, false);
		assertBar(BarValues.of(5, 5, 5, 5, 0, true), 5, 5, 0, true, false);
	}

	@Test
	public void theUnsureLedgerAddsLandsAndExpires()
	{
		Unsure unsure = new Unsure();
		unsure.add(40, 1, 100);
		assertEquals(40, unsure.sum());
		unsure.land(15);
		assertEquals(0, unsure.sum());

		unsure = new Unsure();
		unsure.add(40, 2, 100);
		unsure.land(15);
		assertEquals(25, unsure.sum());
		unsure.land(30);
		assertEquals(0, unsure.sum());

		unsure = new Unsure();
		unsure.add(40, 3, 100);
		unsure.land(50);
		assertEquals(0, unsure.sum());

		unsure = new Unsure();
		unsure.add(10, 1, 100);
		unsure.add(20, 1, 101);
		assertEquals(30, unsure.sum());
		unsure.land(4);
		assertEquals(20, unsure.sum());

		unsure = new Unsure();
		unsure.add(0, 1, 100);
		unsure.add(5, 0, 100);
		assertEquals(0, unsure.sum());

		unsure = new Unsure();
		unsure.add(40, 1, 100);
		assertFalse(unsure.expire(107));
		assertEquals(40, unsure.sum());
		assertTrue(unsure.expire(108));
		assertEquals(0, unsure.sum());

		unsure = new Unsure();
		unsure.land(5);
		assertEquals(0, unsure.sum());
	}

	@Test
	public void inFlightAddsUpItsHighEnds()
	{
		final InFlight flight = new InFlight();
		flight.addSure(new DamageRange(5, 7), 10);
		flight.addSure(new DamageRange(3, 3), 10);
		assertEquals(10, flight.highSum());
		assertEquals(8, flight.lowSum());
		flight.land(5);
		assertEquals(3, flight.highSum());
		assertEquals(0, new InFlight().highSum());
	}

	@Test
	public void theTrackerSnapshotsTheBarEachTick()
	{
		final int id = 2080;
		// (a) a chip of 27 to 31 on a fresh monster, then its landing and another player's hit
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 1);
		tracker.attackSure(key, id, 100, new DamageRange(27, 31), 10);
		tracker.refresh(key, HpRange.fromBar(-1, -1, 100), false, false, false, 10);
		assertBar(tracker.get(key).bar, 100, 27, 4, false, false);
		tracker.touched(key, 12);
		tracker.ownHit(key, id, 100, 27, 12);
		tracker.refresh(key, HpRange.fromBar(22, 30, 100), true, false, false, 12);
		assertBar(tracker.get(key).bar, 73, 0, 0, false, false);
		tracker.touched(key, 13);
		tracker.otherDamage(key, 3, 13);
		tracker.refresh(key, HpRange.fromBar(21, 30, 100), true, false, false, 13);
		assertEquals(70, tracker.get(key).bar.hp);
		// (b) a slated monster of 20
		final long slated = DamageTracker.key(-1, 2);
		tracker.attackSure(slated, id, 20, new DamageRange(20, 25), 10);
		tracker.refresh(slated, HpRange.fromBar(-1, -1, 20), false, false, false, 10);
		assertBar(tracker.get(slated).bar, 20, 20, 0, true, false);
		// (c) no max: no bar
		final long unknown = DamageTracker.key(-1, 3);
		tracker.state(unknown, id, null, 10);
		tracker.refresh(unknown, null, false, false, false, 10);
		assertNull(tracker.get(unknown).bar);
		// (d) a monster with nothing on its way
		final long quiet = DamageTracker.key(-1, 4);
		tracker.state(quiet, id, 100, 10);
		tracker.refresh(quiet, HpRange.fromBar(-1, -1, 100), false, false, false, 10);
		assertBar(tracker.get(quiet).bar, 100, 0, 0, false, false);
		// (e) the bar at 0
		final long zero = DamageTracker.key(-1, 5);
		tracker.state(zero, id, 100, 10);
		tracker.refresh(zero, HpRange.fromBar(0, 30, 100), true, true, false, 10);
		assertEquals(0, tracker.get(zero).bar.hp);
		// (f) an unreadable count: the game's bar, read as Opponent Information shows it
		final long healed = DamageTracker.key(-1, 6);
		tracker.state(healed, id, 100, 10);
		tracker.refresh(healed, HpRange.fromBar(-1, -1, 100), false, false, false, 10);
		tracker.touched(healed, 11);
		tracker.otherDamage(healed, 50, 11);
		tracker.refresh(healed, new HpRange(90, 95), true, false, false, 11);
		assertEquals(93, tracker.get(healed).bar.hp);
		// (g) the bar shows the count, not the highest HP an unseen heal would allow
		final long later = DamageTracker.key(-1, 7);
		tracker.state(later, id, 100, 10);
		tracker.refresh(later, HpRange.fromBar(-1, -1, 100), false, false, false, 10);
		tracker.touched(later, 12);
		tracker.ownHit(later, id, 100, 50, 12);
		tracker.refresh(later, HpRange.fromBar(15, 30, 100), true, false, false, 12);
		tracker.refresh(later, HpRange.fromBar(15, 30, 100), true, false, false, 30);
		assertEquals(51, tracker.get(later).hpHigh);
		assertEquals(50, tracker.get(later).bar.hp);
	}

	@Test
	public void anUnsureAttackShowsOnTheBarAndMarksNothing()
	{
		final int id = 2080;
		final DamageTracker tracker = new DamageTracker();
		final long key = DamageTracker.key(-1, 1);
		tracker.attackUnsure(key, id, 100, 40, 1, 10);
		tracker.refresh(key, HpRange.fromBar(-1, -1, 100), false, false, false, 10);
		final DamageTracker.State state = tracker.get(key);
		assertBar(state.bar, 100, 0, 40, false, false);
		assertFalse(state.slated);
		assertEquals(0, state.lowSum);
		assertTrue(state.flight.isEmpty());
		tracker.touched(key, 12);
		tracker.ownHit(key, id, 100, 15, 12);
		tracker.refresh(key, HpRange.fromBar(25, 30, 100), true, false, false, 12);
		assertEquals(state.bar.toString(), 0, state.bar.unsure);
		assertEquals(state.bar.toString(), 85, state.bar.hp);
		final long second = DamageTracker.key(-1, 2);
		tracker.attackUnsure(second, id, 100, 40, 1, 10);
		tracker.refresh(second, HpRange.fromBar(-1, -1, 100), false, false, false, 17);
		assertEquals(40, tracker.get(second).bar.unsure);
		tracker.refresh(second, HpRange.fromBar(-1, -1, 100), false, false, false, 18);
		assertEquals(0, tracker.get(second).bar.unsure);
	}
}
