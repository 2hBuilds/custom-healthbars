package com.customhealthbars;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Actor;
import net.runelite.api.ActorSpotAnim;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.FakeXpDrop;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.RuneLiteProperties;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.NPCManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.ui.overlay.OverlayManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 2h Custom Healthbars: reads the player's own Hitpoints XP the tick an attack is made, turns it into the range of damage on
 * its way to the monster being attacked, and shows it on that monster's health bar. The bar shows a kill shot once the
 * damage surely on its way reaches the most HP the monster can have - a tick or two before the player's own hitsplat
 * shows the same. NPCs only.
 */
@PluginDescriptor(
	name = "2h Custom Healthbars",
	internalName = "custom-healthbars",
	description = "Themed health bars for bosses, monsters and yourself, with your damage shown on the bar before it lands. (v" + Version.CURRENT + ")",
	tags = {"combat", "kill", "predicted", "hit", "damage", "xp", "slayer", "ranged", "magic", "target", "health", "bar"}
)
public class CustomHealthbarsPlugin extends Plugin
{
	private static final Logger log = LoggerFactory.getLogger(CustomHealthbarsPlugin.class);

	/** The global key the learnt bonus steps are kept under (not a setting: it has no item in the config). */
	static final String LEARNED_KEY = "learnedBonus";
	/** The most a thrall hits. */
	private static final int THRALL_MAX = 3;

	/** The global key the learnt healing periods are kept under (not a setting either). */
	static final String HEALING_KEY = "learnedHealing";

	/**
	 * The per-account key the followed tenths are kept under, with the Hitpoints XP total they belong to. A new key
	 * since 0.0.2: the old one, {@link #OLD_TENTHS_KEY}, used a 20-state numbering.
	 */
	static final String TENTHS_KEY = "hpTenths";

	/** The 0.0.1 key of the saved tenths: removed at the first load, never read. */
	private static final String OLD_TENTHS_KEY = "hitpointsTenths";


	/** The Ancient Magicks value of the spellbook varbit. */
	private static final int ANCIENT_BOOK = 1;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private NPCManager npcManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ColorPickerManager colorPickerManager;

	@Inject
	private CustomHealthbarsConfig config;

	@Inject
	private Gson gson;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private BarOverlay barOverlay;

	@Inject
	private BossBarOverlay bossBarOverlay;

	/** The sidebar button's place. */
	private static final int NAV_PRIORITY = 7;

	private CustomHealthbarsPanel panel;
	/** The colour picker the panel opened last (Swing thread): shutDown disposes it. */
	private RuneliteColorPicker openPicker;
	/** The panel's preview's own top-bar overlay: never added to the overlay manager, used on the Swing thread only. */
	private BossBarOverlay previewBoss;
	/** "Test bars" is on; not saved. Client thread. */
	private boolean testBars;
	/** The game's boss box {x, y, width} and the screen {resized, width, height} it was last seen on. */
	private final int[] bossBox = new int[3];
	private final int[] bossScreen = new int[3];
	private boolean bossBoxSeen;
	private NavigationButton navButton;
	/** The picture the button shows now. */
	private CustomHealthbarsConfig.SidebarIcon shownIcon;

