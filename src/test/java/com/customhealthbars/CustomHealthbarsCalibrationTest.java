package com.customhealthbars;

import com.google.inject.Guice;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.NPCManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * How fast the plugin knows a hit exactly, on goblins (5 HP, no bonus) one-shot with a bow. The XP is made the way the
 * game makes it: Hitpoints XP in tenths at 40/3 per damage with the leftover carried, Ranged XP at 4 per
 * damage. Three things are tested: the Ranged XP reads even the first goblin exactly; with no combat XP to read, a
 * kill shot teaches the tenths, so every goblin from the second on is marked; and the tenths learnt are kept for the
 * next login while the Hitpoints XP total is unchanged.
 */
public class CustomHealthbarsCalibrationTest
{
	private static final int GOBLIN = 3029;

	private Client client;
	private Player local;
	private WorldView top;
	private CustomHealthbarsPlugin plugin;
	private final Map<String, String> profile = new HashMap<>();
	private int tick = 100;
	private int index = 1000;
	private ConfigManager configManager;
	private NPCManager npcManager;
	private int hitpointsTenths;
	private int rangedXp = 50000;

	@Before
	public void setUp()
	{
		client = Mockito.mock(Client.class);
		local = Mockito.mock(Player.class);
		top = Mockito.mock(WorldView.class);
		configManager = Mockito.mock(ConfigManager.class);
		npcManager = Mockito.mock(NPCManager.class);
		final ItemContainer worn = Mockito.mock(ItemContainer.class);
		when(client.getTickCount()).thenAnswer(call -> tick);
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		when(client.getTopLevelWorldView()).thenReturn(top);
		when(client.getLocalPlayer()).thenReturn(local);
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(new Item(ItemID.MAGIC_SHORTBOW, 1));
		when(top.getId()).thenReturn(-1);
		when(npcManager.getHealth(GOBLIN)).thenReturn(5);
		// the account's RuneLite profile, as a map
		Mockito.doAnswer(call ->
		{
			profile.put(call.getArgument(1), String.valueOf((Object) call.getArgument(2)));
			return null;
		}).when(configManager).setRSProfileConfiguration(eq(CustomHealthbarsConfig.GROUP), anyString(), any());
		when(configManager.getRSProfileConfiguration(eq(CustomHealthbarsConfig.GROUP), anyString()))
			.thenAnswer(call -> profile.get(call.getArgument(1)));
		final ClientThread clientThread = Mockito.mock(ClientThread.class);
		Mockito.doAnswer(call ->
		{
			final Runnable task = call.getArgument(0);
			task.run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));

		plugin = new CustomHealthbarsPlugin();
		Guice.createInjector(binder ->
		{
			binder.bind(Client.class).toInstance(client);
			binder.bind(ClientThread.class).toInstance(clientThread);
			binder.bind(ConfigManager.class).toInstance(configManager);
			binder.bind(NPCManager.class).toInstance(npcManager);
			binder.bind(CustomHealthbarsConfig.class).toInstance(new CustomHealthbarsConfig()
			{
			});
			binder.bind(OverlayManager.class).toInstance(Mockito.mock(OverlayManager.class));
			binder.bind(ClientToolbar.class).toInstance(Mockito.mock(ClientToolbar.class));
			binder.bind(CustomHealthbarsPlugin.class).toInstance(plugin);
		}).injectMembers(plugin);
		plugin.startUp();
	}

