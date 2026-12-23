package com.customhealthbars;

import com.google.inject.Guice;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.events.ActorDeath;
import org.slf4j.LoggerFactory;
import java.awt.Color;
import java.util.EnumSet;
import net.runelite.api.ActorSpotAnim;
import net.runelite.api.Client;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.IterableHashTable;
import net.runelite.api.Projectile;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.SpritePixels;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.NPCManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ColorUtil;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The frozen tests of section 7 that need the plugin's own wiring, run against mocked RuneLite: T7 (a chinchompa
 * attack makes no entry, teaches nothing and marks nothing), T11 (a player target is ignored), T12 (a seasonal world
 * marks nothing) and T15 (the menu tint changes only the target text's colour). The scene: a 5-HP monster whose bonus
 * is already known to be none, hit for 5 by a ranged attack that has not landed yet.
 */
public class CustomHealthbarsPluginEventsTest
{
	private static final int NPC_ID = 100;
	private static final int MAX_HP = 5;
	/** Hitpoints XP of a 5 hit, 40/3 tenths per damage: 66 tenths, shown as 7 with 4 tenths carried. */
	private static final int HIT_XP = 7;

	private Client client;
	private ConfigManager configManager;
	private NPCManager npcManager;
	private Player local;
	private NPC npc;
	private ItemContainer worn;
	private CustomHealthbarsPlugin plugin;
	private boolean inInstances = true;
	private boolean withBossBar = true;
	private int tick = 100;
	private int hitpointsXp = 1000;

	@Before
	public void setUp()
	{
		client = Mockito.mock(Client.class);
		configManager = Mockito.mock(ConfigManager.class);
		npcManager = Mockito.mock(NPCManager.class);
		local = Mockito.mock(Player.class);
		npc = Mockito.mock(NPC.class);
		worn = Mockito.mock(ItemContainer.class);
		final WorldView top = Mockito.mock(WorldView.class);

		when(client.getTickCount()).thenAnswer(call -> tick);
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		when(client.getTopLevelWorldView()).thenReturn(top);
		when(client.getLocalPlayer()).thenReturn(local);
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		when(top.getId()).thenReturn(-1);
		when(npc.getId()).thenReturn(NPC_ID);
		when(npc.getIndex()).thenReturn(7);
		when(npc.getWorldView()).thenReturn(top);
		when(npc.getHealthRatio()).thenReturn(-1);
		when(npc.getHealthScale()).thenReturn(-1);
		when(npcManager.getHealth(NPC_ID)).thenReturn(MAX_HP);
		when(local.getInteracting()).thenReturn(npc);
		// the bonus of this monster is already learnt: none
		when(configManager.getConfiguration(CustomHealthbarsConfig.GROUP, CustomHealthbarsPlugin.LEARNED_KEY)).thenReturn(NPC_ID + ":1");

		final ClientThread clientThread = Mockito.mock(ClientThread.class);
		Mockito.doAnswer(call ->
		{
			final Runnable task = call.getArgument(0);
			task.run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));

		final CustomHealthbarsConfig config = new CustomHealthbarsConfig()
		{
			@Override
			public boolean inInstances()
			{
				return inInstances;
			}

			@Override
			public boolean withBossBar()
			{
				return withBossBar;
			}
		};
		plugin = new CustomHealthbarsPlugin();
		Guice.createInjector(binder ->
		{
			binder.bind(Client.class).toInstance(client);
			binder.bind(ClientThread.class).toInstance(clientThread);
			binder.bind(ConfigManager.class).toInstance(configManager);
			binder.bind(NPCManager.class).toInstance(npcManager);
			binder.bind(CustomHealthbarsConfig.class).toInstance(config);
			binder.bind(OverlayManager.class).toInstance(Mockito.mock(OverlayManager.class));
			binder.bind(ClientToolbar.class).toInstance(Mockito.mock(ClientToolbar.class));
			binder.bind(CustomHealthbarsPlugin.class).toInstance(plugin);
		}).injectMembers(plugin);
		plugin.startUp();
		// the first reading of the Hitpoints XP is the baseline
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsXp, 10, 10));
		plugin.onGameTick(new GameTick());
	}

	private void wield(int itemId)
	{
		when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(new Item(itemId, 1));
	}

	/** The player's attack: this tick's Hitpoints XP, then the tick closes. */
	private void attack()
	{
		tick++;
		hitpointsXp += HIT_XP;
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsXp, 10, 10));
		plugin.onGameTick(new GameTick());
	}

	/** The tracked monsters with damage on its way or a kill shot, among those the plugin draws a bar for. */
	static List<Map.Entry<NPC, DamageTracker.State>> marks(CustomHealthbarsPlugin plugin)
	{
		return plugin.bars().stream().filter(spot -> spot.state.slated || spot.state.lowSum > 0)
			.<Map.Entry<NPC, DamageTracker.State>>map(spot -> new AbstractMap.SimpleImmutableEntry<>(spot.npc, spot.state))
			.collect(Collectors.toList());
	}

	private boolean slated()
	{
		return marks(plugin).stream().anyMatch(mark -> mark.getKey() == npc && mark.getValue().slated);
	}

	private void gamesBossBar(int npcId, int max)
	{
		when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(max > 0 ? 1 : 0);
		when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(max);
		when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(npcId);
	}

	/** A player who changes nothing: both switches are on, and a monster with the game's boss bar gets its damage part. */
	@Test
	public void withDefaultSettingsABossBarMonsterGetsItsDamagePart()
	{
		final CustomHealthbarsConfig defaults = new CustomHealthbarsConfig()
		{
		};
		assertTrue(defaults.inInstances());
		assertTrue(defaults.withBossBar());
		withBossBar = defaults.withBossBar();
		when(client.getTopLevelWorldView().isInstance()).thenReturn(true);
		wield(ItemID.MAGIC_SHORTBOW);
		when(npcManager.getHealth(NPC_ID)).thenReturn(100);
		gamesBossBar(NPC_ID, 100);
		attack();
		assertTrue(marks(plugin).stream().anyMatch(mark -> mark.getKey() == npc && mark.getValue().lowSum > 0));
	}

	/** Yama (14176) is not in RuneLite's list of hitpoints: the maximum on the game's own boss bar is used. */
	@Test
	public void aBossMissingFromRuneLitesListIsReadFromTheGamesOwnBar()
	{
		withBossBar = true;
		wield(ItemID.MAGIC_SHORTBOW);
		when(npcManager.getHealth(NPC_ID)).thenReturn(null);
		gamesBossBar(NPC_ID + 1, MAX_HP);
		attack();
		assertFalse("another monster's boss bar says nothing about this one", slated());
		gamesBossBar(NPC_ID, MAX_HP);
		when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
		attack();
		assertFalse("not a boss's bar", slated());
		gamesBossBar(NPC_ID, MAX_HP);
		plugin.onGameTick(new GameTick());
		// a phase takes the bar away: the maximum is kept
		gamesBossBar(-1, 0);
		attack();
		assertTrue(slated());
		assertEquals(MAX_HP, plugin.bars().get(0).state.bar.max);
	}

	/**
	 * A boss of 2500 HP with its own bar at this step (1: 1 to 15 HP, 3: 32 to 47), the boss bar saying {@code shown} of
	 * {@code max} for this id, then an attack read as 12: true when it is marked.
	 */
	private boolean lastHitOnABoss(int index, int step, int shown, int max, int id, boolean twin)
	{
		final NPC boss = giant(index);
		when(npcManager.getHealth(NPC_ID)).thenReturn(2500);
		when(boss.getHealthRatio()).thenReturn(step);
		when(boss.getHealthScale()).thenReturn(160);
		gamesBossBar(id, max);
		when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(shown);
		if (twin)
		{
			final NPC other = giant(index + 1000);
			when(npcManager.getHealth(NPC_ID)).thenReturn(2500);
			splat(other, HitsplatID.DAMAGE_ME, true, 1);
			when(local.getInteracting()).thenReturn(boss);
		}
		tick++;
		splat(boss, HitsplatID.DAMAGE_ME, true, 30);
		plugin.onGameTick(new GameTick());
		drop(16);
		final boolean marked = slated(boss);
		plugin.onNpcDespawned(new NpcDespawned(boss));
		return marked;
	}

	/** Yama, 2026-12-22: 12 HP left, 12 on its way, no kill shot shown: the monster's own bar only said 1 to 15. */
	@Test
	public void theBossBarsExactNumberDecidesTheKillShot()
	{
		withBossBar = true;
		wield(ItemID.MAGIC_SHORTBOW);
		assertTrue("12 HP left", lastHitOnABoss(200, 1, 12, 2500, NPC_ID, false));
		assertFalse("13 HP left", lastHitOnABoss(201, 1, 13, 2500, NPC_ID, false));
		assertFalse("no number", lastHitOnABoss(202, 1, 0, 2500, NPC_ID, false));
		// a boss bar that is not surely this monster's is not used
		assertFalse("its own bar says 32 or more", lastHitOnABoss(203, 3, 12, 2500, NPC_ID, false));
		assertFalse("another maximum", lastHitOnABoss(204, 1, 12, 2000, NPC_ID, false));
		assertFalse("another monster's", lastHitOnABoss(205, 1, 12, 2500, NPC_ID + 1, false));
		assertFalse("two of the kind", lastHitOnABoss(206, 1, 12, 2500, NPC_ID, true));
	}

	/**
	 * A Void Flare, 2026-12-23: after an 84 on its 140 HP it still said 140, for the game's ratio was its yellow bar's: 30
	 * of 30, where that bar's slow filling ends. With {@code measured} the overlay has seen both bars.
	 */
	private int flareAfterAn84(int index, boolean measured, int ratio, int scale)
	{
		final NPC flare = giant(index);
		when(npcManager.getHealth(NPC_ID)).thenReturn(140);
		drop(16);
		final BarSpot spot = plugin.bars().stream().filter(b -> b.npc == flare).findFirst().orElseThrow();
		spot.measured = measured;
		when(flare.getHealthRatio()).thenReturn(ratio);
		when(flare.getHealthScale()).thenReturn(scale);
		tick++;
		splat(flare, HitsplatID.DAMAGE_ME, true, 84);
		plugin.onGameTick(new GameTick());
		final int hp = spot.state.bar.hp;
		assertFalse("a second bar at 0 is no death", spot.state.dying);
		plugin.onNpcDespawned(new NpcDespawned(flare));
		return hp;
	}

	@Test
	public void aSecondBarsLevelIsNeverReadAsHealth()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		assertEquals("both bars seen", 56, flareAfterAn84(300, true, 30, 30));
		assertEquals("the second bar is empty", 56, flareAfterAn84(301, true, 0, 30));
		// once the type is known, its second bar is told by its scale before anything of it was drawn
		plugin.sawHealthWidth(NPC_ID, 40);
		assertEquals("known by its scale", 56, flareAfterAn84(302, false, 30, 30));
		// 40 is its health bar: 1 + 39 * 40 / 140 = 12 says 40 HP, so damage nobody saw is still noticed
		assertTrue("its health bar is read", flareAfterAn84(303, false, 12, 40) < 45);
	}

	@Test
	public void runeLitesOwnNumberWinsOverTheBossBar()
	{
		withBossBar = true;
		wield(ItemID.MAGIC_SHORTBOW);
		gamesBossBar(NPC_ID, 2500);
		attack();
		assertTrue(slated());
		assertEquals(MAX_HP, plugin.bars().get(0).state.bar.max);
	}

	@Test
	public void theSceneMarksTheMonster()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		attack();
		assertTrue(slated());
	}

	@Test
	public void aGoblinsFirstHitIsMarkedFromTheWikiTable()
	{
		// a goblin (3029: no bonus in the shipped table), never hit before: nothing learnt for it
		when(npc.getId()).thenReturn(3029);
		when(npcManager.getHealth(3029)).thenReturn(MAX_HP);
		wield(ItemID.MAGIC_SHORTBOW);
		attack();
		assertTrue(slated());
	}

	/**
	 * A goblin session: 40 goblins (5 HP, no bonus in the table), each shot down with hits of 1-5. The XP is made the
	 * way the game makes it (tenths, 40/3 per damage, the leftover carried), the hitsplats land the tick after.
	 * Never a wrong mark; once the tenths are followed (after the first few drops), every kill shot is marked.
	 */
	@Test
	public void aGoblinSessionMarksEveryKillShotOnceCalibrated()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		final int[] rolls = {3, 1, 4, 2, 5, 2, 3, 1, 5, 4, 2, 4, 3, 5, 1, 2, 5, 3, 4, 1, 2, 3, 5, 4, 1};
		int roll = 0;
		int carry = 7;
		int totalTenths = hitpointsXp * 10 + carry;
		int drops = 0;
		int killsLate = 0;
		int markedLate = 0;
		for (int g = 0; g < 40; g++)
		{
			final NPC goblin = goblin(100 + g);
			int hp = 5;
			while (hp > 0)
			{
				final int d = Math.min(hp, rolls[roll++ % rolls.length]);
				tick++;
				totalTenths += XpToDamage.hitpointsTenths40(d, 0);
				plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, totalTenths / 10, 10, 10));
				plugin.onGameTick(new GameTick());
				drops++;
				final boolean marked = marks(plugin).stream()
					.anyMatch(mark -> mark.getKey() == goblin && mark.getValue().slated);
				final boolean kill = d >= hp;
				assertTrue("a wrong mark on goblin " + g + " (hit " + d + " of " + hp + ")", kill || !marked);
				if (kill && drops > 8)
				{
					killsLate++;
					if (marked)
					{
						markedLate++;
					}
				}
				tick++;
				final Hitsplat hit = Mockito.mock(Hitsplat.class);
				when(hit.getHitsplatType()).thenReturn(HitsplatID.DAMAGE_ME);
				when(hit.getAmount()).thenReturn(d);
				when(hit.isMine()).thenReturn(true);
				final HitsplatApplied applied = new HitsplatApplied();
				applied.setActor(goblin);
				applied.setHitsplat(hit);
				plugin.onHitsplatApplied(applied);
				plugin.onGameTick(new GameTick());
				hp -= d;
			}
			plugin.onNpcDespawned(new NpcDespawned(goblin));
		}
		assertTrue("kills counted: " + killsLate, killsLate >= 30);
		assertEquals("every kill shot marked once calibrated", killsLate, markedLate);
	}

	/** The Hitpoints XP of {@code gain} arrives and the tick closes. */
	private void drop(int gain)
	{
		tick++;
		hitpointsXp += gain;
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsXp, 10, 10));
		plugin.onGameTick(new GameTick());
	}

	private final Map<String, String> saved = new HashMap<>();

	private void recordTheSavedTenths()
	{
		Mockito.doAnswer(call ->
		{
			saved.put(call.getArgument(1), String.valueOf((Object) call.getArgument(2)));
			return null;
		}).when(configManager).setRSProfileConfiguration(eq(CustomHealthbarsConfig.GROUP), anyString(), any());
	}

	private NPC giant(int index)
	{
		final WorldView top = client.getTopLevelWorldView();
		final NPC giant = Mockito.mock(NPC.class);
		when(giant.getId()).thenReturn(NPC_ID);
		when(giant.getIndex()).thenReturn(index);
		when(giant.getWorldView()).thenReturn(top);
		when(giant.getHealthRatio()).thenReturn(-1);
		when(giant.getHealthScale()).thenReturn(-1);
		when(npcManager.getHealth(NPC_ID)).thenReturn(100);
		when(local.getInteracting()).thenReturn(giant);
		return giant;
	}

	private void splat(NPC on, int type, boolean mine, int amount)
	{
		final Hitsplat hit = Mockito.mock(Hitsplat.class);
		when(hit.getHitsplatType()).thenReturn(type);
		when(hit.getAmount()).thenReturn(amount);
		when(hit.isMine()).thenReturn(mine);
		final HitsplatApplied applied = new HitsplatApplied();
		applied.setActor(on);
		applied.setHitsplat(hit);
		plugin.onHitsplatApplied(applied);
	}

	private boolean slated(NPC on)
	{
		return marks(plugin).stream().anyMatch(mark -> mark.getKey() == on && mark.getValue().slated);
	}

	/**
	 * An attack read as 11 (Hitpoints XP 15) on a 100 HP monster, then an own-labelled hitsplat of 25; the saved tenths
	 * before and after it; then an attack of {@code gain} Hitpoints XP: true when the monster is marked for it.
	 */
	private boolean afterAnOwnLabelledHitsplat(int index, int gain, String[] savedBeforeAndAfter)
	{
		final NPC target = giant(index);
		drop(15);
		savedBeforeAndAfter[0] = saved.get(CustomHealthbarsPlugin.TENTHS_KEY);
		tick++;
		splat(target, HitsplatID.DAMAGE_ME, true, 25);
		savedBeforeAndAfter[1] = saved.get(CustomHealthbarsPlugin.TENTHS_KEY);
		plugin.onGameTick(new GameTick());
		drop(gain);
		return slated(target);
	}

	@Test
	public void withACannonUpAHitsplatTeachesNothing()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		recordTheSavedTenths();
		when(client.getVarpValue(VarPlayerID.DROPCANNON)).thenReturn(4);
		final String[] around = new String[2];
		// 100 - 25 = 75 HP: an attack of exactly 75 (Hitpoints XP 100) is marked, one of 74 (XP 98) is not
		assertTrue(afterAnOwnLabelledHitsplat(20, 100, around));
		assertFalse(afterAnOwnLabelledHitsplat(21, 98, around));
		assertTrue("the tenths were narrowed: " + around[0], around[0] != null && !around[0].endsWith(":" + XpCarry.ALL));
		assertEquals("the tenths stay", around[0], around[1]);
		verify(configManager, never()).setConfiguration(eq(CustomHealthbarsConfig.GROUP), eq(CustomHealthbarsPlugin.LEARNED_KEY), anyString());

		// with no cannon the same hitsplat is more than was read: the tenths go back to every state, as ever
		when(client.getVarpValue(VarPlayerID.DROPCANNON)).thenReturn(0);
		afterAnOwnLabelledHitsplat(22, 100, around);
		assertFalse("the tenths were narrowed: " + around[0], around[0].endsWith(":" + XpCarry.ALL));
		assertTrue("reset: " + around[1], around[1].endsWith(":" + XpCarry.ALL));
	}

	/** A hit of 60 Hitpoints XP on a monster believed to give no bonus (read as 45), landing as these hitsplats. */
	private void landsAs(NPC target, int... amounts)
	{
		drop(60);
		tick++;
		for (int amount : amounts)
		{
			splat(target, HitsplatID.DAMAGE_ME, true, amount);
		}
		// past InFlight.DROP_AFTER, so that the next attack is the only one on its way
		for (int i = 0; i <= InFlight.DROP_AFTER; i++)
		{
			plugin.onGameTick(new GameTick());
			tick++;
		}
	}

	private void verifyLearnt(int times)
	{
		verify(configManager, Mockito.times(times)).setConfiguration(eq(CustomHealthbarsConfig.GROUP),
			eq(CustomHealthbarsPlugin.LEARNED_KEY), anyString());
	}

	/** Yama, 2026-12-22: read at 1.8 times his damage for a whole fight, and no hit could put it right. */
	@Test
	public void aWrongBonusIsPutRightByFiveHitsInARow()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		// a new monster of the kind each time: one that dies of the hit would teach nothing
		for (int hit = 1; hit < BonusLearner.PROOF; hit++)
		{
			landsAs(giant(60 + hit), 25);
		}
		verifyLearnt(0);
		landsAs(giant(60), 25);
		verifyLearnt(1);
	}

	/** A killing hit's number may be cut to the HP left. */
	@Test
	public void killingHitsBelowWhatWasReadTeachNothing()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		for (int hit = 0; hit < 2 * BonusLearner.PROOF; hit++)
		{
			final NPC target = giant(120 + hit);
			splat(target, HitsplatID.DAMAGE_ME, true, 80);
			plugin.onGameTick(new GameTick());
			landsAs(target, 20);
		}
		verifyLearnt(0);
	}

	@Test
	public void aThrallsHitsAndTwoHitsAtOnceTeachNothing()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		for (int hit = 0; hit < 2 * BonusLearner.PROOF; hit++)
		{
			landsAs(giant(80 + hit), 25, 20);
		}
		verifyLearnt(0);
		when(client.getVarbitValue(VarbitID.ARCEUUS_RESURRECTION_ACTIVE)).thenReturn(1);
		for (int hit = 0; hit < 2 * BonusLearner.PROOF; hit++)
		{
			// 4 XP is a hit of 3; the thrall's 2 comes first
			final NPC target = giant(100 + hit);
			drop(4);
			tick++;
			splat(target, HitsplatID.DAMAGE_ME, true, 2);
			for (int i = 0; i <= InFlight.DROP_AFTER; i++)
			{
				plugin.onGameTick(new GameTick());
				tick++;
			}
		}
		verifyLearnt(0);
	}

	/** A hit read as 11 and landed (HP 89), these other hitsplats, then an attack of {@code gain} Hitpoints XP. */
	private boolean afterOtherHitsplats(int index, int gain, int[][] others, String[] savedBeforeAndAfter)
	{
		final NPC target = giant(index);
		drop(15);
		tick++;
		splat(target, HitsplatID.DAMAGE_ME, true, 11);
		plugin.onGameTick(new GameTick());
		savedBeforeAndAfter[0] = saved.get(CustomHealthbarsPlugin.TENTHS_KEY);
		for (int[] other : others)
		{
			tick++;
			splat(target, other[0], false, other[1]);
			plugin.onGameTick(new GameTick());
		}
		savedBeforeAndAfter[1] = saved.get(CustomHealthbarsPlugin.TENTHS_KEY);
		drop(gain);
		return slated(target);
	}

	@Test
	public void aPoisonOrAnotherPlayersHitsplatLowersTheHp()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		recordTheSavedTenths();
		final int[][] both = {{HitsplatID.POISON, 6}, {HitsplatID.DAMAGE_OTHER, 14}};
		final String[] around = new String[2];
		// 100 - 11 - 6 - 14 = 69 HP: an attack of exactly 69 (Hitpoints XP 92) is marked, one of 68 (XP 90) is not
		assertTrue(afterOtherHitsplats(30, 92, both, around));
		assertEquals("nothing reset", around[0], around[1]);
		assertFalse(afterOtherHitsplats(31, 90, both, around));
		// a venom hitsplat changes nothing: 89 HP, so an attack of 69 is not enough
		assertFalse(afterOtherHitsplats(32, 92, new int[][]{{HitsplatID.VENOM, 10}}, around));
		assertEquals(around[0], around[1]);
		// and with no other hitsplat at all the same attack is no kill shot either
		assertFalse(afterOtherHitsplats(33, 92, new int[0][0], around));
		verify(configManager, never()).setConfiguration(eq(CustomHealthbarsConfig.GROUP), eq(CustomHealthbarsPlugin.LEARNED_KEY), anyString());
	}

	private NPC goblin(int index)
	{
		final WorldView top = client.getTopLevelWorldView();
		final NPC goblin = Mockito.mock(NPC.class);
		when(goblin.getId()).thenReturn(3029);
		when(goblin.getIndex()).thenReturn(index);
		when(goblin.getWorldView()).thenReturn(top);
		when(goblin.getHealthRatio()).thenReturn(-1);
		when(goblin.getHealthScale()).thenReturn(-1);
		when(npcManager.getHealth(3029)).thenReturn(5);
		when(local.getInteracting()).thenReturn(goblin);
		return goblin;
	}

	private ListAppender<ILoggingEvent> listenToTheLog()
	{
		final Logger logger = (Logger) LoggerFactory.getLogger(CustomHealthbarsPlugin.class);
		logger.setLevel(Level.DEBUG);
		final ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		logger.addAppender(appender);
		return appender;
	}

	private static List<String> lines(ListAppender<ILoggingEvent> appender, String prefix)
	{
		return appender.list.stream().map(ILoggingEvent::getFormattedMessage).filter(m -> m.startsWith(prefix))
			.collect(Collectors.toList());
	}

	private void ownHitsplat(int amount)
	{
		final Hitsplat hit = Mockito.mock(Hitsplat.class);
		when(hit.getHitsplatType()).thenReturn(HitsplatID.DAMAGE_ME);
		when(hit.getAmount()).thenReturn(amount);
		when(hit.isMine()).thenReturn(true);
		final HitsplatApplied applied = new HitsplatApplied();
		applied.setActor(npc);
		applied.setHitsplat(hit);
		plugin.onHitsplatApplied(applied);
	}

	private void goblinScene()
	{
		when(npc.getId()).thenReturn(3029);
		when(npcManager.getHealth(3029)).thenReturn(MAX_HP);
		wield(ItemID.MAGIC_SHORTBOW);
	}

	@Test
	public void aMarkIsLoggedOnAndOffAtDebug()
	{
		goblinScene();
		final ListAppender<ILoggingEvent> appender = listenToTheLog();
		attack();
		final int readTick = tick;
		assertEquals(List.of("mark on: npc 3029 index 7 tick " + readTick + " damage 5 hp 5"), lines(appender, "mark on"));
		assertTrue(lines(appender, "mark off").isEmpty());

		tick++;
		ownHitsplat(5);
		// as in the game: the killing hitsplat, the bar at 0 and the death share one cycle
		when(npc.getHealthRatio()).thenReturn(0);
		when(npc.getHealthScale()).thenReturn(30);
		plugin.onActorDeath(new ActorDeath(npc));
		plugin.onGameTick(new GameTick());
		// a dying monster stays marked until it is gone: the "mark off" is the despawn's
		assertTrue(lines(appender, "mark off").isEmpty());
		tick += 2;
		plugin.onNpcDespawned(new NpcDespawned(npc));
		assertEquals(List.of("mark on: npc 3029 index 7 tick " + readTick + " damage 5 hp 5"), lines(appender, "mark on"));
		assertEquals(List.of("mark off: npc 3029 index 7 tick " + tick + " died true"), lines(appender, "mark off"));
		assertTrue(appender.list.stream().noneMatch(event -> event.getLevel().isGreaterOrEqual(Level.INFO)));
	}

	@Test
	public void aMarkThatEndsWithTheMonsterAliveSaysDiedFalse()
	{
		goblinScene();
		final ListAppender<ILoggingEvent> appender = listenToTheLog();
		attack();
		assertEquals(1, lines(appender, "mark on").size());
		for (int i = 0; i < 8; i++)
		{
			tick++;
			plugin.onGameTick(new GameTick());
		}
		assertEquals(List.of("mark off: npc 3029 index 7 tick " + tick + " died false"), lines(appender, "mark off"));
	}

	@Test
	public void aMonsterThatIsNeverMarkedLogsNothing()
	{
		goblinScene();
		final ListAppender<ILoggingEvent> appender = listenToTheLog();
		hitpointsXp += 3;
		tick++;
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsXp, 10, 10));
		plugin.onGameTick(new GameTick());
		tick++;
		ownHitsplat(2);
		plugin.onGameTick(new GameTick());
		for (int i = 0; i < 10; i++)
		{
			tick++;
			plugin.onGameTick(new GameTick());
		}
		assertTrue(lines(appender, "mark o").isEmpty());
	}

	@Test
	public void t7AChinchompaAttackMakesNoEntryTeachesNothingAndMarksNothing()
	{
		wield(ItemID.CHINCHOMPA_BLACK);
		attack();
		assertTrue(marks(plugin).isEmpty());
		final Hitsplat hit = Mockito.mock(Hitsplat.class);
		when(hit.getHitsplatType()).thenReturn(HitsplatID.DAMAGE_ME);
		when(hit.getAmount()).thenReturn(MAX_HP);
		when(hit.isMine()).thenReturn(true);
		final HitsplatApplied applied = new HitsplatApplied();
		applied.setActor(npc);
		applied.setHitsplat(hit);
		tick++;
		plugin.onHitsplatApplied(applied);
		plugin.onGameTick(new GameTick());
		verify(configManager, never()).setConfiguration(eq(CustomHealthbarsConfig.GROUP), eq(CustomHealthbarsPlugin.LEARNED_KEY),
			anyString());
		assertTrue(marks(plugin).stream().noneMatch(mark -> mark.getValue().slated));
	}

	@Test
	public void t11APlayerTargetIsIgnored()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		final Player other = Mockito.mock(Player.class);
		when(local.getInteracting()).thenReturn(other);
		attack();
		assertTrue(marks(plugin).isEmpty());
		verify(npcManager, never()).getHealth(anyInt());
	}

	@Test
	public void t12ASeasonalWorldMarksNothing()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.SEASONAL, WorldType.MEMBERS));
		attack();
		assertTrue(marks(plugin).isEmpty());
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.DEADMAN));
		attack();
		assertTrue(marks(plugin).isEmpty());
	}

	@Test
	public void reviewXpEarnedWhileThePluginWasOffIsNeverOneHit()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		when(npcManager.getHealth(NPC_ID)).thenReturn(100);
		plugin.shutDown();
		hitpointsXp += 400;
		plugin.startUp();
		attack();
		assertTrue(marks(plugin).isEmpty());
		attack();
		assertTrue("the next real hit is read again", marks(plugin).stream().noneMatch(mark -> mark.getValue().slated));
		assertTrue(marks(plugin).stream().anyMatch(mark -> mark.getValue().lowSum == 5));
	}

	// ---- lot 2: an ice barrage and a Venator shot, read from who gets hit ----

	/** The game cycle of the scene: a spot animation or an arrow "waits" when it starts after it. */
	private static final int CYCLE = 1000;
	private static final int BEAST_MAX = 130;
	/** The id of the 7278 monster the table gives a bonus of 1. */
	private static final int BONUS_ONE_ID = 7278;

	private final Map<Skill, Integer> totals = new HashMap<>();
	private final Map<NPC, List<ActorSpotAnim>> spots = new HashMap<>();
	private final List<Projectile> arrows = new ArrayList<>();
	private final List<NPC> inView = new ArrayList<>();

	/** The air of the scene: the game cycle, the arrows, the monsters of the world view, the spell book. */
	private void air(boolean ancient)
	{
		final WorldView top = client.getTopLevelWorldView();
		when(client.getGameCycle()).thenReturn(CYCLE);
		when(client.getVarbitValue(VarbitID.SPELLBOOK)).thenReturn(ancient ? 1 : 0);
		Mockito.doAnswer(call ->
		{
			@SuppressWarnings("unchecked")
			final net.runelite.api.Deque<Projectile> deque = Mockito.mock(net.runelite.api.Deque.class);
			when(deque.iterator()).thenAnswer(each -> new ArrayList<>(arrows).iterator());
			return deque;
		}).when(client).getProjectiles();
		Mockito.doAnswer(call ->
		{
			@SuppressWarnings("unchecked")
			final IndexedObjectSet<NPC> set = Mockito.mock(IndexedObjectSet.class);
			when(set.iterator()).thenAnswer(each -> new ArrayList<>(inView).iterator());
			return set;
		}).when(top).npcs();
	}

	/** Takes every arrow and spot animation out of the air, as a new cast does. */
	private void clearTheAir()
	{
		arrows.clear();
		for (List<ActorSpotAnim> each : spots.values())
		{
			each.clear();
		}
		inView.clear();
	}

	/** A monster of the scene that has {@code left} HP of {@code max}: own hitsplats landed first, as in the game. */
	private NPC beast(int index, int id, int max, int left)
	{
		final WorldView top = client.getTopLevelWorldView();
		final NPC beast = Mockito.mock(NPC.class);
		when(beast.getId()).thenReturn(id);
		when(beast.getIndex()).thenReturn(index);
		when(beast.getWorldView()).thenReturn(top);
		when(beast.getHealthRatio()).thenReturn(-1);
		when(beast.getHealthScale()).thenReturn(-1);
		when(npcManager.getHealth(id)).thenReturn(max);
		spots.put(beast, new ArrayList<>());
		Mockito.doAnswer(call ->
		{
			@SuppressWarnings("unchecked")
			final IterableHashTable<ActorSpotAnim> table = Mockito.mock(IterableHashTable.class);
			when(table.iterator()).thenAnswer(each -> new ArrayList<>(spots.get(beast)).iterator());
			return table;
		}).when(beast).getSpotAnims();
		inView.add(beast);
		if (left < max)
		{
			tick++;
			splat(beast, HitsplatID.DAMAGE_ME, true, max - left);
			plugin.onGameTick(new GameTick());
		}
		return beast;
	}

	private NPC beast(int index, int left)
	{
		return beast(index, NPC_ID, BEAST_MAX, left);
	}

	/** A spot animation of {@code on} that starts {@code after} cycles after the game cycle (0 or less: has started). */
	private void spot(NPC on, int id, int after)
	{
		final ActorSpotAnim spot = Mockito.mock(ActorSpotAnim.class);
		when(spot.getId()).thenReturn(id);
		when(spot.getStartCycle()).thenReturn(CYCLE + after);
		spots.get(on).add(spot);
	}

	/** An arrow in the air, or one that names no monster ({@code on} null). */
	private void arrow(int id, NPC on, int after)
	{
		final Projectile arrow = Mockito.mock(Projectile.class);
		when(arrow.getId()).thenReturn(id);
		when(arrow.getStartCycle()).thenReturn(CYCLE + after);
		when(arrow.getTargetActor()).thenReturn(on);
		arrows.add(arrow);
	}

	/** The XP of skills other than Hitpoints: the first sight of a skill is its baseline. */
	private void gain(Skill skill, int amount)
	{
		if (amount <= 0)
		{
			return;
		}
		Integer total = totals.get(skill);
		if (total == null)
		{
			total = 5000;
			plugin.onStatChanged(new StatChanged(skill, total, 10, 10));
		}
		total += amount;
		totals.put(skill, total);
		plugin.onStatChanged(new StatChanged(skill, total, 10, 10));
	}

	/** One attack on {@code target}: this tick's XP in four skills, then the tick closes. */
	private void cast(NPC target, int hitpoints, int magic, int ranged, int defence)
	{
		when(local.getInteracting()).thenReturn(target);
		tick++;
		gain(Skill.MAGIC, magic);
		gain(Skill.RANGED, ranged);
		gain(Skill.DEFENCE, defence);
		hitpointsXp += hitpoints;
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsXp, 10, 10));
		plugin.onGameTick(new GameTick());
	}

	/** The damage on its way to a monster, as the marks show it. */
	private int inFlight(NPC on)
	{
		return marks(plugin).stream().filter(mark -> mark.getKey() == on)
			.mapToInt(mark -> mark.getValue().lowSum).sum();
	}

	/** An ordinary shot first, so the followed tenths are known (not every state). */
	private void narrowTheTenths()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		attack();
		assertFalse(saved.get(CustomHealthbarsPlugin.TENTHS_KEY), saved.get(CustomHealthbarsPlugin.TENTHS_KEY).endsWith(":" + XpCarry.ALL));
		when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(null);
	}

	private void assertTenthsAreUnknown()
	{
		assertTrue(saved.get(CustomHealthbarsPlugin.TENTHS_KEY), saved.get(CustomHealthbarsPlugin.TENTHS_KEY).endsWith(":" + XpCarry.ALL));
	}

	private void neverLearnt()
	{
		verify(configManager, never()).setConfiguration(eq(CustomHealthbarsConfig.GROUP), eq(CustomHealthbarsPlugin.LEARNED_KEY),
			anyString());
	}

	@Test
	public void anIceBarrageOnOneMonsterIsReadLikeAnyAttack()
	{
		air(true);
		// the recorded cast: Magic +94, Hitpoints +28, the one monster hit has 21 HP left
		final NPC target = beast(20, 21);
		spot(target, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(target, 28, 94, 0, 0);
		assertTrue(slated(target));
		assertEquals(21, inFlight(target));
		clearTheAir();
		final NPC more = beast(21, 22);
		spot(more, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(more, 28, 94, 0, 0);
		assertFalse(slated(more));
		assertEquals(21, inFlight(more));
	}

	@Test
	public void anIceBarrageOnSeveralIsUnreadUnlessItCoversThemAll()
	{
		air(true);
		recordTheSavedTenths();
		narrowTheTenths();
		// the recorded cast that did 1 and 32: Magic +118, Hitpoints +44, two monsters of 116 HP
		final NPC first = beast(20, NPC_ID, 116, 116);
		final NPC second = beast(21, NPC_ID, 116, 116);
		spot(first, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(second, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(first, 44, 118, 0, 0);
		assertFalse(slated(first));
		assertFalse(slated(second));
		assertEquals(0, inFlight(first));
		assertEquals(0, inFlight(second));
		assertTenthsAreUnknown();
	}

	@Test
	public void anIceBarrageThatCoversEveryMonsterMarksThemAll()
	{
		air(true);
		// 13 damage in all (Magic +78, Hitpoints +17): a monster of 5 HP and one of 8 HP take it all
		final NPC five = beast(20, 5);
		final NPC eight = beast(21, 8);
		spot(five, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(eight, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(five, 17, 78, 0, 0);
		assertTrue(slated(five));
		assertTrue(slated(eight));
		tick++;
		splat(five, HitsplatID.DAMAGE_ME, true, 5);
		splat(eight, HitsplatID.DAMAGE_ME, true, 8);
		plugin.onGameTick(new GameTick());
		neverLearnt();
		clearTheAir();
		// a third monster of 30 HP in the same cast: nothing is sure
		final NPC a = beast(30, 5);
		final NPC b = beast(31, 8);
		final NPC c = beast(32, 30);
		spot(a, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(b, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(c, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(a, 17, 78, 0, 0);
		assertFalse(slated(a));
		assertFalse(slated(b));
		assertFalse(slated(c));
		neverLearnt();
	}

	/** The spot of {@code on} among the plugin's bars. */
	private BarSpot spotOf(NPC on)
	{
		final List<BarSpot> found = plugin.bars().stream().filter(each -> each.npc == on).collect(Collectors.toList());
		assertEquals(1, found.size());
		return found.get(0);
	}

	private static void assertBar(BarSpot spot, int hp, int sure, int unsure)
	{
		final BarValues bar = spot.state.bar;
		assertEquals(List.of(hp, sure, unsure), List.of(bar.hp, bar.sure, bar.unsure));
		assertFalse(bar.kill);
	}

	@Test
	public void barsListsTheTrackedMonstersAndStopsWithThePlugin()
	{
		air(true);
		final NPC a = beast(50, 5);
		final NPC b = beast(51, 8);
		final NPC c = beast(52, 30);
		spot(a, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(b, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(c, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(a, 17, 78, 0, 0);
		final BarSpot spotA = spotOf(a);
		final BarSpot spotB = spotOf(b);
		final BarSpot spotC = spotOf(c);
		assertBar(spotA, 5, 0, 5);
		assertBar(spotB, 8, 0, 8);
		assertBar(spotC, 30, 0, 13);
		tick++;
		plugin.onGameTick(new GameTick());
		assertSame(spotA, spotOf(a));
		assertSame(spotB, spotOf(b));
		assertSame(spotC, spotOf(c));

		// empty while not active
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.SEASONAL, WorldType.MEMBERS));
		tick++;
		plugin.onGameTick(new GameTick());
		assertTrue(plugin.bars().isEmpty());
		assertFalse(plugin.barsAllowed());
		assertFalse("a blocked world blocks the player's bar too", plugin.youAllowed());
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		// with the switch off, an instance stops the monsters' bars only
		inInstances = false;
		final WorldView view = client.getTopLevelWorldView();
		when(view.isInstance()).thenReturn(true);
		tick++;
		plugin.onGameTick(new GameTick());
		assertFalse(plugin.barsAllowed());
		assertTrue(plugin.youAllowed());
		when(view.isInstance()).thenReturn(false);
		tick++;
		plugin.onGameTick(new GameTick());
		assertEquals(3, plugin.bars().size());
		assertTrue(plugin.barsAllowed());

		// a new spot when the monster's type changes
		final BarSpot before = spotOf(a);
		assertEquals(NPC_ID, before.npcId);
		when(a.getId()).thenReturn(NPC_ID + 7);
		when(npcManager.getHealth(NPC_ID + 7)).thenReturn(40);
		plugin.onNpcChanged(new NpcChanged(a, null));
		tick++;
		plugin.onGameTick(new GameTick());
		final BarSpot after = spotOf(a);
		assertNotSame(before, after);
		assertEquals(NPC_ID + 7, after.npcId);

		assertTrue(plugin.barsAllowed());
		final Map<Integer, SpritePixels> overrides = new HashMap<>();
		overrides.put(2176, Mockito.mock(SpritePixels.class));
		when(client.getSpriteOverrides()).thenReturn(overrides);
		tick++;
		plugin.onGameTick(new GameTick());
		assertFalse(plugin.barsAllowed());
		assertFalse("a resource pack's own bar", plugin.youAllowed());

		plugin.shutDown();
		assertTrue(plugin.bars().isEmpty());
	}

	/** A monster of the scene named {@code name}, hit for 10 by the player so that it is tracked. */
	private NPC named(int index, String name)
	{
		final NPC monster = beast(index, NPC_ID, BEAST_MAX, BEAST_MAX);
		when(monster.getName()).thenReturn(name);
		tick++;
		splat(monster, HitsplatID.DAMAGE_ME, true, 10);
		plugin.onGameTick(new GameTick());
		return monster;
	}

	@Test
	public void aPileCastKeepsTheUnsurePartForTheBar()
	{
		air(true);
		// 13 damage in all on a monster of 30 HP and one of 5: 8 surely reaches the 30, and up to 5 more may
		final NPC a = beast(40, 30);
		final NPC b = beast(41, 5);
		spot(a, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(b, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(a, 17, 78, 0, 0);
		assertFalse(slated(a));
		assertFalse(slated(b));
		assertEquals(8, inFlight(a));
		assertEquals(0, inFlight(b));
		final BarValues bar = marks(plugin).stream().filter(mark -> mark.getKey() == a).findFirst()
			.map(mark -> mark.getValue().bar).orElse(null);
		assertNotNull(bar);
		assertEquals(bar.toString(), 30, bar.hp);
		assertEquals(bar.toString(), 8, bar.sure);
		assertEquals(bar.toString(), 5, bar.unsure);
		assertFalse(bar.toString(), bar.kill);
		assertFalse(bar.toString(), bar.hold);
	}

	/** Two monsters wait for the barrage (13 in all); B was hurt to 5 HP at tick t, and the cast comes {@code gap} ticks later. */
	private boolean[] aBarrageAfterTheFirstDamageOnB(int gap)
	{
		air(true);
		final NPC a = beast(30 + 2 * gap, NPC_ID, 8, 8);
		final NPC b = beast(31 + 2 * gap, NPC_ID + 1, 100, 5);
		spot(a, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(b, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		// the first damage on B is at this tick: the cast comes gap ticks after it
		idle(gap - 1);
		cast(a, 17, 78, 0, 0);
		final boolean[] slated = {slated(a), slated(b)};
		clearTheAir();
		return slated;
	}

	@Test
	public void aCapOfAnotherMonsterLooksAheadToTheLanding()
	{
		// by the tick the hit lands B (5 of 100 HP) may have healed 1 HP, so only 13 - 6 = 7 surely reaches A (8 HP)
		final boolean[] soon = aBarrageAfterTheFirstDamageOnB(5);
		assertTrue(soon[0]);
		assertTrue(soon[1]);
		final boolean[] later = aBarrageAfterTheFirstDamageOnB(6);
		assertFalse(later[0]);
		assertFalse(later[1]);
		neverLearnt();
	}

	@Test
	public void aSplashedTargetLeavesTheHitToItsNeighbour()
	{
		air(true);
		final NPC target = beast(20, 100);
		final NPC neighbour = beast(21, 21);
		spot(target, SpotanimID.FAILEDSPELL_IMPACT, 1);
		spot(neighbour, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(target, 28, 94, 0, 0);
		assertTrue(slated(neighbour));
		assertFalse(slated(target));
		assertEquals(0, inFlight(target));
	}

	@Test
	public void anotherPlayersBarrageIsNotThePlayers()
	{
		air(true);
		// the player's powered staff (Magic +42, Hitpoints +28) while another player's barrage lands on the target and
		// a neighbour: the Magic XP does not fit a barrage, so it is read as one hit on the target
		final NPC target = beast(20, 21);
		final NPC neighbour = beast(21, BEAST_MAX);
		spot(target, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(neighbour, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(target, 28, 42, 0, 0);
		assertTrue(slated(target));
		clearTheAir();
		// the player's own barrage; a neighbour's impact graphic that has already started is ignored
		final NPC mine = beast(30, 21);
		final NPC old = beast(31, BEAST_MAX);
		spot(mine, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		spot(old, SpotanimID.ICE_BARRAGE_IMPACT, 0);
		cast(mine, 28, 94, 0, 0);
		assertTrue(slated(mine));
	}

	@Test
	public void otherBarragesStayUnread()
	{
		air(true);
		// a smoke barrage for 21: 48 + 42 = 90 Magic XP, no ice impact graphic anywhere
		final NPC target = beast(20, 21);
		cast(target, 28, 90, 0, 0);
		assertFalse(slated(target));
		assertEquals(0, inFlight(target));
	}

	@Test
	public void anIceBarrageOnABonusMonsterReadsTheHitpointsXp()
	{
		air(true);
		final NPC target = beast(20, BONUS_ONE_ID, 100, 20);
		spot(target, SpotanimID.ICE_BARRAGE_IMPACT, 1);
		cast(target, 27, 93, 0, 0);
		assertTrue(slated(target));
	}

	@Test
	public void aVenatorShotWithOneArrowIsReadLikeAnyAttack()
	{
		air(false);
		wield(ItemID.VENATOR_BOW);
		final NPC target = beast(20, 10);
		arrow(SpotanimID.ARROW_VENATOR01_TRAVEL01, target, 1);
		cast(target, 13, 0, 40, 0);
		assertTrue(slated(target));
	}

	/** The recorded shot of three arrows: the first on A, then on B, then back on A (Ranged +44, Hitpoints +14). */
	private NPC[] threeArrows(int left, int otherLeft, int firstIndex)
	{
		final NPC a = beast(firstIndex, left);
		final NPC b = beast(firstIndex + 1, otherLeft);
		arrow(SpotanimID.ARROW_VENATOR01_TRAVEL01, a, 1);
		arrow(SpotanimID.NEX_FINALE_ATTACK_PROJ, b, 1);
		arrow(SpotanimID.NEX_FINALE_ATTACK_PROJ, a, 1);
		return new NPC[]{a, b};
	}

	@Test
	public void aVenatorShotThatBouncesIsUnreadUnlessItCoversThem()
	{
		air(false);
		recordTheSavedTenths();
		narrowTheTenths();
		wield(ItemID.VENATOR_BOW);
		final NPC[] both = threeArrows(BEAST_MAX, BEAST_MAX, 20);
		cast(both[0], 14, 0, 44, 0);
		assertFalse(slated(both[0]));
		assertFalse(slated(both[1]));
		assertEquals(0, inFlight(both[0]));
		assertEquals(0, inFlight(both[1]));
		assertTenthsAreUnknown();
		clearTheAir();
		// A has 6 HP and B 5 HP: the 11 damage in all surely reaches A (11 less the 5 B can take), not B
		final NPC[] low = threeArrows(6, 5, 30);
		final NPC old = beast(40, BEAST_MAX);
		// an arrow that has already started is not in this shot
		arrow(SpotanimID.NEX_FINALE_ATTACK_PROJ, old, 0);
		cast(low[0], 14, 0, 44, 0);
		assertTrue(slated(low[0]));
		assertFalse(slated(low[1]));
		assertFalse(slated(old));
	}

	@Test
	public void anArrowThatNamesNoMonsterLeavesTheShotUnread()
	{
		air(false);
		wield(ItemID.VENATOR_BOW);
		final NPC[] low = threeArrows(6, 5, 20);
		arrow(SpotanimID.NEX_FINALE_ATTACK_PROJ, null, 1);
		cast(low[0], 14, 0, 44, 0);
		assertFalse(slated(low[0]));
		assertFalse(slated(low[1]));
		assertEquals(0, inFlight(low[0]));
		assertEquals(0, inFlight(low[1]));
		clearTheAir();
		// no first arrow (2291) on the tick's target
		final NPC a = beast(30, 6);
		final NPC b = beast(31, 5);
		arrow(SpotanimID.ARROW_VENATOR01_TRAVEL01, b, 1);
		arrow(SpotanimID.NEX_FINALE_ATTACK_PROJ, a, 1);
		arrow(SpotanimID.NEX_FINALE_ATTACK_PROJ, b, 1);
		cast(a, 14, 0, 44, 0);
		assertFalse(slated(a));
		assertFalse(slated(b));
		assertEquals(0, inFlight(a));
		assertEquals(0, inFlight(b));
	}

	@Test
	public void anotherPlayersArrowOnlyTakesMarksAway()
	{
		air(false);
		wield(ItemID.VENATOR_BOW);
		final NPC[] low = threeArrows(6, 5, 20);
		final NPC third = beast(22, BEAST_MAX);
		arrow(SpotanimID.NEX_FINALE_ATTACK_PROJ, third, 1);
		cast(low[0], 14, 0, 44, 0);
		assertFalse(slated(low[0]));
		assertFalse(slated(low[1]));
		assertFalse(slated(third));
	}

	@Test
	public void aLongrangeVenatorShotIsReadAndACannonIsNotTrusted()
	{
		air(false);
		wield(ItemID.VENATOR_BOW);
		// longrange: Ranged and Defence XP, the one arrow is read like any bow's: 10 HP, a hit of 10 in flight
		final NPC target = beast(20, 10);
		arrow(SpotanimID.ARROW_VENATOR01_TRAVEL01, target, 1);
		cast(target, 13, 0, 20, 20);
		assertTrue(slated(target));
		assertEquals(10, inFlight(target));
		clearTheAir();
		// the same shot on a monster of 11 HP does not kill it
		final NPC tough = beast(21, 11);
		arrow(SpotanimID.ARROW_VENATOR01_TRAVEL01, tough, 1);
		cast(tough, 13, 0, 20, 20);
		assertFalse(slated(tough));
		clearTheAir();
		// a cannon is up: the Ranged XP is not the shot's, so the total is the Hitpoints XP's 10, not 26
		when(client.getVarpValue(VarPlayerID.DROPCANNON)).thenReturn(4);
		final NPC[] low = threeArrows(6, 5, 30);
		cast(low[0], 14, 0, 104, 0);
		assertFalse(slated(low[0]));
		assertFalse(slated(low[1]));
	}

	@Test
	public void aLongrangeVenatorShotThatBouncesUsesTheHitpointsXp()
	{
		air(false);
		wield(ItemID.VENATOR_BOW);
		// Ranged +22 and Defence +22 on longrange, Hitpoints +14: the tenths are unknown, the Hitpoints XP alone proves 10
		// of a total of 11; A has 5 HP and B 5 HP: the 10 reach A, not B
		final NPC[] both = threeArrows(5, 5, 20);
		cast(both[0], 14, 0, 22, 22);
		assertTrue(slated(both[0]));
		assertFalse(slated(both[1]));
		clearTheAir();
		// A has 6 HP and B 5 HP: nothing is sure
		final NPC[] low = threeArrows(6, 5, 30);
		cast(low[0], 14, 0, 22, 22);
		assertFalse(slated(low[0]));
		assertFalse(slated(low[1]));
	}

	// ---- lot 3: the healing clock ----

	/** A monster of {@code max} HP (the id of the scene) that the player attacks; its bar shows nothing yet. */
	private NPC monster(int index, int max)
	{
		final NPC monster = giant(index);
		when(npcManager.getHealth(NPC_ID)).thenReturn(max);
		return monster;
	}

	/** The bar the game shows for {@code hp} of {@code max}: scale 30, 0 only at 0 HP. */
	private static void showBar(NPC on, int hp, int max)
	{
		when(on.getHealthScale()).thenReturn(30);
		when(on.getHealthRatio()).thenReturn(hp <= 0 ? 0 : 1 + 29 * hp / max);
	}

	/** An own hit of 18 on a 30-HP monster, its bar at 12 / 30, and the tick closes: the clock of its healing begins. */
	private NPC hitForEighteen(int index)
	{
		final NPC target = monster(index, 30);
		tick++;
		splat(target, HitsplatID.DAMAGE_ME, true, 18);
		showBar(target, 12, 30);
		plugin.onGameTick(new GameTick());
		return target;
	}

	/** Ticks pass with no hitsplat, the bar unchanged. */
	private void idle(int ticks)
	{
		for (int i = 0; i < ticks; i++)
		{
			tick++;
			plugin.onGameTick(new GameTick());
		}
	}

	@Test
	public void everyHitsplatRefreshesTheReading()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		final NPC read = hitForEighteen(40);
		idle(29);
		tick++;
		// another player's hitsplat of 0: nothing lowered, but the bar is read again
		splat(read, HitsplatID.BLOCK_OTHER, false, 0);
		plugin.onGameTick(new GameTick());
		drop(16);
		// an attack read as 12 (Hitpoints XP 16)
		assertEquals(12, inFlight(read));
		assertTrue(slated(read));

		final NPC unread = hitForEighteen(41);
		idle(30);
		drop(16);
		assertEquals(12, inFlight(unread));
		assertFalse(slated(unread));
	}

	@Test
	public void aKillLongAfterTheLastReadingIsHeldAndAMarkDoesNotFlicker()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		final NPC first = monster(50, 100);
		tick++;
		splat(first, HitsplatID.DAMAGE_ME, true, 60);
		plugin.onGameTick(new GameTick());
		idle(4);
		// an attack read as exactly 40 (Hitpoints XP 53), 5 ticks after the hit
		drop(53);
		assertEquals(40, inFlight(first));
		assertTrue(slated(first));
		for (int i = 6; i <= 9; i++)
		{
			idle(1);
			assertTrue("still marked at +" + i, slated(first));
		}
		idle(1);
		assertFalse("not marked at +10", slated(first));

		final NPC second = monster(51, 100);
		tick++;
		splat(second, HitsplatID.DAMAGE_ME, true, 60);
		plugin.onGameTick(new GameTick());
		idle(5);
		drop(53);
		assertEquals(40, inFlight(second));
		assertFalse(slated(second));
	}

	@Test
	public void aKillThatIsReadButHeldIsLoggedOnce()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		final ListAppender<ILoggingEvent> appender = listenToTheLog();
		final NPC held = monster(50, 100);
		tick++;
		splat(held, HitsplatID.DAMAGE_ME, true, 60);
		plugin.onGameTick(new GameTick());
		idle(5);
		// an attack read as exactly 40 (Hitpoints XP 53), 6 ticks after the hit: it may have healed, so it is held
		drop(53);
		final int attackTick = tick;
		assertEquals(40, inFlight(held));
		assertFalse(slated(held));
		assertEquals(List.of("hold: npc " + NPC_ID + " index 50 tick " + attackTick + " damage 40 hp 40 to 41"),
			lines(appender, "hold"));
		idle(3);
		assertEquals(1, lines(appender, "hold").size());
		assertTrue(lines(appender, "mark on").isEmpty());
	}

	@Test
	public void onlyAKillThatMayHaveHealedIsAHold()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		final ListAppender<ILoggingEvent> appender = listenToTheLog();
		final NPC weak = monster(50, 100);
		tick++;
		splat(weak, HitsplatID.DAMAGE_ME, true, 60);
		plugin.onGameTick(new GameTick());
		idle(1);
		// an attack read as 30 (Hitpoints XP 40), 2 ticks after the hit: it cannot kill
		drop(40);
		assertEquals(30, inFlight(weak));
		assertFalse(slated(weak));
		assertTrue(lines(appender, "hold").isEmpty());

		final NPC sure = monster(51, 100);
		tick++;
		splat(sure, HitsplatID.DAMAGE_ME, true, 60);
		plugin.onGameTick(new GameTick());
		idle(4);
		// an attack read as exactly 40, 5 ticks after the hit: it kills even if the monster healed, so it is marked
		drop(53);
		assertEquals(40, inFlight(sure));
		assertTrue(slated(sure));
		assertEquals(1, lines(appender, "mark on").size());
		assertTrue(lines(appender, "hold").isEmpty());
	}

	@Test
	public void aBarSeenAtFirstSightIsTaken()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		final NPC target = monster(60, 30);
		showBar(target, 12, 30);
		drop(16);
		assertEquals(12, inFlight(target));
		assertTrue(slated(target));
	}

	// ---- lot 5: learning each monster type's healing speed ----

	/** The saved text of two lives that ruled out "never heals" and the periods 10 to {@code upTo} for an id. */
	private static String twoLivesRuledOut(int npcId, boolean zero, int upTo)
	{
		final boolean[] flags = new boolean[HealPeriods.SIZE];
		flags[0] = zero;
		for (int i = NpcHp.MIN_PERIOD; i <= upTo; i++)
		{
			flags[i] = true;
		}
		final HealPeriods periods = new HealPeriods();
		periods.add(npcId, flags);
		periods.add(npcId, flags);
		return periods.serialize();
	}

	/** The plugin is stopped and started again with this saved healing text (the first XP reading is a baseline). */
	private void restartWithHealing(String text)
	{
		when(configManager.getConfiguration(CustomHealthbarsConfig.GROUP, CustomHealthbarsPlugin.HEALING_KEY)).thenReturn(text);
		plugin.shutDown();
		plugin.startUp();
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsXp, 10, 10));
		plugin.onGameTick(new GameTick());
	}

	/** A giant of 111 HP is hit for 100, heals once by t + 45, and an attack read as 12 comes at t + 46. */
	private boolean oldGiantIsSlated(int index)
	{
		final NPC target = monster(index, 111);
		tick++;
		splat(target, HitsplatID.DAMAGE_ME, true, 100);
		showBar(target, 11, 111);
		plugin.onGameTick(new GameTick());
		idle(44);
		tick++;
		splat(target, HitsplatID.BLOCK_OTHER, false, 0);
		showBar(target, 12, 111);
		plugin.onGameTick(new GameTick());
		drop(16);
		assertEquals(12, inFlight(target));
		return slated(target);
	}

	@Test
	public void whatWasLearntIsLoadedAndMakesAKillSure()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		restartWithHealing(twoLivesRuledOut(NPC_ID, true, 76));
		assertTrue(oldGiantIsSlated(70));
		restartWithHealing(null);
		assertFalse(oldGiantIsSlated(71));
	}

	/** A 30-HP monster of an id lives the life of lot 5's T8: hit for 18, a heal, then the killing hit and its death. */
	private void aMonsterHealsOnceAndDies(int index, int npcId)
	{
		final NPC target = monsterOf(index, npcId, 30);
		tick++;
		splat(target, HitsplatID.DAMAGE_ME, true, 18);
		showBar(target, 12, 30);
		plugin.onGameTick(new GameTick());
		idle(39);
		tick++;
		splat(target, HitsplatID.BLOCK_OTHER, false, 0);
		showBar(target, 13, 30);
		plugin.onGameTick(new GameTick());
		idle(9);
		tick++;
		splat(target, HitsplatID.DAMAGE_ME, true, 13);
		showBar(target, 0, 30);
		plugin.onActorDeath(new ActorDeath(target));
		plugin.onGameTick(new GameTick());
	}

	private NPC monsterOf(int index, int npcId, int max)
	{
		final NPC monster = monster(index, max);
		when(monster.getId()).thenReturn(npcId);
		when(npcManager.getHealth(npcId)).thenReturn(max);
		return monster;
	}

	private String lastSavedHealing()
	{
		final ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
		verify(configManager, Mockito.atLeastOnce()).setConfiguration(eq(CustomHealthbarsConfig.GROUP),
			eq(CustomHealthbarsPlugin.HEALING_KEY), text.capture());
		return text.getValue();
	}

	@Test
	public void aDeathTeachesAndAContradictionForgets()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		aMonsterHealsOnceAndDies(80, NPC_ID);
		final String one = lastSavedHealing();
		assertTrue(one, one.startsWith(NPC_ID + ":"));
		// one life is not enough: no period is out yet (what is kept is one life's count, which allows everything)
		final boolean[] oneLife = HealPeriods.parse(one).allowed(NPC_ID);
		for (int i = NpcHp.MIN_PERIOD; i <= NpcHp.MAX_PERIOD; i++)
		{
			assertTrue("period " + i, oneLife == null || oneLife[i]);
		}
		assertTrue(oneLife == null || oneLife[0]);
		aMonsterHealsOnceAndDies(81, NPC_ID);
		final boolean[] two = HealPeriods.parse(lastSavedHealing()).allowed(NPC_ID);
		assertFalse(two[0]);
		assertFalse(two[20]);
		assertFalse(two[25]);
		assertTrue(two[26]);
		assertTrue(two[200]);

		final int other = 300;
		restartWithHealing(twoLivesRuledOut(other, true, 149));
		Mockito.clearInvocations(configManager);
		final NPC target = monsterOf(82, other, 30);
		tick++;
		splat(target, HitsplatID.DAMAGE_ME, true, 18);
		showBar(target, 12, 30);
		plugin.onGameTick(new GameTick());
		idle(19);
		tick++;
		splat(target, HitsplatID.BLOCK_OTHER, false, 0);
		showBar(target, 13, 30);
		plugin.onGameTick(new GameTick());
		idle(19);
		tick++;
		splat(target, HitsplatID.BLOCK_OTHER, false, 0);
		showBar(target, 14, 30);
		plugin.onGameTick(new GameTick());
		assertEquals(null, HealPeriods.parse(lastSavedHealing()).allowed(other));
	}

	@Test
	public void aDeathIsJudgedOnceAndAfterItsLastHit()
	{
		wield(ItemID.MAGIC_SHORTBOW);
		final NPC target = monsterOf(90, NPC_ID, 30);
		tick++;
		splat(target, HitsplatID.DAMAGE_ME, true, 18);
		showBar(target, 12, 30);
		plugin.onGameTick(new GameTick());
		idle(39);
		tick++;
		splat(target, HitsplatID.BLOCK_OTHER, false, 0);
		showBar(target, 13, 30);
		plugin.onGameTick(new GameTick());
		idle(9);
		tick++;
		// the death arrives before the killing hit of its tick
		showBar(target, 0, 30);
		plugin.onActorDeath(new ActorDeath(target));
		splat(target, HitsplatID.DAMAGE_ME, true, 13);
		plugin.onGameTick(new GameTick());
		idle(3);
		final String text = lastSavedHealing();
		assertTrue(text, text.startsWith(NPC_ID + ":"));
		final boolean[] one = HealPeriods.parse(text).allowed(NPC_ID);
		assertTrue(one[0]);
		for (int i = NpcHp.MIN_PERIOD; i <= NpcHp.MAX_PERIOD; i++)
		{
			assertTrue("period " + i, one[i]);
		}
		restartWithHealing(null);
		aMonsterHealsOnceAndDies(91, NPC_ID);
		assertEquals(lastSavedHealing(), text);
	}

	private static MenuEntry entry(String option, String target, MenuAction type, NPC npc)
	{
		final MenuEntry entry = Mockito.mock(MenuEntry.class);
		when(entry.getOption()).thenReturn(option);
		when(entry.getTarget()).thenReturn(target);
		when(entry.getType()).thenReturn(type);
		when(entry.getNpc()).thenReturn(npc);
		return entry;
	}
}