	private final DamageTracker tracker = new DamageTracker();
	/** The bars to draw, one per tracked monster in {@link #npcs}; rebuilt at tick time, never per frame. */
	private List<BarSpot> bars = new ArrayList<>();
	private Map<Long, BarSpot> barSpots = new HashMap<>();
	/** The bar width last seen per NPC id, for the next monster of that type. */
	private final Map<Integer, Integer> barWidths = new HashMap<>();
	/** The health bar's width of NPC ids seen with a second bar: a reading at another scale is not of their health. */
	private final Map<Integer, Integer> healthWidths = new HashMap<>();
	/** The maximum hitpoints the game's own boss bar last showed, per NPC id; kept while the bar is away. */
	private final Map<Integer, Integer> bossHealth = new HashMap<>();
	private boolean barsAllowed;
	/** Whether the bar over the player's own character may be drawn (set at the tick). */
	private boolean youAllowed;
	private final Map<Long, NPC> npcs = new HashMap<>();
	/** This tick's own hits that can test a monster's bonus: {npc id, XP, damage}, or null after a second hit on it. */
	private final Map<Long, int[]> cleanHits = new HashMap<>();
	private final Map<Skill, Integer> lastXp = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> tickXp = new EnumMap<>(Skill.class);
	private BonusLearner learner = new BonusLearner();
	private NPC tickTarget;
	private boolean tickTargetSeen;
	private int lastSpecEnergy = -1;
	private boolean specDroppedLastTick;
	private boolean active;
	/** Whether the world allows Custom Healthbars at all (not {@link Guards#worldBlocked}); set at the tick. */
	private boolean worldAllowed;
	/** The hidden tenths of the Hitpoints XP: which states are still possible ({@link XpCarry}). */
	private int carryStates = XpCarry.ALL;
	/** Counts the session's Hitpoints XP drops, so a landed hit knows whether its drop was the last one. */
	private int dropSeq;
	private boolean fakeHitpointsXp;
	/** Whether this login has looked for the tenths saved last time. */
	private boolean savedTenthsChecked;
	private String lastSavedTenths;
	@Provides
	CustomHealthbarsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CustomHealthbarsConfig.class);
	}

	@Override
	protected void startUp()
	{
		// XP earned while the plugin was off must never be read as one hit
		lastXp.clear();
		Engine.use(gson);
		warmEngine();
		learner = BonusLearner.parse(configManager.getConfiguration(CustomHealthbarsConfig.GROUP, LEARNED_KEY),
			BonusTable.load());
		tracker.healing(HealPeriods.parse(configManager.getConfiguration(CustomHealthbarsConfig.GROUP, HEALING_KEY)));
		overlayManager.add(barOverlay);
		overlayManager.add(bossBarOverlay);
		previewBoss = new BossBarOverlay(client, this, config);
		final BossBarOverlay preview = previewBoss;
		panel = new CustomHealthbarsPanel(this::resetSettings, config::sidebarIcon,
			icon -> configManager.setConfiguration(CustomHealthbarsConfig.GROUP, CustomHealthbarsConfig.SIDEBAR_ICON, icon),
			choice ->
			{
				if (panel != null)
				{
					configManager.setConfiguration(CustomHealthbarsConfig.GROUP, "barTheme", choice);
				}
			}, this::setTestBars,
			(theme, chip) -> BarPreview.bosses(preview, theme, chip),
			text ->
			{
				if (panel != null)
				{
					configManager.setConfiguration(CustomHealthbarsConfig.GROUP, "barTweaks", text);
				}
			},
			size ->
			{
				if (panel != null)
				{
					configManager.setConfiguration(CustomHealthbarsConfig.GROUP, "barSize", size);
				}
			},
			(parent, title, current, onChange, onClose, at) ->
			{
				final RuneliteColorPicker picker = colorPickerManager.create(SwingUtilities.windowForComponent(parent),
					current, title, true);
				picker.setOnColorChange(onChange);
				picker.setOnClose(onClose);
				picker.setLocation(at);
				openPicker = picker;
				picker.setVisible(true);
			},
			choice ->
			{
				if (panel != null)
				{
					configManager.setConfiguration(CustomHealthbarsConfig.GROUP, "bossTheme", choice);
				}
			},
			text ->
			{
				if (panel != null)
				{
					configManager.setConfiguration(CustomHealthbarsConfig.GROUP, "bossTweaks", text);
				}
			},
			on ->
			{
				if (panel != null)
				{
					configManager.setConfiguration(CustomHealthbarsConfig.GROUP, "inInstances", on);
				}
			},
			on ->
			{
				if (panel != null)
				{
					configManager.setConfiguration(CustomHealthbarsConfig.GROUP, "withBossBar", on);
				}
			},
			choice ->
			{
				if (panel != null)
				{
					configManager.setConfiguration(CustomHealthbarsConfig.GROUP, "youTheme", choice);
				}
			});
		panel.setBoss(config.bossTheme(), config.bossTweaks(), config.inInstances(), config.withBossBar());
		panel.setBar(config.barTheme(), config.barTweaks(), config.barSize(), config.damageColour().getRGB() & 0xFFFFFF);
		panel.setYou(config.youTheme());
		shownIcon = config.sidebarIcon();
		if (config.sidebarButton())
		{
			navButton = navigationButton(shownIcon);
			clientToolbar.addNavigation(navButton);
		}
		log.info("2h Custom Healthbars {} started on RuneLite {}", Version.CURRENT, RuneLiteProperties.getVersion());
	}

	@Override
	protected void shutDown()
	{
		if (navButton != null)
		{
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
		shownIcon = null;
		panel = null;
		if (openPicker != null)
		{
			openPicker.dispose();
			openPicker = null;
		}
		previewBoss = null;
		BarPreview.clear();
		overlayManager.remove(barOverlay);
		overlayManager.remove(bossBarOverlay);
		clientThread.invoke(() ->
		{
			resetAll();
			bossBarOverlay.close();
			freeEngine();
		});
	}

	/** Frees every glow picture the engine keeps between frames (at most {@link Engine#cap} bytes); a bar makes its own anew. */
	static void freeEngine()
	{
		synchronized (Engine.class)
		{
			while (!Engine.STORES.isEmpty())
			{
				Engine.free(Engine.STORES.get(0));
			}
		}
	}

	/**
	 * Lot D (C3): with the engine on, the chosen pictures' themes (the monsters' and the top bar's) are read and their
	 * pictures decoded here, at startUp and when a theme setting changes, not on the first frame that draws them.
	 */
	private void warmEngine()
	{
		// the "Wide bars" setting, ahead of the frames that draw with it; every kept picture notices a change itself
		Engine.stretch = config.wideBars() == CustomHealthbarsConfig.WideBars.STRETCH;
		for (BarTheme t : new BarTheme[]{config.barTheme().theme, config.bossTheme().lookFor(config.barTheme()),
			config.youTheme().theme})
		{
			final String id = t == null ? null : Engine.themeOf(t.picture);
			if (id != null)
			{
				Engine.theme(id);
			}
		}
	}

	/** The sidebar button, with the picture {@code icon} asks for; the tooltip, place and panel are always the same. */
	private NavigationButton navigationButton(CustomHealthbarsConfig.SidebarIcon icon)
	{
		return NavigationButton.builder()
			.tooltip("2h Custom Healthbars")
			.icon(NavIcon.create(icon))
			.priority(NAV_PRIORITY)
			.panel(panel)
			.build();
	}

	/**
	 * Shows the picture the "Sidebar icon" setting asks for (Swing thread). A button's icon cannot change, so a
	 * different picture swaps the button; the settings menu is closed first. {@link IconSwap} queues the open after
	 * the add, when the panel was showing, so our tab stays selected. Nothing is swapped when the picture would not
	 * change, and nothing happens after {@code shutDown}, which has dropped the button, nor while the button is hidden
	 * ("Sidebar button" off: STANDARD A5, the toolbar is not touched; the button comes back with the icon then chosen).
	 */
	private void applyIcon()
	{
		if (navButton == null || panel == null)
		{
			return;
		}
		final CustomHealthbarsConfig.SidebarIcon wanted = config.sidebarIcon();
		if (wanted == shownIcon)
		{
			return;
		}
		final boolean wasShowing = panel.isShowing();
		panel.closeMenu();
		final NavigationButton old = navButton;
		navButton = navigationButton(wanted);
		shownIcon = wanted;
		new IconSwap<NavigationButton>(clientToolbar::removeNavigation, clientToolbar::addNavigation,
			clientToolbar::openPanel, () -> navButton, SwingUtilities::invokeLater)
			.swap(old, navButton, wasShowing);
	}

	/**
	 * The "Sidebar button" setting (Swing thread): on puts the button back, made with the current icon; off takes it off
	 * the sidebar (the settings menu closed first). The panel lives on either way. Nothing happens after
	 * {@code shutDown}.
	 */
	private void applyButton()
	{
		if (panel == null)
		{
			return;
		}
		if (config.sidebarButton() && navButton == null)
		{
			shownIcon = config.sidebarIcon();
			navButton = navigationButton(shownIcon);
			clientToolbar.addNavigation(navButton);
		}
		else if (!config.sidebarButton() && navButton != null)
		{
			panel.closeMenu();
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
	}

	/** The panel's "Test bars" (Swing thread). It stays on until unticked, and takes only when logged in. */
	void setTestBars(boolean on)
	{
		clientThread.invoke(() ->
		{
			testBars = on && client.getGameState() == GameState.LOGGED_IN;
			if (on && !testBars)
			{
				untickTestBars();
			}
		});
	}

	/** Whether the sample bars are on (client thread). */
	boolean testBars()
	{
		return testBars;
	}

	/** Ends the sample bars for the player, and unticks the box (client thread). */
	void testBarsOff()
	{
		if (testBars)
		{
			testBars = false;
			untickTestBars();
		}
	}

	private void untickTestBars()
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				panel.setTestBars(false);
			}
		});
	}

	/** The game's boss bar was seen: its box and the screen it stood on (client thread). */
	void sawBossBox(boolean resized, int canvasWidth, int canvasHeight, int x, int y, int width, int height)
	{
		bossBox[0] = x;
		bossBox[1] = y;
		bossBox[2] = width;
		bossScreen[0] = resized ? 1 : 0;
		bossScreen[1] = canvasWidth;
		bossScreen[2] = canvasHeight;
		bossBoxSeen = height == BarSkin.TOP_BOX;
	}

	/** The game's boss box {x, y, width} as last seen on a screen of this size; null when not seen on it. */
	int[] seenBossBox(boolean resized, int canvasWidth, int canvasHeight)
	{
		return bossBoxSeen && bossScreen[0] == (resized ? 1 : 0) && bossScreen[1] == canvasWidth
			&& bossScreen[2] == canvasHeight ? bossBox : null;
	}

	/** "Reset to default" in the panel's settings menu: the sidebar icon back to its default. */
	void resetSettings()
	{
		configManager.unsetConfiguration(CustomHealthbarsConfig.GROUP, CustomHealthbarsConfig.SIDEBAR_ICON);
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		final Skill skill = event.getSkill();
		final Integer previous = lastXp.put(skill, event.getXp());
		if (previous != null)
		{
			addTickXp(skill, event.getXp() - previous);
		}
	}

	@Subscribe
	public void onFakeXpDrop(FakeXpDrop event)
	{
		if (event.getSkill() == Skill.HITPOINTS)
		{
			// 200m Hitpoints: the total does not move, so there are no tenths to follow
			fakeHitpointsXp = true;
		}
		addTickXp(event.getSkill(), event.getXp());
	}

	/** Sums the tick's XP per skill; the first Hitpoints XP of the tick names the target. */
	private void addTickXp(Skill skill, int delta)
	{
		if (delta <= 0)
		{
			return;
		}
		tickXp.merge(skill, delta, Integer::sum);
		if (skill == Skill.HITPOINTS && !tickTargetSeen)
		{
			tickTargetSeen = true;
			final Player local = client.getLocalPlayer();
			final Actor target = local == null ? null : local.getInteracting();
			tickTarget = target instanceof NPC ? (NPC) target : null;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		final int now = client.getTickCount();
		final boolean specialUsed = readSpecial();
		final Set<WorldType> types = client.getWorldType();
		worldAllowed = !Guards.worldBlocked(types);
		active = Guards.active(types, inInstance(), bossBarShown(), config.inInstances(), config.withBossBar());
		noteBossHealth();
		testBonuses();
		final int hitpoints = tickXp.getOrDefault(Skill.HITPOINTS, 0);
		if (hitpoints > 0)
		{
			dropSeq++;
			if (!fakeHitpointsXp && !savedTenthsChecked)
			{
				savedTenthsChecked = true;
				loadTenths(lastXp.getOrDefault(Skill.HITPOINTS, 0) - hitpoints);
			}
			final int magic = tickXp.getOrDefault(Skill.MAGIC, 0);
			final boolean read = active && tickTarget != null
				&& attack(tickTarget, hitpoints, magic, combatXp(magic), specialUsed, now);
			if (!read && !fakeHitpointsXp)
			{
				// a drop the plugin cannot split into one hit (no target, several targets, off here): tenths unknown
				carryStates = XpCarry.ALL;
			}
			saveTenths();
		}
		tickXp.clear();
		tickTarget = null;
		tickTargetSeen = false;
		fakeHitpointsXp = false;
		refreshAll(now);
	}

	/** The tick is over, so a hit that stayed the only one on its monster is one whole attack: it tests the bonus. */
	private void testBonuses()
	{
		for (int[] hit : cleanHits.values())
		{
			if (hit != null && learner.clean(hit[0], hit[1], hit[2]))
			{
				log.debug("bonus: npc {} is read as {} from now on", hit[0], learner.possible(hit[0]));
				configManager.setConfiguration(CustomHealthbarsConfig.GROUP, LEARNED_KEY, learner.serialize());
				carryStates = XpCarry.ALL;
			}
		}
		cleanHits.clear();
	}

	/**
	 * One attack of this tick on {@code target}, read with the hidden tenths known so far; false when the drop could not
	 * be read as one hit (a multi-target attack makes no entry and teaches nothing). A Venator shot and an ice barrage
	 * are read from who gets hit (arrows in the air, impact graphics): one hit is read like any attack, several only
	 * when the total covers them all ({@link MultiHit}). On Longrange (Defence XP beside Ranged XP) a Venator shot is
	 * read too: one arrow by {@link CombatXp}'s two-skill reading like any bow, several arrows from the Hitpoints XP's
	 * bounds alone (the Ranged XP's exact total never lies inside them there).
	 */
	private boolean attack(NPC target, int hitpointsXp, int magicXp, int combatXp, boolean specialUsed, int now)
	{
		final boolean venator = MultiTarget.isVenator(weaponId());
		final boolean ancient = client.getVarbitValue(VarbitID.SPELLBOOK) == ANCIENT_BOOK;
		final List<NPC> hits = venator ? venatorHits(target) : iceBarrageHits(target, hitpointsXp, magicXp, ancient);
		if (venator && hits == null)
		{
			// the arrows name no sure shot: unread
			return false;
		}
		if (hits == null)
		{
			return single(target, hitpointsXp, magicXp, combatXp, specialUsed, false, false, now);
		}
		if (hits.size() == 1)
		{
			return single(hits.get(0), hitpointsXp, magicXp, combatXp, specialUsed, true, !venator, now);
		}
		return several(hits, !venator, hitpointsXp, magicXp, now);
	}

	/**
	 * The monsters a Venator shot hits, one entry per arrow: the target of every arrow of the tick (the first, 2291, and
	 * the ones the game sends on from monster to monster, 2007) that is still to start; null when one names no NPC or
	 * none of the first arrows is on the tick's target. Defence XP (Longrange) does not change that.
	 */
	private List<NPC> venatorHits(NPC target)
	{
		final List<NPC> hits = new ArrayList<>();
		boolean onTarget = false;
		final Iterable<Projectile> arrows = client.getProjectiles();
		if (arrows == null)
		{
			return null;
		}
		final int cycle = client.getGameCycle();
		for (Projectile arrow : arrows)
		{
			final int id = arrow.getId();
			if ((id != SpotanimID.ARROW_VENATOR01_TRAVEL01 && id != SpotanimID.NEX_FINALE_ATTACK_PROJ)
				|| arrow.getStartCycle() <= cycle)
			{
				continue;
			}
			final Actor hit = arrow.getTargetActor();
			if (!(hit instanceof NPC))
			{
				return null;
			}
			hits.add((NPC) hit);
			onTarget |= id == SpotanimID.ARROW_VENATOR01_TRAVEL01 && keyOf((NPC) hit) == keyOf(target);
		}
		return onTarget ? hits : null;
	}

	/**
	 * The monsters an ice barrage of the player's hits: the monsters whose impact graphic (369) is still to start, when
	 * the tick's target has one (369, or 85 for a splash); null unless the Magic and Hitpoints XP fit an ice barrage on
	 * exactly them (the Ancient book, no Defence XP, every monster one known and the same bonus step, none beyond the
	 * range) - then the tick goes on as for any attack.
	 */
	private List<NPC> iceBarrageHits(NPC target, int hitpointsXp, int magicXp, boolean ancient)
	{
		if (!ancient || magicXp <= 0 || tickXp.getOrDefault(Skill.DEFENCE, 0) > 0
			|| !impactStarts(target, SpotanimID.ICE_BARRAGE_IMPACT, SpotanimID.FAILEDSPELL_IMPACT))
		{
			return null;
		}
		final WorldView view = target.getWorldView();
		final Iterable<? extends NPC> around = view == null ? null : view.npcs();
		if (around == null)
		{
			return null;
		}
		final List<NPC> hits = new ArrayList<>();
		int step = -1;
		for (NPC each : around)
		{
			if (!impactStarts(each, SpotanimID.ICE_BARRAGE_IMPACT, SpotanimID.ICE_BARRAGE_IMPACT))
			{
				continue;
			}
			final Set<Integer> possible = learner.possible(each.getId());
			if (learner.beyondRange(each.getId()) || possible.size() != 1
				|| (step >= 0 && possible.iterator().next() != step))
			{
				return null;
			}
			step = possible.iterator().next();
			hits.add(each);
		}
		if (hits.isEmpty())
		{
			return null;
		}
		final int states = fakeHitpointsXp ? XpCarry.ALL : carryStates;
		final int low = MultiHit.lowTotal(hitpointsXp, states, step);
		final int high = MultiHit.highTotal(hitpointsXp, states, step, hits.size());
		return MultiHit.fitsIceBarrage(magicXp, low, high, step) ? hits : null;
	}

	/** Whether the monster has a spot animation of one of these two ids that is still to start. */
	private boolean impactStarts(NPC npc, int first, int second)
	{
		final Iterable<ActorSpotAnim> spots = npc.getSpotAnims();
		if (spots == null)
		{
			return false;
		}
		final int cycle = client.getGameCycle();
		for (ActorSpotAnim spot : spots)
		{
			if ((spot.getId() == first || spot.getId() == second) && spot.getStartCycle() > cycle)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Several hits share one XP drop: unread when a monster is beyond the range. The total damage is bounded by the
	 * Hitpoints XP (exact when the Ranged or Magic XP divides and every bonus is none), and a monster is given the
	 * damage that surely reaches it, the total less the most the other hits can take (their HP). The tenths of the
	 * split drop are unknown, so this always returns false and teaches nothing.
	 *
	 * <p>Choice: bounds that cross (low above high) mean the followed tenths are off: nothing is entered.
	 */
	private boolean several(List<NPC> hits, boolean iceBarrage, int hitpointsXp, int magicXp, int now)
	{
		final List<NPC> distinct = new ArrayList<>();
		final int[] hitMonster = new int[hits.size()];
		int kMin = XpToDamage.MAX_K;
		int kMax = 0;
		boolean allNone = true;
		for (int h = 0; h < hits.size(); h++)
		{
			final NPC each = hits.get(h);
			if (learner.beyondRange(each.getId()))
			{
				return false;
			}
			int at = 0;
			while (at < distinct.size() && keyOf(distinct.get(at)) != keyOf(each))
			{
				at++;
			}
			if (at == distinct.size())
			{
				distinct.add(each);
			}
			hitMonster[h] = at;
			final TreeSet<Integer> possible = new TreeSet<>(learner.possible(each.getId()));
			kMin = Math.min(kMin, possible.first());
			kMax = Math.max(kMax, possible.last());
			allNone &= possible.size() == 1 && possible.first() == 0;
		}
		final int states = fakeHitpointsXp ? XpCarry.ALL : carryStates;
		int low = MultiHit.lowTotal(hitpointsXp, states, kMax);
		int high = MultiHit.highTotal(hitpointsXp, states, kMin, hits.size());
		if (low > high)
		{
			return false;
		}
		if (allNone)
		{
			final int exact = iceBarrage ? MultiHit.exactTotal(magicXp, 52, 2)
				: client.getVarpValue(VarPlayerID.DROPCANNON) != 0 ? -1
					: MultiHit.exactTotal(tickXp.getOrDefault(Skill.RANGED, 0), 0, 4);
			if (exact >= low && exact <= high)
			{
				low = exact;
				high = exact;
			}
		}
		final int[] cap = new int[distinct.size()];
		final Integer[] max = new Integer[distinct.size()];
		for (int m = 0; m < cap.length; m++)
		{
			final NPC each = distinct.get(m);
			final long key = keyOf(each);
			max[m] = healthOf(each.getId());
			final DamageTracker.State state = tracker.state(key, each.getId(), max[m], now);
			npcs.put(key, each);
			cap[m] = state.hp == null ? -1 : state.hp.high(now + NpcHp.LANDS_WITHIN);
		}
		for (int m = 0; m < cap.length; m++)
		{
			final int sure = MultiHit.sure(low, hitMonster, cap, m);
			if (cap[m] < 0)
			{
				continue;
			}
			int count = 0;
			for (int monster : hitMonster)
			{
				count += monster == m ? 1 : 0;
			}
			final int top = Math.min(high, count * cap[m]);
			if (sure == MultiHit.NONE || sure <= 0)
			{
				// nothing surely reaches it: what may is kept for the bar alone
				tracker.attackUnsure(keyOf(distinct.get(m)), distinct.get(m).getId(), max[m], top, count, now);
				continue;
			}
			tracker.attackSure(keyOf(distinct.get(m)), distinct.get(m).getId(), max[m],
				new DamageRange(Math.min(sure, top), top), now);
		}
		return false;
	}

	/**
	 * One hit on {@code npc} read from this tick's XP. {@code listed}: the arrows or impact graphics named it as the only
	 * monster hit, so a burst test is not made; {@code iceBarrage}: it was an ice barrage, whose Magic XP less the
	 * cast's 52 is a powered staff's reading on a monster with no bonus.
	 */
	private boolean single(NPC npc, int hitpointsXp, int magicXp, int combatXp, boolean specialUsed, boolean listed,
		boolean iceBarrage, int now)
	{
		final int npcId = npc.getId();
		if (learner.beyondRange(npcId))
		{
			return false;
		}
		final Set<Integer> possible = learner.possible(npcId);
		final long ks = XpToDamage.mask(possible);
		final boolean ancient = client.getVarbitValue(VarbitID.SPELLBOOK) == ANCIENT_BOOK;
		if (!listed && MultiTarget.isMultiTarget(weaponId(), specialUsed, ancient, magicXp, hitpointsXp, ks))
		{
			return false;
		}
		// 200m Hitpoints has no tenths to follow: every state
		final int states = fakeHitpointsXp ? XpCarry.ALL : carryStates;
		int combat = combatXp;
		int staff = iceBarrage ? (possible.contains(0) ? Math.max(0, magicXp - 52) : 0)
			: poweredStaffXp(magicXp, possible);
		DamageRange range = fakeHitpointsXp && combat <= 0 && staff <= 0 ? XpToDamage.range(hitpointsXp, possible)
			: XpCarry.range(hitpointsXp, ks, states, combat, staff);
		if (range == null && (combat > 0 || staff > 0))
		{
			// the second reading does not fit (some other XP in it, or a spell's base XP): the Hitpoints XP alone
			combat = 0;
			staff = 0;
			range = XpCarry.range(hitpointsXp, ks, states, 0, 0);
		}
		if (range == null && states != XpCarry.ALL)
		{
			// the followed tenths do not fit this drop: start again from every state
			carryStates = XpCarry.ALL;
			return single(npc, hitpointsXp, magicXp, combatXp, specialUsed, listed, iceBarrage, now);
		}
		if (range == null)
		{
			return false;
		}
		if (!fakeHitpointsXp)
		{
			final int next = XpCarry.advance(states, hitpointsXp, ks, combat, staff);
			carryStates = next == 0 ? XpCarry.ALL : next;
		}
		final long key = keyOf(npc);
		npcs.put(key, npc);
		tracker.attack(key, npcId, healthOf(npcId), hitpointsXp, range, now, ks, states, dropSeq);
		return true;
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (!(event.getActor() instanceof NPC))
		{
			return;
		}
		final NPC npc = (NPC) event.getActor();
		final Hitsplat hitsplat = event.getHitsplat();
		final long key = keyOf(npc);
		// whatever its type, a hitsplat refreshes the bar's reading of a monster already tracked
		tracker.touched(key, client.getTickCount());
		if (hitsplat.getHitsplatType() == HitsplatID.HEAL)
		{
			tracker.heal(key, hitsplat.getAmount(), client.getTickCount());
			return;
		}
		if (hitsplat.getHitsplatType() == HitsplatID.DAMAGE_OTHER || hitsplat.getHitsplatType() == HitsplatID.POISON)
		{
			// poison and other players' damage lower the HP too; VENOM, BLEED, BURN and DISEASE were not measured
			tracker.otherDamage(key, hitsplat.getAmount(), client.getTickCount());
			return;
		}
		if (!hitsplat.isMine())
		{
			return;
		}
		final int npcId = npc.getId();
		npcs.put(key, npc);
		final int amount = hitsplat.getAmount();
		final DamageTracker.Hit hit = tracker.ownHit(key, npcId, healthOf(npcId), amount,
			client.getTickCount());
		if (client.getVarpValue(VarPlayerID.DROPCANNON) != 0)
		{
			// a cannonball's hitsplat is labelled as the player's own, so nothing that lands now is read as an
			// attack's result: no reset, no learning, no settling of the tenths (the HP and the entry were used up)
			return;
		}
		if (hit.landing.odd)
		{
			// a second hitsplat on one attack, or more than read: the tenths followed may be off (and are no longer saved)
			carryStates = XpCarry.ALL;
			saveTenths();
		}
		// a thrall's hit is labelled as the player's own and gives no XP: a hit it may have made teaches nothing
		final boolean mayBeThrall = amount <= THRALL_MAX && client.getVarbitValue(VarbitID.ARCEUUS_RESURRECTION_ACTIVE) != 0;
		final InFlight.Entry only = hit.landing.only;
		final boolean clean = only != null && !mayBeThrall && !learner.beyondRange(npcId) && !cleanHits.containsKey(key)
			&& (!hit.killing || (amount >= only.readLow && amount <= only.readHigh));
		cleanHits.put(key, clean ? new int[]{npcId, only.xpDelta, amount} : null);
		final InFlight.Entry settled = hit.landing.settled;
		if (settled == null || mayBeThrall || learner.beyondRange(npcId)
			|| !XpToDamage.anyConsistent(settled.xpDelta, amount, XpToDamage.ALL_KS))
		{
			return;
		}
		if (hit.killing && (amount < settled.readLow || amount > settled.readHigh))
		{
			// a killing hit's number may be cut to the HP left: it teaches only when it is exactly what was read
			return;
		}
		final long before = learner.mask(npcId);
		if (learner.narrow(npcId, settled.xpDelta, amount))
		{
			configManager.setConfiguration(CustomHealthbarsConfig.GROUP, LEARNED_KEY, learner.serialize());
		}
		if (learner.mask(npcId) != before)
		{
			// the bonus the reading used was wrong, so the tenths it followed are too
			carryStates = XpCarry.ALL;
		}
		else if (settled.dropSeq == dropSeq)
		{
			final int next = XpCarry.settle(settled.statesBefore, settled.xpDelta, settled.ks, amount);
			carryStates = next == 0 ? XpCarry.ALL : next;
		}
		saveTenths();
	}

	/**
	 * The tick's Attack + Strength + Defence XP, and Ranged XP when no cannon is set up: a second reading of a ranged or
	 * melee hit; 0 when it cannot be trusted as one: a spell (Magic XP). A dwarf multicannon gives Ranged XP only (never
	 * Hitpoints XP), so with one set up its Ranged XP is left out and the melee XP still reads.
	 */
	private int combatXp(int magicXp)
	{
		if (magicXp > 0)
		{
			return 0;
		}
		final int melee = tickXp.getOrDefault(Skill.ATTACK, 0) + tickXp.getOrDefault(Skill.STRENGTH, 0)
			+ tickXp.getOrDefault(Skill.DEFENCE, 0);
		return client.getVarpValue(VarPlayerID.DROPCANNON) != 0 ? melee : melee + tickXp.getOrDefault(Skill.RANGED, 0);
	}

	/**
	 * The tick's Magic XP as a powered staff's reading (2 per damage, no base), or 0 when it cannot be read as one: no
	 * Magic XP, Defence XP with it (defensive casting splits the XP), or a bonus not known as one step of at most k 20
	 * (beyond that a spell's base XP could pass for a bigger hit).
	 */
	private int poweredStaffXp(int magicXp, Set<Integer> possible)
	{
		if (magicXp <= 0 || tickXp.getOrDefault(Skill.DEFENCE, 0) > 0 || possible.size() != 1
			|| possible.iterator().next() > 20)
		{
			return 0;
		}
		return magicXp;
	}

	/** Keeps the followed tenths with the Hitpoints XP total they belong to, for the next login or world. */
	private void saveTenths()
	{
		final Integer total = lastXp.get(Skill.HITPOINTS);
		if (total == null || fakeHitpointsXp)
		{
			return;
		}
		final String value = total + ":" + carryStates;
		if (!value.equals(lastSavedTenths))
		{
			lastSavedTenths = value;
			configManager.setRSProfileConfiguration(CustomHealthbarsConfig.GROUP, TENTHS_KEY, value);
		}
	}

	/** Takes the tenths saved last time, only if the Hitpoints XP total is still exactly the one they belong to. */
	private void loadTenths(int totalBefore)
	{
		// a 0.0.1 save used the 20-state numbering: removed, never read
		configManager.unsetRSProfileConfiguration(CustomHealthbarsConfig.GROUP, OLD_TENTHS_KEY);
		final String saved = configManager.getRSProfileConfiguration(CustomHealthbarsConfig.GROUP, TENTHS_KEY);
		if (saved == null || carryStates != XpCarry.ALL)
		{
			return;
		}
		final int colon = saved.indexOf(':');
		try
		{
			final int total = Integer.parseInt(saved.substring(0, Math.max(0, colon)));
			final int states = Integer.parseInt(saved.substring(colon + 1));
			if (total == totalBefore && states != 0 && (states & ~XpCarry.ALL) == 0)
			{
				carryStates = states;
			}
		}
		catch (NumberFormatException e)
		{
			// a damaged save: the tenths are followed from scratch
		}
	}

	@Subscribe
	public void onNpcChanged(NpcChanged event)
	{
		final NPC npc = event.getNpc();
		tracker.changed(keyOf(npc), npc.getId(), healthOf(npc.getId()), client.getTickCount());
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		final long key = keyOf(event.getNpc());
		final DamageTracker.State gone = tracker.get(key);
		if (gone != null && gone.marked)
		{
			logMarkOff(gone, event.getNpc().getIndex(), client.getTickCount());
		}
		tracker.forget(key);
		npcs.remove(key);
		rebuildBars();
	}

	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		if (event.getActor() instanceof NPC)
		{
			tracker.died(keyOf((NPC) event.getActor()));
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		final GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING || state == GameState.CONNECTION_LOST)
		{
			resetAll();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (CustomHealthbarsConfig.GROUP.equals(event.getGroup()) && CustomHealthbarsConfig.SIDEBAR_ICON.equals(event.getKey()))
		{
			SwingUtilities.invokeLater(this::applyIcon);
		}
		if (CustomHealthbarsConfig.GROUP.equals(event.getGroup()) && "sidebarButton".equals(event.getKey()))
		{
			SwingUtilities.invokeLater(this::applyButton);
		}
		if (CustomHealthbarsConfig.GROUP.equals(event.getGroup()) && (isBarCardKey(event.getKey()) || isBossCardKey(event.getKey())
			|| "youTheme".equals(event.getKey())))
		{
			warmEngine();
		}
		if (CustomHealthbarsConfig.GROUP.equals(event.getGroup()) && "youTheme".equals(event.getKey()))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.setYou(config.youTheme());
				}
			});
		}
		if (CustomHealthbarsConfig.GROUP.equals(event.getGroup()) && isBarCardKey(event.getKey()))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.setBar(config.barTheme(), config.barTweaks(), config.barSize(),
						config.damageColour().getRGB() & 0xFFFFFF);
				}
			});
		}
		if (CustomHealthbarsConfig.GROUP.equals(event.getGroup()) && isBossCardKey(event.getKey()))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.setBoss(config.bossTheme(), config.bossTweaks(), config.inInstances(), config.withBossBar());
				}
			});
		}
	}

	/** The settings the panel's Health bar card shows: the theme, its tweaks, the size, the damage colour, the number. */
	private static boolean isBarCardKey(String key)
	{
		return "wideBars".equals(key) || "barTheme".equals(key) || "barTweaks".equals(key) || "barSize".equals(key) || "damageColour".equals(key) || "barNumber".equals(key);
	}

	/** The settings the card's Boss bar tab shows: the boss bar's theme and tweaks, and the two switches "At bosses". */
	private static boolean isBossCardKey(String key)
	{
		return "wideBars".equals(key) || "bossTheme".equals(key) || "bossTweaks".equals(key) || "inInstances".equals(key)
			|| "withBossBar".equals(key);
	}

	/** The "mark off" debug line: the mark ended, and whether the monster died. */
	private static void logMarkOff(DamageTracker.State state, int index, int tick)
	{
		log.debug("mark off: npc {} index {} tick {} died {}", state.npcId, index, tick, state.dying);
	}

	/** Re-decides every tracked monster. */
	private void refreshAll(int now)
	{
		if (tracker.takeExpired())
		{
			// an attack never landed: its reading may have been off (and what is saved follows what is trusted)
			carryStates = XpCarry.ALL;
			saveTenths();
		}
		for (DamageTracker.State state : new ArrayList<>(tracker.states()))
		{
			final NPC npc = npcs.get(state.key);
			if (npc == null)
			{
				continue;
			}
			final int ratio = readsHealth(state, npc.getHealthScale()) ? npc.getHealthRatio() : -1;
			final HpRange bar = state.max == null || state.max <= 0 ? null
				: HpRange.fromBar(ratio, npc.getHealthScale(), state.max);
			if (bar != null && ratio != 0 && bossBarIsOf(state, bar))
			{
				tracker.exact(state.key, client.getVarbitValue(VarbitID.HPBAR_HUD_HP), now);
			}
			final boolean slated = tracker.refresh(state.key, bar, ratio >= 0, ratio == 0, !active, now);
			if (!slated)
			{
				if (state.marked)
				{
					logMarkOff(state, npc.getIndex(), now);
				}
				state.marked = false;
			}
			else if (!state.marked)
			{
				state.marked = true;
				log.debug("mark on: npc {} index {} tick {} damage {} hp {}", state.npcId, npc.getIndex(), now,
					state.lowSum, state.hpHigh);
			}
			if (!slated && active && state.hp != null && !state.flight.isEmpty() && state.flight.lastFiredTick() == now
				&& state.lowSum > 0)
			{
				// an attack was entered this tick that kills the monster unless it has healed: read, but held
				final int low = state.hp.low(now);
				if (state.lowSum >= low)
				{
					log.debug("hold: npc {} index {} tick {} damage {} hp {} to {}", state.npcId, npc.getIndex(), now,
						state.lowSum, low, state.hpHigh);
				}
			}
		}
		if (tracker.takeHealingChanged())
		{
			configManager.setConfiguration(CustomHealthbarsConfig.GROUP, HEALING_KEY, tracker.healing().serialize());
		}
		final Map<Integer, ?> overrides = client.getSpriteOverrides();
		final boolean gameArt = overrides == null || !overrides.containsKey(SpriteID.StandardHealth30.FRONT);
		barsAllowed = active && gameArt;
		youAllowed = worldAllowed && gameArt;
		rebuildBars();
	}

	/**
	 * Lists one {@link BarSpot} for every tracked monster in {@link #npcs} while the plugin is active, keeping each
	 * monster's spot from tick to tick; a spot is made with the width last seen for its NPC id.
	 *
	 * <p>Choice: a monster whose NPC or state object was replaced under the same key, or whose NPC id changed (the
	 * tracker resets the same state object then), gets a new spot.
	 */
	private void rebuildBars()
	{
		final List<BarSpot> listed = new ArrayList<>();
		final Map<Long, BarSpot> kept = new HashMap<>();
		if (active)
		{
			for (DamageTracker.State state : tracker.states())
			{
				final NPC npc = npcs.get(state.key);
				if (npc == null)
				{
					continue;
				}
				BarSpot spot = barSpots.get(state.key);
				if (spot == null || spot.npc != npc || spot.state != state
					|| spot.npcId != state.npcId)
				{
					spot = new BarSpot(npc, state);
					spot.width = barWidths.getOrDefault(state.npcId, spot.width);
				}
				kept.put(state.key, spot);
				listed.add(spot);
			}
		}
		barSpots = kept;
		bars = listed;
	}

	/** The bars to draw this frame: one per tracked monster, empty while the plugin is not active. */
	List<BarSpot> bars()
	{
		return bars;
	}

	/** Remembers a bar width the game showed, for later monsters of that type. */
	void sawWidth(int npcId, int width)
	{
		barWidths.put(npcId, width);
	}

	/** Remembers the measured health bar width of a type that shows a second bar. */
	void sawHealthWidth(int npcId, int width)
	{
		barWidths.put(npcId, width);
		healthWidths.put(npcId, width);
	}

	/** Whether the game's ratio is of this monster's health, and not of a second bar it shows (a Void Flare's charge). */
	private boolean readsHealth(DamageTracker.State state, int scale)
	{
		final BarSpot spot = barSpots.get(state.key);
		if (spot != null && spot.measured)
		{
			return false;
		}
		final Integer width = healthWidths.get(state.npcId);
		return width == null || width == scale;
	}

	/** Whether the plugin is active (the guards allow it); the top boss bar reads it. */
	boolean active()
	{
		return active;
	}

	/** Whether the world allows Custom Healthbars (set at the tick); the top boss bar reads it. */
	boolean worldAllowed()
	{
		return worldAllowed;
	}

	/** Whether a bar may be drawn: the plugin is active and the game's standard bar is not overridden. */
	boolean barsAllowed()
	{
		return barsAllowed;
	}

	/**
	 * Whether the player's own bar may be drawn: the world allows Custom Healthbars and the game's standard bar is not
	 * overridden. It reads no attack, so the rules for instances and the boss bar do not apply.
	 */
	boolean youAllowed()
	{
		return youAllowed;
	}

	private void resetAll()
	{
		tracker.clear();
		npcs.clear();
		cleanHits.clear();
		bossHealth.clear();
		tickXp.clear();
		lastXp.clear();
		tickTarget = null;
		tickTargetSeen = false;
		lastSpecEnergy = -1;
		specDroppedLastTick = false;
		carryStates = XpCarry.ALL;
		fakeHitpointsXp = false;
		savedTenthsChecked = false;
		lastSavedTenths = null;
		barsAllowed = false;
		youAllowed = false;
		worldAllowed = false;
		rebuildBars();
		barOverlay.reset();
		bossBarOverlay.reset();
		testBarsOff();
	}

	/** A special attack this tick or the last: the energy fell, or the special bar is switched on. */
	private boolean readSpecial()
	{
		final int energy = client.getVarpValue(VarPlayerID.SA_ENERGY);
		final boolean dropped = lastSpecEnergy >= 0 && energy < lastSpecEnergy;
		final boolean used = dropped || specDroppedLastTick || client.getVarpValue(VarPlayerID.SA_ATTACK) != 0;
		specDroppedLastTick = dropped;
		lastSpecEnergy = energy;
		return used;
	}

	private int weaponId()
	{
		final ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		if (worn == null)
		{
			return -1;
		}
		final Item weapon = worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx());
		return weapon == null ? -1 : weapon.getId();
	}

	private boolean inInstance()
	{
		final WorldView view = client.getTopLevelWorldView();
		return view != null && view.isInstance();
	}

	/** The game's boss health bar is up: its base HP varbit is set only while that bar shows. */
	private boolean bossBarShown()
	{
		return client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP) > 0;
	}

	/** Read at the game tick, when all of the bar's values of that tick are in. */
	private void noteBossHealth()
	{
		final int max = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
		final int npcId = client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC);
		if (max > 1 && npcId > 0 && client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS) == 1)
		{
			bossHealth.put(npcId, max);
		}
	}

	/**
	 * Whether the game's own boss bar is about this monster, so that its number is the monster's HP: the same id and
	 * maximum, no other tracked monster of that id, and a number the monster's own bar ({@code bar}) allows. The number
	 * changes on the tick of the hit (99 of 99 in a recorded Yama fight).
	 *
	 * <p>Why: a boss's bar is far too coarse to count by (Yama: 21 HP a step), and a phase upsets the count. On
	 * 2026-12-22 a last hit of 12 on 12 HP was not called a kill shot.
	 */
	private boolean bossBarIsOf(DamageTracker.State state, HpRange bar)
	{
		final int hp = client.getVarbitValue(VarbitID.HPBAR_HUD_HP);
		if (hp <= 0 || hp < bar.low || hp > bar.high || client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS) != 1
			|| client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC) != state.npcId
			|| client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP) != state.max)
		{
			return false;
		}
		for (DamageTracker.State other : tracker.states())
		{
			if (other != state && other.npcId == state.npcId)
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * A monster's maximum hitpoints: RuneLite's number, or for a boss missing from its list (Yama, 14176) the one of the
	 * game's own boss bar; null or 0 when neither is known.
	 */
	private Integer healthOf(int npcId)
	{
		final Integer known = npcManager.getHealth(npcId);
		final Integer shown = known == null || known <= 0 ? bossHealth.get(npcId) : null;
		return shown == null ? known : shown;
	}

	private static long keyOf(NPC npc)
	{
		final WorldView view = npc.getWorldView();
		return DamageTracker.key(view == null ? -1 : view.getId(), npc.getIndex());
	}
}