	/** Logs in: the stats arrive as the baseline, with {@code carry} tenths left over on the Hitpoints XP. */
	private void login(int totalXp, int carry)
	{
		hitpointsTenths = totalXp * 10 + carry;
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, totalXp, 10, 10));
		plugin.onStatChanged(new StatChanged(Skill.RANGED, rangedXp, 10, 10));
		plugin.onStatChanged(new StatChanged(Skill.MAGIC, magicXp, 10, 10));
		plugin.onStatChanged(new StatChanged(Skill.STRENGTH, strengthXp, 10, 10));
		tick++;
		plugin.onGameTick(new GameTick());
	}

	private void logout()
	{
		final GameStateChanged event = new GameStateChanged();
		event.setGameState(GameState.LOGIN_SCREEN);
		plugin.onGameStateChanged(event);
	}

	private int magicXp = 40000;

	/** One goblin shot for 5 (its whole HP); true if it was marked before the hitsplat. */
	private boolean oneShot(boolean withRangedXp)
	{
		return oneShot(withRangedXp, false);
	}

	/** The same, with a powered staff's 10 Magic XP when {@code withStaffXp}. */
	private boolean oneShot(boolean withRangedXp, boolean withStaffXp)
	{
		final NPC goblin = Mockito.mock(NPC.class);
		when(goblin.getId()).thenReturn(GOBLIN);
		when(goblin.getIndex()).thenReturn(index++);
		when(goblin.getWorldView()).thenReturn(top);
		when(goblin.getHealthRatio()).thenReturn(-1);
		when(goblin.getHealthScale()).thenReturn(-1);
		when(local.getInteracting()).thenReturn(goblin);

		tick++;
		hitpointsTenths += XpToDamage.hitpointsTenths40(5, 0);
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsTenths / 10, 10, 10));
		if (withRangedXp)
		{
			rangedXp += 20;
			plugin.onStatChanged(new StatChanged(Skill.RANGED, rangedXp, 10, 10));
		}
		if (withStaffXp)
		{
			magicXp += 10;
			plugin.onStatChanged(new StatChanged(Skill.MAGIC, magicXp, 10, 10));
		}
		plugin.onGameTick(new GameTick());
		final boolean marked = CustomHealthbarsPluginEventsTest.marks(plugin).stream().anyMatch(mark -> mark.getKey() == goblin && mark.getValue().slated);

		tick += 2;
		final Hitsplat hit = Mockito.mock(Hitsplat.class);
		when(hit.getHitsplatType()).thenReturn(HitsplatID.DAMAGE_ME);
		when(hit.getAmount()).thenReturn(5);
		when(hit.isMine()).thenReturn(true);
		final HitsplatApplied applied = new HitsplatApplied();
		applied.setActor(goblin);
		applied.setHitsplat(hit);
		plugin.onHitsplatApplied(applied);
		plugin.onGameTick(new GameTick());
		plugin.onNpcDespawned(new NpcDespawned(goblin));
		return marked;
	}

	@Test
	public void theRangedXpReadsEvenTheFirstGoblinExactly()
	{
		for (int carry = 0; carry <= 9; carry++)
		{
			logout();
			profile.clear();
			login(20000, carry);
			assertTrue("carry=" + carry, oneShot(true));
		}
	}

	@Test
	public void aPoweredStaffsMagicXpReadsEvenTheFirstGoblinExactly()
	{
		for (int carry = 0; carry <= 9; carry++)
		{
			logout();
			profile.clear();
			login(20000, carry);
			assertTrue("carry=" + carry, oneShot(false, true));
		}
	}

	@Test
	public void withACannonUpTheRangedXpIsNotTrusted()
	{
		when(client.getVarpValue(VarPlayerID.DROPCANNON)).thenReturn(4);
		int marked = 0;
		for (int carry = 0; carry <= 9; carry++)
		{
			logout();
			profile.clear();
			login(20000, carry);
			marked += oneShot(true) ? 1 : 0;
		}
		assertTrue("some first goblins are unsure without the Ranged XP: " + marked, marked < 10);
	}

	@Test
	public void theTenthsAreSavedUnderTheNewKey()
	{
		assertEquals("hpTenths", CustomHealthbarsPlugin.TENTHS_KEY);
		logout();
		login(20000, 3);
		oneShot(false);
		final String saved = profile.get("hpTenths");
		assertTrue("saved: " + saved, saved != null && saved.startsWith((hitpointsTenths / 10) + ":"));
		final int states = Integer.parseInt(saved.substring(saved.indexOf(':') + 1));
		assertTrue("states " + states, states >= 1 && states <= 1023);
		assertFalse(profile.containsKey("hitpointsTenths"));
	}

	@Test
	public void anOldSaveIsRemovedAndNeverRead()
	{
		// what 0.0.1 saved: the total of the first login and 20-state numbering
		profile.put("hitpointsTenths", "20000:1048575");
		logout();
		login(20000, 3);
		verify(configManager, never()).unsetRSProfileConfiguration(CustomHealthbarsConfig.GROUP, "hitpointsTenths");
		oneShot(false);
		verify(configManager, atLeastOnce()).unsetRSProfileConfiguration(CustomHealthbarsConfig.GROUP, "hitpointsTenths");
		verify(configManager, never()).getRSProfileConfiguration(CustomHealthbarsConfig.GROUP, "hitpointsTenths");
	}

	/**
	 * A cannon is up, a bonus-1 monster of 150 HP has 18 left, and the tick brings Strength XP 74 (melee, 18 damage at
	 * x1.025), Ranged XP 42 (the cannon's) and Hitpoints XP 24; no tenths known. True when it is marked.
	 */
	private boolean cannonTick(boolean withStrengthXp)
	{
		final int monster = 7251;
		when(npcManager.getHealth(monster)).thenReturn(150);
		when(configManager.getConfiguration(CustomHealthbarsConfig.GROUP, CustomHealthbarsPlugin.LEARNED_KEY)).thenReturn(monster + ":2");
		plugin.shutDown();
		plugin.startUp();
		logout();
		profile.clear();
		login(20000, 3);
		final NPC giant = Mockito.mock(NPC.class);
		when(giant.getId()).thenReturn(monster);
		when(giant.getIndex()).thenReturn(index++);
		when(giant.getWorldView()).thenReturn(top);
		when(giant.getHealthRatio()).thenReturn(-1);
		when(giant.getHealthScale()).thenReturn(-1);
		when(local.getInteracting()).thenReturn(giant);
		// 132 of its 150 HP are gone already (a hit nothing was in flight for)
		tick++;
		final Hitsplat earlier = Mockito.mock(Hitsplat.class);
		when(earlier.getHitsplatType()).thenReturn(HitsplatID.DAMAGE_ME);
		when(earlier.getAmount()).thenReturn(132);
		when(earlier.isMine()).thenReturn(true);
		final HitsplatApplied applied = new HitsplatApplied();
		applied.setActor(giant);
		applied.setHitsplat(earlier);
		plugin.onHitsplatApplied(applied);
		plugin.onGameTick(new GameTick());

		tick++;
		hitpointsTenths += XpToDamage.hitpointsTenths40(18, 1);
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsTenths / 10, 10, 10));
		plugin.onStatChanged(new StatChanged(Skill.RANGED, rangedXp += 42, 10, 10));
		if (withStrengthXp)
		{
			plugin.onStatChanged(new StatChanged(Skill.STRENGTH, strengthXp += 74, 10, 10));
		}
		plugin.onGameTick(new GameTick());
		return CustomHealthbarsPluginEventsTest.marks(plugin).stream().anyMatch(mark -> mark.getKey() == giant && mark.getValue().slated);
	}

	private int strengthXp = 30000;

	@Test
	public void withACannonUpTheMeleeXpStillReads()
	{
		when(client.getVarpValue(VarPlayerID.DROPCANNON)).thenReturn(4);
		assertTrue("Strength XP 74 reads 18", cannonTick(true));
		assertFalse("without it the read is 17-18", cannonTick(false));
	}

	@Test
	public void killShotsTeachTheTenthsSoEveryGoblinFromTheSecondIsMarked()
	{
		for (int carry = 0; carry <= 9; carry++)
		{
			logout();
			profile.clear();
			login(20000, carry);
			oneShot(false);
			for (int g = 2; g <= 8; g++)
			{
				assertTrue("carry=" + carry + " goblin " + g, oneShot(false));
			}
		}
	}

	@Test
	public void theTenthsAreKeptForTheNextLoginWhileTheTotalIsUnchanged()
	{
		for (int carry = 0; carry <= 9; carry++)
		{
			logout();
			profile.clear();
			login(20000, carry);
			for (int g = 0; g < 6; g++)
			{
				oneShot(false);
			}
			final int total = hitpointsTenths / 10;
			final int leftover = hitpointsTenths % 10;
			logout();
			login(total, leftover);
			assertTrue("first goblin after login: carry=" + carry, oneShot(false));
		}
	}

	@Test
	public void tenthsNoLongerTrustedAreNotKeptForTheNextLogin()
	{
		logout();
		login(20000, 3);
		for (int g = 0; g < 6; g++)
		{
			oneShot(false);
		}
		assertFalse(profile.get(CustomHealthbarsPlugin.TENTHS_KEY).endsWith(":" + XpCarry.ALL));
		// an attack whose hitsplat never comes: after 8 ticks it is dropped, and the tenths are no longer trusted
		final NPC goblin = Mockito.mock(NPC.class);
		when(goblin.getId()).thenReturn(GOBLIN);
		when(goblin.getIndex()).thenReturn(index++);
		when(goblin.getWorldView()).thenReturn(top);
		when(goblin.getHealthRatio()).thenReturn(-1);
		when(goblin.getHealthScale()).thenReturn(-1);
		when(local.getInteracting()).thenReturn(goblin);
		tick++;
		hitpointsTenths += XpToDamage.hitpointsTenths40(5, 0);
		plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, hitpointsTenths / 10, 10, 10));
		plugin.onGameTick(new GameTick());
		for (int i = 0; i < 9; i++)
		{
			tick++;
			plugin.onGameTick(new GameTick());
		}
		assertTrue("saved: " + profile.get(CustomHealthbarsPlugin.TENTHS_KEY),
			profile.get(CustomHealthbarsPlugin.TENTHS_KEY).endsWith(":" + XpCarry.ALL));
	}

	@Test
	public void aSaveForAnotherTotalIsIgnored()
	{
		logout();
		login(20000, 3);
		for (int g = 0; g < 6; g++)
		{
			oneShot(false);
		}
		final String saved = profile.get(CustomHealthbarsPlugin.TENTHS_KEY);
		assertTrue(saved != null && saved.startsWith((hitpointsTenths / 10) + ":"));
		// trained Hitpoints elsewhere: a different total, so the save is not used (and is replaced, not trusted)
		logout();
		login(hitpointsTenths / 10 + 7, 0);
		oneShot(false);
		assertFalse(profile.get(CustomHealthbarsPlugin.TENTHS_KEY).equals(saved));
	}
}
