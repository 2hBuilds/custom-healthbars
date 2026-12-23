package com.customhealthbars;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSlider;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.LinkBrowser;

/**
 * The sidebar panel: one card whose top row ends with the support pair (STANDARD A4), the Health bar card; and the
 * settings menu the settings icon opens (A5). Every part of it lives on the Swing thread.
 */
public class CustomHealthbarsPanel extends PluginPanel
{
	/** The plugin's GitHub page, what the menu header's fourth mark opens. */
	static final String GITHUB_URL = "https://github.com/2hBuilds/custom-healthbars";

	/** The menu's rows. */
	static final String RESET_TEXT = "Reset to default";
	static final String OK_TEXT = "OK";

	/** The card's padding, in px. */
	private static final int PADDING = 8;
	/** The gap between a card's rows, in px. */
	private static final int ROW_GAP = 6;
	/** The sidebar's content width, in px: nothing in the card asks for more. */
	private static final int CONTENT_WIDTH = 213;
	private static final String BAR_HEADLINE = "Health bar";
	/** The rule's grey, and a hint's. */
	private static final Color RULE = new Color(70, 70, 70);
	private static final Color HINT_GREY = new Color(135, 135, 135);
	/** The settings icon's size, in px. */
	private static final int ICON_SIZE = 12;
	/** The Health bar card: its link, its hover texts, the gaps of its grid of tiles, the card's ground and the grey. */
	private static final String TEST_TEXT = "Test bars";
	private static final String TEST_TIP = "Shows test bars on the game screen until you untick this. "
		+ "A real boss bar unticks it.";
	/**
	 * The words over the preview's two bars, each after a square of the colour it is about. Damage that is unsure has no
	 * bar of its own here (the user, 2026-12-21): the first one's hover text says it.
	 */
	static final String[] STATE_WORDS = {"Damage on its way", "Kill shot: this hit should kill"};
	private static final String[] STATE_TIPS = {"What your XP drop says you hit, shown before the hit lands. A fainter "
		+ "part is a maybe: one attack hit several monsters.", "The damage on its way is enough to kill it."};
	/** The tab "You": the word over its bar, its hover text, its tiles' picture tip and its Game tile's. */
	private static final String[] YOU_WORDS = {"Your health"};
	private static final String[] YOU_WORD_TIPS = {"The bar over your own character."};
	private static final String YOU_PICTURE_TIP = "Your own bar in the chosen theme, larger than in game.";
	private static final String YOU_GAME_BLURB = "The game's own bar.";
	private static final String BOSS_PICTURE_TIP = "The game's top boss bar in the chosen theme.";
	private static final String MONSTER_PICTURE_TIP = "The bars over monsters in the chosen theme, larger than in game.";
	private static final String GAME_BLURB = "The game's own bar with the damage on its way added.";
	private static final int TILE_COLUMN_GAP = 5;
	private static final int TILE_ROW_GAP = 6;
	private static final int PICTURE_GAP = 4;
	/** The block "Customise": a row's word width, the gap between choices and rows, a choice's padding, its line. */
	private static final int WORD_WIDTH = 46;
	private static final int CHOICE_GAP = 4;
	private static final int CHOICE_PAD = 3;
	private static final int CARD_INSIDE = 193;
	private static final String GAME_NOTE = "Fill, glow and emblem show on a theme, not on Game.";
	/** The Boss bar tab: its notes, its first tile, the fold's link, the switches "At bosses" and their caption. */
	private static final String SAME_NOTE = "Uses the monsters' look.";
	private static final String SAME_TEXT = "Same on both bars";
	private static final String SAME_TIP = "A theme you click changes the bars over monsters and the boss bar together. "
		+ "Untick it to give each its own.";
	private static final String SHOW_TEXT = "Show";
	private static final String HIDE_TEXT = "Hide";
	private static final String FOLD_TIP = "Show or hide the Customise rows.";
	private static final String INSTANCES_TIP = "Show health bars in instanced areas (most boss rooms).";
	private static final String BOSS_BAR_TIP = "Show the damage on its way while the game's boss health bar is showing.";
	private static final String AT_BOSSES_NOTE = "The damage on its way and the kill shot at a boss need these.";
	private static final String[] EMBLEM_NAMES = {"Skull", "Crosshair", "Flame", "Heart", "Snowflake", "Star"};
	private static final String[] SIZE_TIPS = {"The game's own size.", "A little larger.", "Larger, with the emblem."};
	private static final String LIGHT_TIP = "How much light the picture throws below the bar: 0 none, 100 the picture's own, "
		+ "150 more.";
	/** A press on the settings icon this soon after the menu closed is the press that closed it, not a new open. */
	private static final long REOPEN_GUARD_NANOS = 250_000_000L;

	private final Runnable resetToDefault;
	private final Supplier<CustomHealthbarsConfig.SidebarIcon> current;
	private final SupportLinks support;
	private final SidebarIconMenu<CustomHealthbarsConfig.SidebarIcon> iconMenu;
	private final JPopupMenu menu;
	private long closedAtNanos = System.nanoTime() - 2 * REOPEN_GUARD_NANOS;
	/** The icon the menu was last opened from. */
	private JLabel openedFrom;
	private final Consumer<BarThemeChoice> writeTheme;
	private final Consumer<Boolean> writeTest;
	private final BiFunction<BarTheme, Integer, BufferedImage> plaque;
	private final Consumer<String> writeTweaks;
	private final Consumer<BarSize> writeSize;
	private final ColourPicker picker;
	private final Consumer<BossThemeChoice> writeBossTheme;
	private final Consumer<String> writeBossTweaks;
	private final Consumer<Boolean> writeInstances;
	private final Consumer<Boolean> writeBossBar;
	/** How long a drag in the picker waits before its latest colour is written. */
	private static final int DRAG_WRITE_MS = 100;
	/** What the timer writes: the latest colour of the picker open now, or null. */
	private Runnable dragWrite;
	/** The one pacing timer of the picker's drags: not repeating; its action writes the latest colour told. */
	final Timer timer = new Timer(DRAG_WRITE_MS, e ->
	{
		if (dragWrite != null)
		{
			dragWrite.run();
		}
	});

	/**
	 * The block "Customise" of the Monsters tab: its five rows' choices, in order (Fill: Theme, the swatch; Glow: Theme,
	 * Off, the swatch; Emblem: Theme, None, the six pictures; Size: the three sizes; Damage: Marker, the swatch), the
	 * line shown with the Game theme, the tweaks as last set or pressed, and the size.
	 */
	final List<JLabel> fillChoices = new ArrayList<>();
	final List<JLabel> glowChoices = new ArrayList<>();
	final List<JLabel> emblemChoices = new ArrayList<>();
	final List<JLabel> sizeChoices = new ArrayList<>();
	final List<JLabel> damageChoices = new ArrayList<>();
	final JLabel gameNote = new WrapLabel(GAME_NOTE);
	BarTweaks tweaks = BarTweaks.NONE;
	private BarSize chosenSize = BarSize.GAME;
	private final Swatch fillSwatch = new Swatch(false, Swatch.FILL);
	private final Swatch glowSwatch = new Swatch(false, Swatch.GLOW);
	private final Swatch damageSwatch = new Swatch(false, Swatch.DAMAGE);
	/** The Monsters tab's Customise rows, folded away with the Boss bar tab's. */
	private final JPanel monstersRows = new JPanel();

	/** The two tabs, which one is open, and their blocks. */
	final JLabel monstersTab = choice("Monsters", null, "The bars over monsters.", FontManager.getDefaultFont()
		.deriveFont(11f), () -> openTab(0));
	final JLabel bossTab = choice("Boss bar", null, "The game's top boss bar.", FontManager.getDefaultFont()
		.deriveFont(11f), () -> openTab(1));
	final JLabel youTab = choice("You", null, "The bar over your own character.", FontManager.getDefaultFont()
		.deriveFont(11f), () -> openTab(2));
	boolean bossTabOpen;
	/** The tab "You": its block, tiles (one per theme choice), preview, words and marked theme. */
	final JPanel youBlock = new JPanel();
	final JPanel[] youTiles = new JPanel[BarThemeChoice.values().length];
	final JLabel[] youTileNames = new JLabel[BarThemeChoice.values().length];
	private final JLabel[] youTilePictures = new JLabel[BarThemeChoice.values().length];
	final JLabel youPicture = new JLabel();
	final List<JLabel> youWords = new ArrayList<>();
	BarThemeChoice youChosen = BarThemeChoice.GAME;
	private final Consumer<BarThemeChoice> writeYou;
	/** The chip colour and {@link Engine#stretch} the "You" tiles were drawn with; -2 before they were. */
	private int youTileChip = -2;
	private boolean youTileStretch;
	final JPanel monstersBlock = new JPanel();
	final JPanel bossBlock = new JPanel();

	/** The fold of both tabs' Customise rows: its two links (one per tab) and whether it is open. Not stored. */
	final JLabel customiseLink = new JLabel(SHOW_TEXT);
	final JLabel bossCustomiseLink = new JLabel(SHOW_TEXT);
	boolean customiseOpen;

	/**
	 * The Boss bar tab: its fifteen tiles ("Same as monsters", one per theme choice, then the Inferno), their
	 * names and pictures, the chosen one, its Customise rows (Fill, Glow, Emblem and Damage, as the Monsters tab's; only
	 * Damage and Light for a picture theme) and the tweaks as last set or pressed, the two notes shown instead of or under them,
	 * and the switches "At bosses" (On, then Off).
	 */
	final JPanel[] bossTiles = new JPanel[BarThemeChoice.values().length];
	final JLabel[] bossTileNames = new JLabel[BarThemeChoice.values().length];
	private final JLabel[] bossTilePictures = new JLabel[BarThemeChoice.values().length];
	/** The tick box "Same on both bars", one a tab: the boss bar's setting is "Same as monsters". */
	final JCheckBox sameOnMonsters = new JCheckBox(SAME_TEXT);
	final JCheckBox sameOnBoss = new JCheckBox(SAME_TEXT);
	BossThemeChoice bossChosen = BossThemeChoice.SAME;
	final JPanel bossRows = new JPanel();
	final List<JLabel> bossFillChoices = new ArrayList<>();
	final List<JLabel> bossGlowChoices = new ArrayList<>();
	final List<JLabel> bossEmblemChoices = new ArrayList<>();
	final List<JLabel> bossDamageChoices = new ArrayList<>();
	final List<JLabel> instancesChoices = new ArrayList<>();
	final List<JLabel> bossBarChoices = new ArrayList<>();
	BarTweaks bossTweaks = BarTweaks.NONE;
	/** The Boss bar tab's row "Light" (a picture theme only): the light the glass throws below the bar, 0..150. */
	final JSlider lightSlider = new JSlider(0, BarTweaks.LIGHT_MAX, BarTweaks.LIGHT_DEFAULT);
	/** A key is down on the Light slider: its changes are written when it comes up (or the slider loses the focus). */
	private boolean lightKeyHeld;
	final JLabel sameNote = new WrapLabel(SAME_NOTE);
	final JLabel bossGameNote = new WrapLabel(GAME_NOTE);
	private final Swatch bossFillSwatch = new Swatch(true, Swatch.FILL);
	private final Swatch bossGlowSwatch = new Swatch(true, Swatch.GLOW);
	private final Swatch bossDamageSwatch = new Swatch(true, Swatch.DAMAGE);
	private boolean inInstances;
	private boolean withBossBar;
	/** The texts of both looks' tweaks and the damage colour, as last set; the grey before the first setBar. */
	private String tweaksText = "";
	private String bossTweaksText = "";
	private int damageRgb = ColorScheme.LIGHT_GRAY_COLOR.getRGB() & 0xFFFFFF;
	/** The chip and damage colour the boss tiles were drawn with; -2 before they were. */
	private int bossTileChip = -2;
	private int bossTileDamage = -2;

	/** The Health bar card: its tiles (one per theme choice, in order), their names, pictures, link and choice. */
	final JPanel[] tiles = new JPanel[BarThemeChoice.values().length];
	final JLabel[] tileNames = new JLabel[BarThemeChoice.values().length];
	private final JLabel[] tilePictures = new JLabel[BarThemeChoice.values().length];
	final JLabel plaquePicture = new JLabel();
	final JLabel statesPicture = new JLabel();
	/** The words over the bars of the two pictures, with their colour squares. */
	final List<JLabel> bossWords = new ArrayList<>();
	final List<JLabel> monsterWords = new ArrayList<>();
	final JCheckBox testBars = new JCheckBox(TEST_TEXT);
	/** The marked theme, null before the first {@link #setBar}. */
	BarThemeChoice chosen;
	/** The chip and damage colour the tile pictures were drawn with, -2 before they were. */
	private int tileChip = -2;
	private int tileDamage = -2;
	/** {@link Engine#stretch} as the monster tiles were made. */
	private boolean tileStretch;

	/**
	 * @param resetToDefault what "Reset to default" does: puts the plugin's settings back to their defaults
	 * @param current the stored "Sidebar icon" choice, read each time the menu opens
	 * @param write writes the "Sidebar icon" setting
	 * @param writeTheme saves the "Theme" setting
	 * @param writeTest turns the sample bars on the game screen on or off; not saved
	 * @param plaque a boss's plaque picture for a theme and a damage colour (called on the Swing thread)
	 * @param writeTweaks saves the "Theme tweaks" setting
	 * @param writeSize saves the "Size" setting
	 * @param picker opens a colour picker for the fill, glow and damage swatches
	 * @param writeBossTheme saves the "Boss bar theme" setting
	 * @param writeBossTweaks saves the "Boss bar tweaks" setting
	 * @param writeInstances saves the "Work in instances" setting
	 * @param writeBossBar saves the "Work with a boss bar" setting
	 * @param writeYou saves the "Your bar's theme" setting
	 */
	CustomHealthbarsPanel(Runnable resetToDefault, Supplier<CustomHealthbarsConfig.SidebarIcon> current,
		Consumer<CustomHealthbarsConfig.SidebarIcon> write,
		Consumer<BarThemeChoice> writeTheme, Consumer<Boolean> writeTest, BiFunction<BarTheme, Integer, BufferedImage> plaque,
		Consumer<String> writeTweaks, Consumer<BarSize> writeSize, ColourPicker picker,
		Consumer<BossThemeChoice> writeBossTheme, Consumer<String> writeBossTweaks, Consumer<Boolean> writeInstances,
		Consumer<Boolean> writeBossBar, Consumer<BarThemeChoice> writeYou)
	{
		super();
		this.resetToDefault = resetToDefault;
		this.current = current;
		this.writeTheme = writeTheme;
		this.writeTest = writeTest;
		this.plaque = plaque;
		this.writeTweaks = writeTweaks;
		this.writeSize = writeSize;
		this.picker = picker;
		this.writeBossTheme = writeBossTheme;
		this.writeBossTweaks = writeBossTweaks;
		this.writeInstances = writeInstances;
		this.writeBossBar = writeBossBar;
		this.writeYou = writeYou;
		this.iconMenu = new SidebarIconMenu<>(CustomHealthbarsConfig.SidebarIcon.values(), NavIcon::create, write);
		this.support = new SupportLinks("2h Custom Healthbars", Version.CURRENT, GITHUB_URL, LinkBrowser::browse, this::closeMenu);
		this.menu = buildMenu();

		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARKER_GRAY_COLOR);
		setBorder(new EmptyBorder(PADDING, PADDING, PADDING, PADDING));
		final JPanel column = new JPanel(new BorderLayout(0, PADDING));
		column.setOpaque(false);
		column.add(barCard(), BorderLayout.NORTH);
		add(column, BorderLayout.NORTH);
	}

	/**
	 * The Health bar card: the top row (the title, the support pair at its right end), the three tabs, the row "Preview"
	 * with the tick box "Test bars", the open tab's own picture (a boss's two bars or a monster's, each with its
	 * words), a rule, then the open tab's block.
	 *
	 * <p>Choice: the pictures stay empty until the first {@link #setBar}.
	 * <p>Choice: a press on a tile marks it at once and writes the setting; the pictures follow when the setting's
	 * change comes back.
	 */
	private JPanel barCard()
	{
		final JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(ColorScheme.DARK_GRAY_COLOR);
		card.setBorder(new EmptyBorder(PADDING, PADDING, PADDING, PADDING));

		final JPanel topRow = new JPanel(new BorderLayout());
		topRow.setOpaque(false);
		topRow.add(label(BAR_HEADLINE, FontManager.getDefaultBoldFont().deriveFont(13f), Color.WHITE), BorderLayout.CENTER);
		topRow.add(support.supportPair(settingsIcon()), BorderLayout.EAST);
		card.add(full(topRow));

		final JPanel tabRow = new JPanel(new GridLayout(1, 3, CHOICE_GAP, 0));
		tabRow.setOpaque(false);
		tabRow.add(monstersTab);
		tabRow.add(bossTab);
		tabRow.add(youTab);
		card.add(Box.createVerticalStrut(ROW_GAP));
		card.add(full(tabRow));

		final Font small = FontManager.getDefaultFont().deriveFont(11f);
		final JPanel previewRow = new JPanel(new BorderLayout());
		previewRow.setOpaque(false);
		previewRow.add(label("Preview", small, ColorScheme.LIGHT_GRAY_COLOR), BorderLayout.CENTER);
		tickBox(testBars, TEST_TIP, small, () -> writeTest.accept(testBars.isSelected()));
		previewRow.add(testBars, BorderLayout.EAST);
		card.add(Box.createVerticalStrut(ROW_GAP));
		card.add(full(previewRow));

		plaquePicture.setToolTipText(BOSS_PICTURE_TIP);
		statesPicture.setToolTipText(MONSTER_PICTURE_TIP);
		stateWords(plaquePicture, bossWords, small, STATE_WORDS, STATE_TIPS);
		stateWords(statesPicture, monsterWords, small, STATE_WORDS, STATE_TIPS);
		youPicture.setToolTipText(YOU_PICTURE_TIP);
		stateWords(youPicture, youWords, small, YOU_WORDS, YOU_WORD_TIPS);
		card.add(Box.createVerticalStrut(PICTURE_GAP));
		card.add(full(plaquePicture));
		card.add(full(statesPicture));
		card.add(full(youPicture));
		card.add(Box.createVerticalStrut(PADDING));
		card.add(full(rule()));

		monstersBlock.setLayout(new BoxLayout(monstersBlock, BoxLayout.Y_AXIS));
		monstersBlock.setOpaque(false);
		monstersBlock.add(Box.createVerticalStrut(ROW_GAP));
		monstersBlock.add(full(themesRow(sameOnMonsters, small)));
		monstersBlock.add(Box.createVerticalStrut(ROW_GAP));
		final BarThemeChoice[] choices = BarThemeChoice.values();
		final JPanel grid = new JPanel(new GridLayout(0, 2, TILE_COLUMN_GAP, TILE_ROW_GAP));
		grid.setOpaque(false);
		for (int i = 0; i < choices.length; i++)
		{
			final BarThemeChoice choice = choices[i];
			grid.add(tile(i, choice.toString(), choice == BarThemeChoice.GAME ? GAME_BLURB : choice.theme.blurb, small,
				tiles, tileNames, tilePictures, () ->
				{
					mark(choice);
					writeTheme.accept(choice);
				}));
		}
		monstersBlock.add(full(grid));
		customise(monstersBlock, small);
		card.add(full(monstersBlock));

		bossBlock.setLayout(new BoxLayout(bossBlock, BoxLayout.Y_AXIS));
		bossBlock.setOpaque(false);
		bossBlock.add(Box.createVerticalStrut(ROW_GAP));
		bossBlock.add(full(themesRow(sameOnBoss, small)));
		bossBlock.add(Box.createVerticalStrut(ROW_GAP));
		final JPanel bossGrid = new JPanel(new GridLayout(0, 2, TILE_COLUMN_GAP, TILE_ROW_GAP));
		bossGrid.setOpaque(false);
		for (int i = 0; i < choices.length; i++)
		{
			final BarThemeChoice choice = choices[i];
			bossGrid.add(tile(i, choice.toString(), choice == BarThemeChoice.GAME ? GAME_BLURB : choice.theme.blurb, small,
				bossTiles, bossTileNames, bossTilePictures, () ->
				{
					if (bossChosen == BossThemeChoice.SAME)
					{
						mark(choice);
						writeTheme.accept(choice);
					}
					else
					{
						markBoss(ownOf(choice));
						writeBossTheme.accept(bossChosen);
					}
					markCustom();
				}));
		}
		bossBlock.add(full(bossGrid));
		bossCustomise(bossBlock, small);
		atBosses(bossBlock, small);
		card.add(full(bossBlock));

		youBlock(small);
		card.add(full(youBlock));

		markCustom();
		openTab(0);
		return card;
	}

	/** The tab "You": the word "Themes" and the tiles. No Customise, no tick box. */
	private void youBlock(Font small)
	{
		youBlock.setLayout(new BoxLayout(youBlock, BoxLayout.Y_AXIS));
		youBlock.setOpaque(false);
		youBlock.add(Box.createVerticalStrut(ROW_GAP));
		youBlock.add(full(label("Themes", small, ColorScheme.LIGHT_GRAY_COLOR)));
		youBlock.add(Box.createVerticalStrut(ROW_GAP));
		final JPanel grid = new JPanel(new GridLayout(0, 2, TILE_COLUMN_GAP, TILE_ROW_GAP));
		grid.setOpaque(false);
		final BarThemeChoice[] choices = BarThemeChoice.values();
		for (int i = 0; i < choices.length; i++)
		{
			final BarThemeChoice choice = choices[i];
			grid.add(tile(i, choice.toString(), choice == BarThemeChoice.GAME ? YOU_GAME_BLURB : choice.theme.blurb, small,
				youTiles, youTileNames, youTilePictures, () ->
				{
					markYou(choice);
					writeYou.accept(choice);
				}));
		}
		youBlock.add(full(grid));
		markYou(youChosen);
	}

	private void markYou(BarThemeChoice choice)
	{
		youChosen = choice;
		markTiles(youTiles, youTileNames, choice.ordinal());
	}

	/** "Your bar's theme" (Swing thread): its tile is marked and, once {@link #setBar} has run, its preview made again. */
	void setYou(BarThemeChoice theme)
	{
		markYou(theme);
		if (chosen != null)
		{
			drawYou();
		}
	}

	/** The "You" preview in its theme at the chosen size, and its tiles when the damage colour or "Wide bars" changed. */
	private void drawYou()
	{
		youPicture.setIcon(new ImageIcon(BarPreview.you(youChosen.theme, damageRgb, chosenSize)));
		colourWords(youWords, BarPreview.youColours(youChosen.theme, damageRgb));
		if (damageRgb != youTileChip || youTileStretch != Engine.stretch)
		{
			youTileChip = damageRgb;
			youTileStretch = Engine.stretch;
			final BarThemeChoice[] choices = BarThemeChoice.values();
			for (int i = 0; i < choices.length; i++)
			{
				youTilePictures[i].setIcon(new ImageIcon(BarPreview.youTile(choices[i].theme, damageRgb)));
			}
		}
	}

	/** The word "Themes" and, at the row's right end, the tab's tick box "Same on both bars". */
	private JPanel themesRow(JCheckBox same, Font font)
	{
		final JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		row.add(label("Themes", font, ColorScheme.LIGHT_GRAY_COLOR), BorderLayout.CENTER);
		tickBox(same, SAME_TIP, font, () -> sameOnBoth(same.isSelected()));
		row.add(same, BorderLayout.EAST);
		return row;
	}

	private static void tickBox(JCheckBox box, String tip, Font font, Runnable press)
	{
		box.setFont(font);
		box.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		box.setToolTipText(tip);
		box.setOpaque(false);
		box.setFocusPainted(false);
		box.setBorder(new EmptyBorder(0, 0, 0, 0));
		box.addActionListener(e -> press.run());
	}

	/**
	 * "Same on both bars" pressed. Ticked: both bars take the open tab's look. Unticked: the boss bar keeps the look it
	 * shows, now as its own.
	 */
	private void sameOnBoth(boolean on)
	{
		if (!on)
		{
			bossTweaksText = tweaksText;
			bossTweaks = tweaks;
			markBoss(ownOf(chosen));
			writeBossTweaks.accept(tweaksText);
		}
		else
		{
			if (bossTabOpen)
			{
				final BarThemeChoice look = BarThemeChoice.valueOf(bossChosen.name());
				tweaksText = bossTweaksText;
				tweaks = bossTweaks;
				mark(look);
				writeTweaks.accept(tweaksText);
				writeTheme.accept(look);
			}
			markBoss(BossThemeChoice.SAME);
		}
		markCustom();
		writeBossTheme.accept(bossChosen);
	}

	/** The boss bar's own choice of a theme: the two lists have the same names. */
	private static BossThemeChoice ownOf(BarThemeChoice choice)
	{
		return BossThemeChoice.valueOf(choice.name());
	}

	/** A rule across the card: one grey pixel high. */
	private static JPanel rule()
	{
		final JPanel rule = new JPanel();
		rule.setBackground(RULE);
		rule.setPreferredSize(new Dimension(1, 1));
		return rule;
	}

	/** Ticks or unticks "Test bars" without telling the plugin (Swing thread). */
	void setTestBars(boolean on)
	{
		testBars.setSelected(on);
	}

	/** A link in the card's grey, white under the mouse, with a hand cursor; a press runs {@code press}. */
	private static void link(JLabel link, String tip, Font font, Runnable press)
	{
		link.setFont(font);
		link.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		link.setToolTipText(tip);
		link.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		link.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				press.run();
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				link.setForeground(Color.WHITE);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				link.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			}
		});
	}

	/**
	 * Puts the words over a preview picture's bars: each in the empty rows its part of the picture begins with.
	 */
	private static void stateWords(JLabel picture, List<JLabel> words, Font font, String[] texts, String[] tips)
	{
		picture.setHorizontalAlignment(SwingConstants.CENTER);
		picture.setLayout(new GridLayout(texts.length, 1));
		for (int k = 0; k < texts.length; k++)
		{
			final JLabel word = label(texts[k], font, ColorScheme.LIGHT_GRAY_COLOR);
			word.setToolTipText(tips[k]);
			word.setHorizontalAlignment(SwingConstants.CENTER);
			word.setVerticalAlignment(SwingConstants.TOP);
			word.setIconTextGap(5);
			words.add(word);
			picture.add(word);
		}
	}

	/** The colour squares before a preview's words. */
	private static void colourWords(List<JLabel> words, int[] colours)
	{
		for (int k = 0; k < words.size(); k++)
		{
			final BufferedImage square = new BufferedImage(9, 9, BufferedImage.TYPE_INT_RGB);
			for (int p = 0; p < 81; p++)
			{
				final boolean line = p % 9 == 0 || p % 9 == 8 || p < 9 || p >= 72;
				square.setRGB(p % 9, p / 9, line ? 0xA5A5A5 : colours[k]);
			}
			words.get(k).setIcon(new ImageIcon(square));
		}
	}

	/**
	 * A tab pressed (0 Monsters, 1 Boss bar, 2 You): its block and its preview shown, the others' hidden, the tabs marked. Writes nothing, draws no
	 * picture.
	 */
	private void openTab(int tab)
	{
		bossTabOpen = tab == 1;
		reveal(monstersBlock, tab == 0);
		reveal(bossBlock, tab == 1);
		reveal(youBlock, tab == 2);
		reveal(statesPicture, tab == 0);
		reveal(plaquePicture, tab == 1);
		reveal(youPicture, tab == 2);
		markRow(Arrays.asList(monstersTab, bossTab, youTab), tab);
		revalidate();
		repaint();
	}

	/** The fold's link pressed: both tabs' Customise rows shown or hidden. Writes nothing, draws no picture. */
	private void toggleCustomise()
	{
		customiseOpen = !customiseOpen;
		markCustom();
	}

	/**
	 * The heading "Customise" of a tab's block, after a rule: the word, and at its right end the fold's link.
	 */
	private void customiseHeading(JPanel block, JLabel link, Font small)
	{
		block.add(Box.createVerticalStrut(PADDING));
		block.add(full(rule()));
		block.add(Box.createVerticalStrut(ROW_GAP));
		final JPanel heading = new JPanel(new BorderLayout());
		heading.setOpaque(false);
		heading.add(label("Customise", small, ColorScheme.LIGHT_GRAY_COLOR), BorderLayout.CENTER);
		link(link, FOLD_TIP, small, this::toggleCustomise);
		heading.add(link, BorderLayout.EAST);
		block.add(full(heading));
	}

	/**
	 * The Monsters tab's block "Customise": a rule, its heading, then the rows Fill, Glow, Emblem, Size and Damage, and
	 * the grey line shown with the Game theme; rows and line folded away until the fold is opened.
	 *
	 * <p>Choice: the rows stand 4 px apart, as their choices do; the Game line is the hint's grey.
	 * <p>Choice: a colour the picker tells as it closes is written like one it tells while open, unless it is the
	 * colour already kept.
	 */
	private void customise(JPanel block, Font small)
	{
		customiseHeading(block, customiseLink, small);
		tweakChoices(false, small, fillChoices, glowChoices, emblemChoices, damageChoices);
		final BarSize[] sizes = BarSize.values();
		for (int i = 0; i < sizes.length; i++)
		{
			final BarSize size = sizes[i];
			sizeChoices.add(textChoice(size.toString(), SIZE_TIPS[i], small, () ->
			{
				chosenSize = size;
				markCustom();
				writeSize.accept(size);
			}));
		}
		rows(monstersRows, small, new String[]{"Fill", "Glow", "Emblem", "Size", "Damage"},
			Arrays.asList(fillChoices, glowChoices, emblemChoices, sizeChoices, damageChoices));
		block.add(full(monstersRows));
		note(gameNote, small, CHOICE_GAP);
		block.add(full(gameNote));
	}

	/**
	 * The Boss bar tab's block "Customise": a rule, its heading, then the rows Fill, Glow, Emblem and Damage (no Size:
	 * the game sets the top bar's size), the line "Same as monsters" shows instead, and the Game line; all folded away
	 * until the fold is opened.
	 *
	 * <p>Choice: the "Same as monsters" line stands 6 px under the heading, as the first row would.
	 */
	private void bossCustomise(JPanel block, Font small)
	{
		customiseHeading(block, bossCustomiseLink, small);
		tweakChoices(true, small, bossFillChoices, bossGlowChoices, bossEmblemChoices, bossDamageChoices);
		rows(bossRows, small, new String[]{"Fill", "Glow", "Emblem", "Damage"},
			Arrays.asList(bossFillChoices, bossGlowChoices, bossEmblemChoices, bossDamageChoices));
		bossRows.add(Box.createVerticalStrut(CHOICE_GAP));
		bossRows.add(full(lightRow(small)));
		block.add(full(bossRows));
		note(sameNote, small, ROW_GAP);
		block.add(full(sameNote));
		note(bossGameNote, small, CHOICE_GAP);
		block.add(full(bossGameNote));
	}

	/**
	 * The part "At bosses" of the Boss bar tab: a rule, its word, the two switches, then the caption. Never folded.
	 */
	private void atBosses(JPanel block, Font small)
	{
		block.add(Box.createVerticalStrut(PADDING));
		block.add(full(rule()));
		block.add(Box.createVerticalStrut(ROW_GAP));
		block.add(full(label("At bosses", small, ColorScheme.LIGHT_GRAY_COLOR)));
		block.add(Box.createVerticalStrut(ROW_GAP));
		block.add(full(switchRow("Work in instances", INSTANCES_TIP, small, instancesChoices, on ->
		{
			inInstances = on;
			markCustom();
			writeInstances.accept(on);
		})));
		block.add(Box.createVerticalStrut(CHOICE_GAP));
		block.add(full(switchRow("Work with a boss bar", BOSS_BAR_TIP, small, bossBarChoices, on ->
		{
			withBossBar = on;
			markCustom();
			writeBossBar.accept(on);
		})));
		final JLabel caption = new WrapLabel(AT_BOSSES_NOTE);
		note(caption, small, CHOICE_GAP);
		block.add(full(caption));
	}

	/** A switch's row: the setting's name at the left, "On" and "Off" at the right end, 4 px apart. */
	private JPanel switchRow(String name, String tip, Font small, List<JLabel> choices, Consumer<Boolean> press)
	{
		final JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		final JLabel word = label(name, small, ColorScheme.LIGHT_GRAY_COLOR);
		word.setToolTipText(tip);
		row.add(word, BorderLayout.CENTER);
		choices.add(textChoice("On", tip, small, () -> press.accept(true)));
		choices.add(textChoice("Off", tip, small, () -> press.accept(false)));
		final JPanel pair = new JPanel();
		pair.setLayout(new BoxLayout(pair, BoxLayout.X_AXIS));
		pair.setOpaque(false);
		pair.add(choices.get(0));
		pair.add(Box.createHorizontalStrut(CHOICE_GAP));
		pair.add(choices.get(1));
		row.add(pair, BorderLayout.EAST);
		return row;
	}

	/** A grey line of the card: plain 11 in the hint's grey, {@code gap} px under what is above it. */
	private static void note(JLabel note, Font small, int gap)
	{
		note.setFont(small);
		note.setForeground(HINT_GREY);
		note.setBorder(new EmptyBorder(gap, 0, 0, 0));
	}

	/**
	 * The choices of the rows Fill, Glow, Emblem and Damage of one tab, the same for both; a press works on that tab's
	 * tweaks and writes through its writer.
	 */
	private void tweakChoices(boolean boss, Font small, List<JLabel> fill, List<JLabel> glow, List<JLabel> emblems,
		List<JLabel> damage)
	{
		final Swatch fillSwatch = boss ? bossFillSwatch : this.fillSwatch;
		final Swatch glowSwatch = boss ? bossGlowSwatch : this.glowSwatch;
		final Swatch damageSwatch = boss ? bossDamageSwatch : this.damageSwatch;
		fill.add(textChoice("Theme", "The theme's own fill.", small, () -> setTweaks(boss, kept(boss).withFill(-1))));
		fill.add(swatchChoice(fillSwatch, "Pick a fill colour.", "Fill colour", rgb -> kept(boss).withFill(rgb)));
		glow.add(textChoice("Theme", "The theme's own glow.", small,
			() -> setTweaks(boss, kept(boss).withGlow(BarTweaks.THEME))));
		glow.add(textChoice("Off", "No glow.", small, () -> setTweaks(boss, kept(boss).withGlow(BarTweaks.GLOW_OFF))));
		glow.add(swatchChoice(glowSwatch, "Pick a glow colour.", "Glow colour", rgb -> kept(boss).withGlow(rgb)));
		emblems.add(textChoice("Theme", "The theme's own emblem.", small,
			() -> setTweaks(boss, kept(boss).withEmblem(null))));
		emblems.add(textChoice("None", "No emblem.", small,
			() -> setTweaks(boss, kept(boss).withEmblem(BarTweaks.NO_EMBLEM))));
		for (int i = 0; i < BarTweaks.EMBLEMS.length; i++)
		{
			final String emblem = BarTweaks.EMBLEMS[i];
			emblems.add(choice(null, new ImageIcon(emblemPicture(emblem)), EMBLEM_NAMES[i], small,
				() -> setTweaks(boss, kept(boss).withEmblem(emblem))));
		}
		damage.add(textChoice("Theme", "The theme's own colour, else the Damage colour setting.", small, () -> setTweaks(boss, kept(boss).withDamage(-1))));
		damage.add(swatchChoice(damageSwatch, "Pick a damage colour.", "Damage colour",
			rgb -> kept(boss).withDamage(rgb)));
	}

	/** A tab's rows, each its word and its choices, the first 6 px under the heading, the others 4 px apart. */
	private static void rows(JPanel into, Font small, String[] words, List<List<JLabel>> rows)
	{
		into.setLayout(new BoxLayout(into, BoxLayout.Y_AXIS));
		into.setOpaque(false);
		for (int r = 0; r < rows.size(); r++)
		{
			into.add(Box.createVerticalStrut(r == 0 ? ROW_GAP : CHOICE_GAP));
			into.add(full(customRow(words[r], rows.get(r), small)));
		}
	}

	/**
	 * The row "Light" of the Boss bar tab (a picture theme only): the word as a row's word, then the slider. A drag
	 * writes once, on its release; a held arrow key once, when it is released; a value set from the setting writes
	 * nothing.
	 */
	private JPanel lightRow(Font font)
	{
		final JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		final JLabel name = label("Light", font, ColorScheme.LIGHT_GRAY_COLOR);
		name.setVerticalAlignment(SwingConstants.TOP);
		name.setBorder(new EmptyBorder(1 + CHOICE_PAD, 0, 0, 0));
		name.setPreferredSize(new Dimension(WORD_WIDTH, name.getPreferredSize().height + 1 + CHOICE_PAD));
		row.add(name, BorderLayout.WEST);
		lightSlider.setOpaque(false);
		lightSlider.setToolTipText(LIGHT_TIP);
		lightSlider.addChangeListener(e ->
		{
			if (!lightSlider.getValueIsAdjusting() && !lightKeyHeld)
			{
				writeLight();
			}
		});
		lightSlider.addKeyListener(new KeyAdapter()
		{
			@Override
			public void keyPressed(KeyEvent e)
			{
				lightKeyHeld = true;
			}

			@Override
			public void keyReleased(KeyEvent e)
			{
				lightKeyHeld = false;
				writeLight();
			}
		});
		lightSlider.addFocusListener(new FocusAdapter()
		{
			@Override
			public void focusLost(FocusEvent e)
			{
				if (lightKeyHeld)
				{
					lightKeyHeld = false;
					writeLight();
				}
			}
		});
		row.add(lightSlider, BorderLayout.CENTER);
		return row;
	}

	/** Writes the slider's light when it differs from the kept tweaks' (one write per release, drag end or click). */
	private void writeLight()
	{
		if (lightSlider.getValue() != bossTweaks.light)
		{
			setTweaks(true, bossTweaks.withLight(lightSlider.getValue()));
		}
	}

	/** One row of the block: its word, 46 px wide, then its choices, wrapping to a second line if they must. */
	private static JPanel customRow(String word, List<JLabel> choices, Font font)
	{
		final JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		final JLabel name = label(word, font, ColorScheme.LIGHT_GRAY_COLOR);
		name.setVerticalAlignment(SwingConstants.TOP);
		name.setBorder(new EmptyBorder(1 + CHOICE_PAD, 0, 0, 0));
		name.setPreferredSize(new Dimension(WORD_WIDTH, name.getPreferredSize().height + 1 + CHOICE_PAD));
		row.add(name, BorderLayout.WEST);
		final Choices line = new Choices(CARD_INSIDE - WORD_WIDTH);
		for (JLabel choice : choices)
		{
			line.add(choice);
		}
		row.add(line, BorderLayout.CENTER);
		return row;
	}

	private static JLabel textChoice(String text, String tip, Font font, Runnable press)
	{
		return choice(text, null, tip, font, press);
	}

	/**
	 * A swatch: a press opens the picker on the colour the swatch shows. A colour the picker tells while open shows on
	 * the swatch at once and is written after a pause of {@link #DRAG_WRITE_MS} (one write for a run of colours); the
	 * close writes the colour it holds at once, but only if that is not what was written (or opened on) already. The
	 * swatch's tab says whose tweaks change and which writer writes them.
	 */
	private JLabel swatchChoice(Swatch swatch, String tip, String title, IntFunction<BarTweaks> with)
	{
		final JLabel self = choice(null, swatch, tip, null, null);
		self.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				final int opened = keptColour(swatch);
				// [0] the colour last told, [1] the colour last written (or opened on)
				final int[] colours = {opened, opened};
				timer.stop();
				picker.pick(self, title, new Color(opened), colour ->
				{
					colours[0] = colour.getRGB() & 0xFFFFFF;
					keep(swatch.boss, with.apply(colours[0]));
					markCustom();
					dragWrite = () ->
					{
						colours[1] = colours[0];
						writer(swatch.boss).accept(kept(swatch.boss).format());
					};
					timer.restart();
				}, colour ->
				{
					timer.stop();
					dragWrite = null;
					final int rgb = colour.getRGB() & 0xFFFFFF;
					if (rgb != colours[1])
					{
						colours[0] = rgb;
						colours[1] = rgb;
						setTweaks(swatch.boss, with.apply(rgb));
					}
				}, e.getLocationOnScreen());
			}
		});
		return self;
	}

	/**
	 * A choice: its words in plain 11, or its picture; 3 px of padding inside a 1 px line; a hand cursor; a press runs
	 * {@code press} (none for a swatch, whose press opens the picker).
	 */
	private static JLabel choice(String text, Icon icon, String tip, Font font, Runnable press)
	{
		final JLabel choice = new JLabel(text, icon, SwingConstants.CENTER);
		if (font != null)
		{
			choice.setFont(font);
		}
		choice.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		choice.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(RULE, 1),
			new EmptyBorder(CHOICE_PAD, CHOICE_PAD, CHOICE_PAD, CHOICE_PAD)));
		choice.setToolTipText(tip);
		choice.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		if (press != null)
		{
			choice.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mousePressed(MouseEvent e)
				{
					press.run();
				}
			});
		}
		return choice;
	}

	/** An emblem's 5 x 5 picture drawn twice as large in white. */
	private static BufferedImage emblemPicture(String emblem)
	{
		final String[] rows = BarArt.tiny(emblem);
		final BufferedImage image = new BufferedImage(2 * rows[0].length(), 2 * rows.length, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 2 * rows.length; y++)
		{
			for (int x = 0; x < 2 * rows[0].length(); x++)
			{
				if (rows[y / 2].charAt(x / 2) == '#')
				{
					image.setRGB(x, y, 0xFFFFFFFF);
				}
			}
		}
		return image;
	}

	/** A tab's tweaks as last set or pressed: the Boss bar tab's or the Monsters tab's. */
	private BarTweaks kept(boolean boss)
	{
		return boss ? bossTweaks : tweaks;
	}

	private void keep(boolean boss, BarTweaks next)
	{
		if (boss)
		{
			bossTweaks = next;
		}
		else
		{
			tweaks = next;
		}
	}

	/** A tab's writer of its tweaks: "Boss bar tweaks" or "Theme tweaks". */
	private Consumer<String> writer(boolean boss)
	{
		return boss ? writeBossTweaks : writeTweaks;
	}

	/** A pressed tweak: marked at once, then written. */
	private void setTweaks(boolean boss, BarTweaks next)
	{
		keep(boss, next);
		markCustom();
		writer(boss).accept(next.format());
	}

	/**
	 * The colour a swatch shows: the tweak's; else for the fill and the glow the tab's theme's base fill or glow, else
	 * grey 165; for the damage the damage colour.
	 */
	private int keptColour(Swatch swatch)
	{
		final BarTweaks t = kept(swatch.boss);
		final int tweak = swatch.part == Swatch.FILL ? t.fill : swatch.part == Swatch.GLOW ? t.glow : t.damage;
		if (tweak >= 0)
		{
			return tweak;
		}
		if (swatch.part == Swatch.DAMAGE)
		{
			return damageRgb;
		}
		final BarTheme theme = swatch.boss ? bossChosen.theme : chosen == null ? null : chosen.theme;
		final int own = theme == null ? -1 : swatch.part == Swatch.FILL ? (theme.fill == null ? -1 : theme.fill[2])
			: theme.glow;
		return own >= 0 ? own : ColorScheme.LIGHT_GRAY_COLOR.getRGB() & 0xFFFFFF;
	}

	/**
	 * Marks both tabs' rows from their kept tweaks, the size and the switches, colours the swatches, and shows the rows
	 * and notes the fold and the chosen themes allow.
	 */
	private void markCustom()
	{
		markTweaks(tweaks, fillChoices, glowChoices, emblemChoices, damageChoices);
		markRow(sizeChoices, chosenSize.ordinal());
		markTweaks(bossTweaks, bossFillChoices, bossGlowChoices, bossEmblemChoices, bossDamageChoices);
		lightSlider.setValue(bossTweaks.light);
		markRow(instancesChoices, inInstances ? 0 : 1);
		markRow(bossBarChoices, withBossBar ? 0 : 1);
		for (Swatch swatch : new Swatch[]{fillSwatch, glowSwatch, damageSwatch, bossFillSwatch, bossGlowSwatch,
			bossDamageSwatch})
		{
			swatch.rgb = keptColour(swatch);
		}
		customiseLink.setText(customiseOpen ? HIDE_TEXT : SHOW_TEXT);
		bossCustomiseLink.setText(customiseOpen ? HIDE_TEXT : SHOW_TEXT);
		reveal(monstersRows, customiseOpen);
		reveal(gameNote, customiseOpen && chosen == BarThemeChoice.GAME);
		reveal(bossRows, customiseOpen && bossChosen != BossThemeChoice.SAME);
		rowsOf(monstersRows, chosen == null ? null : chosen.theme, 9);
		rowsOf(bossRows, bossChosen.theme, 7);
		final boolean light = bossChosen.theme != null && bossChosen.theme.picture != null;
		bossRows.getComponent(8).setVisible(light && !bossChosen.theme.ownDamage);
		bossRows.getComponent(9).setVisible(light);
		reveal(sameNote, customiseOpen && bossChosen == BossThemeChoice.SAME);
		reveal(bossGameNote, customiseOpen && bossChosen == BossThemeChoice.GAME);
		revalidate();
		repaint();
	}

	/**
	 * The rows a theme answers to, one tab's: a picture theme has no use for Fill, Glow and Emblem (components 1 to 6 with
	 * their gaps), one with damage colours of its own none for Damage; the Boss bar tab's Light is for a picture theme only.
	 *
	 * @param damage the Damage row's component (its gap stands before it)
	 */
	private static void rowsOf(JPanel rows, BarTheme theme, int damage)
	{
		final boolean picture = theme != null && theme.picture != null;
		for (int i = 1; i <= 6; i++)
		{
			rows.getComponent(i).setVisible(!picture);
		}
		final boolean asks = theme == null || !theme.ownDamage;
		rows.getComponent(damage).setVisible(asks);
		if (damage > 7)
		{
			rows.getComponent(damage - 1).setVisible(asks);
		}
	}

	/** Marks the rows Fill, Glow, Emblem and Damage of one tab from its tweaks. */
	private static void markTweaks(BarTweaks t, List<JLabel> fill, List<JLabel> glow, List<JLabel> emblems,
		List<JLabel> damage)
	{
		markRow(fill, t.fill < 0 ? 0 : 1);
		markRow(glow, t.glow == BarTweaks.THEME ? 0 : t.glow == BarTweaks.GLOW_OFF ? 1 : 2);
		int emblem = 0;
		if (BarTweaks.NO_EMBLEM.equals(t.emblem))
		{
			emblem = 1;
		}
		for (int i = 0; i < BarTweaks.EMBLEMS.length; i++)
		{
			if (BarTweaks.EMBLEMS[i].equals(t.emblem))
			{
				emblem = 2 + i;
			}
		}
		markRow(emblems, emblem);
		markRow(damage, t.damage < 0 ? 0 : 1);
	}

	/** Marks one choice of a row: a white line and white words; the others a grey line and grey words. */
	private static void markRow(List<JLabel> choices, int on)
	{
		for (int i = 0; i < choices.size(); i++)
		{
			final JLabel choice = choices.get(i);
			choice.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(i == on ? Color.WHITE : RULE, 1),
				new EmptyBorder(CHOICE_PAD, CHOICE_PAD, CHOICE_PAD, CHOICE_PAD)));
			choice.setForeground(i == on ? Color.WHITE : ColorScheme.LIGHT_GRAY_COLOR);
		}
	}

	/** A 14 x 10 patch of one colour: a tab's fill, glow or damage swatch. */
	private static final class Swatch implements Icon
	{
		static final int FILL = 0;
		static final int GLOW = 1;
		static final int DAMAGE = 2;

		/** Whether it is the Boss bar tab's, and which part it shows. */
		final boolean boss;
		final int part;
		int rgb = 0xA5A5A5;

		Swatch(boolean boss, int part)
		{
			this.boss = boss;
			this.part = part;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			g.setColor(new Color(rgb));
			g.fillRect(x, y, getIconWidth(), getIconHeight());
		}

		@Override
		public int getIconWidth()
		{
			return 14;
		}

		@Override
		public int getIconHeight()
		{
			return 10;
		}
	}

	/**
	 * Choices left to right, 4 px apart, a new line when the next would pass the width; each line as tall as its
	 * tallest choice, the others centred on it; lines 4 px apart.
	 */
	private static final class Choices extends JPanel
	{
		private final int most;

		Choices(int most)
		{
			super(null);
			this.most = most;
			setOpaque(false);
		}

		/** Lays the choices out at a width (when {@code move}) and returns the height they take. */
		private int lay(int width, boolean move)
		{
			final Component[] parts = getComponents();
			int y = 0;
			int first = 0;
			while (first < parts.length)
			{
				int x = 0;
				int tall = 0;
				int last = first;
				while (last < parts.length)
				{
					final Dimension d = parts[last].getPreferredSize();
					if (last > first && x + d.width > width)
					{
						break;
					}
					x += d.width + CHOICE_GAP;
					tall = Math.max(tall, d.height);
					last++;
				}
				if (move)
				{
					x = 0;
					for (int i = first; i < last; i++)
					{
						final Dimension d = parts[i].getPreferredSize();
						parts[i].setBounds(x, y + (tall - d.height) / 2, d.width, d.height);
						x += d.width + CHOICE_GAP;
					}
				}
				y += tall + (last < parts.length ? CHOICE_GAP : 0);
				first = last;
			}
			return y;
		}

		@Override
		public void doLayout()
		{
			lay(getWidth() > 0 ? Math.min(getWidth(), most) : most, true);
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(most, lay(most, false));
		}
	}

	/**
	 * One tile: a picture over its name, inside a line that is white when the tile is chosen; kept at {@code index} of
	 * the three arrays given; a press on it runs {@code press}.
	 */
	private static JPanel tile(int index, String title, String tip, Font font, JPanel[] tilesInto, JLabel[] namesInto,
		JLabel[] picturesInto, Runnable press)
	{
		final JPanel tile = new JPanel(new BorderLayout());
		tile.setBackground(ColorScheme.DARK_GRAY_COLOR);
		tile.setBorder(BorderFactory.createLineBorder(ColorScheme.DARK_GRAY_COLOR, 1));
		tile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		tile.setToolTipText(tip);
		final JLabel picture = new JLabel();
		picture.setHorizontalAlignment(SwingConstants.CENTER);
		picture.setToolTipText(tip);
		final JLabel name = label(title, font, ColorScheme.LIGHT_GRAY_COLOR);
		name.setHorizontalAlignment(SwingConstants.CENTER);
		name.setToolTipText(tip);
		tile.add(picture, BorderLayout.CENTER);
		tile.add(name, BorderLayout.SOUTH);
		tile.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				press.run();
			}
		});
		picture.addMouseListener(passOn(tile));
		name.addMouseListener(passOn(tile));
		tilesInto[index] = tile;
		namesInto[index] = name;
		picturesInto[index] = picture;
		return tile;
	}

	/** A press on a part of a tile is a press on the tile. */
	private static MouseAdapter passOn(JPanel tile)
	{
		return new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				for (MouseListener each : tile.getMouseListeners())
				{
					each.mousePressed(e);
				}
			}
		};
	}

	/** Marks a theme's tile: its line and its name white, the others' back to the card's ground and grey. */
	private void mark(BarThemeChoice choice)
	{
		chosen = choice;
		markTiles(tiles, tileNames, choice.ordinal());
		markBoss(bossChosen);
	}

	/** Marks the tile of the theme the boss bar shows, as {@link #mark} does, and both tick boxes "Same on both bars". */
	private void markBoss(BossThemeChoice choice)
	{
		bossChosen = choice;
		final boolean same = choice == BossThemeChoice.SAME;
		sameOnMonsters.setSelected(same);
		sameOnBoss.setSelected(same);
		final BarThemeChoice shown = same ? chosen : BarThemeChoice.valueOf(choice.name());
		markTiles(bossTiles, bossTileNames, shown == null ? -1 : shown.ordinal());
	}

	private void markTiles(JPanel[] all, JLabel[] names, int on)
	{
		for (int i = 0; i < all.length; i++)
		{
			all[i].setBorder(BorderFactory.createLineBorder(i == on ? Color.WHITE : ColorScheme.DARK_GRAY_COLOR, 1));
			names[i].setForeground(i == on ? Color.WHITE : ColorScheme.LIGHT_GRAY_COLOR);
		}
		repaint();
	}

	/**
	 * The monsters' theme, its tweaks' text, the size and the damage colour (Swing thread): the states picture is made
	 * again with the tweaked theme and its chip colour (the damage colour, else the damage colour); the eleven tile
	 * pictures (untweaked but for the damage colour) only when the chip or the damage colour changed; the plaque in the
	 * boss bar's look ({@link #drawBoss}); the chosen tile and the rows' choices are marked.
	 *
	 * <p>Choice: the tiles are drawn again when the damage colour changed though the chip did not (a damage colour
	 * equal to the damage colour still gives its own ramp).
	 */
	void setBar(BarThemeChoice theme, String tweaksText, BarSize size, int chipRgb)
	{
		this.tweaksText = tweaksText;
		damageRgb = chipRgb;
		tweaks = BarTweaks.parse(tweaksText);
		chosenSize = size;
		mark(theme);
		final int chip = tweaks.chip(chipRgb);
		final BarTheme drawn = tweaks.apply(theme.theme);
		statesPicture.setIcon(new ImageIcon(BarPreview.states(drawn, chip, size)));
		colourWords(monsterWords, BarPreview.stateColours(drawn, chip));
		if (chip != tileChip || tweaks.damage != tileDamage || tileStretch != Engine.stretch)
		{
			tileChip = chip;
			tileDamage = tweaks.damage;
			tileStretch = Engine.stretch;
			final BarTweaks damage = BarTweaks.NONE.withDamage(tweaks.damage);
			final BarThemeChoice[] choices = BarThemeChoice.values();
			for (int i = 0; i < choices.length; i++)
			{
				tilePictures[i].setIcon(new ImageIcon(BarPreview.monsterTile(damage.apply(choices[i].theme), chip)));
			}
		}
		drawBoss();
		drawYou();
		markCustom();
	}

	/**
	 * The boss bar's theme, its tweaks' text and the two switches "At bosses" (Swing thread): the boss tile, the rows
	 * and the switches are marked; once {@link #setBar} has run, the plaque is made again and, if the boss bar's chip
	 * colour changed, the boss tiles.
	 */
	void setBoss(BossThemeChoice boss, String bossTweaksText, boolean inInstances, boolean withBossBar)
	{
		this.bossTweaksText = bossTweaksText;
		bossTweaks = BarTweaks.parse(bossTweaksText);
		this.inInstances = inInstances;
		this.withBossBar = withBossBar;
		markBoss(boss);
		if (chosen != null)
		{
			drawBoss();
		}
		markCustom();
	}

	/**
	 * The plaque in the boss bar's look (its theme and tweaks, or the monsters' for "Same as monsters"), and the boss
	 * tiles (untweaked but for the look's damage colour) when its chip or damage colour changed.
	 */
	private void drawBoss()
	{
		final BarTweaks look = BarTweaks.parse(bossChosen.tweaksFor(tweaksText, bossTweaksText));
		final int chip = look.chip(damageRgb);
		final BarTheme drawn = look.apply(bossChosen.lookFor(chosen));
		plaquePicture.setIcon(new ImageIcon(plaque.apply(drawn, chip)));
		colourWords(bossWords, BarPreview.stateColours(drawn, chip));
		if (chip != bossTileChip || look.damage != bossTileDamage)
		{
			bossTileChip = chip;
			bossTileDamage = look.damage;
			final BarTweaks damage = BarTweaks.NONE.withDamage(look.damage);
			final BarThemeChoice[] choices = BarThemeChoice.values();
			for (int i = 0; i < choices.length; i++)
			{
				bossTilePictures[i].setIcon(new ImageIcon(BarPreview.tile(damage.apply(choices[i].theme), chip)));
			}
		}
	}

	/** One line of words in the card. */
	private static JLabel label(String text, Font font, Color colour)
	{
		final JLabel label = new JLabel(text);
		label.setFont(font);
		label.setForeground(colour);
		return label;
	}

	/**
	 * Wraps a part of the card so the card's column gives it its whole width and only its own height: a part wider
	 * than the card is held to the card's width.
	 */
	private static JPanel full(Component part)
	{
		final JPanel wrap = new JPanel(new BorderLayout())
		{
			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}

			@Override
			public Dimension getPreferredSize()
			{
				final Dimension size = super.getPreferredSize();
				return new Dimension(Math.min(size.width, CONTENT_WIDTH), size.height);
			}
		};
		wrap.setOpaque(false);
		wrap.setAlignmentX(Component.LEFT_ALIGNMENT);
		wrap.add(part, BorderLayout.CENTER);
		return wrap;
	}

	/**
	 * Shows or hides a part of the card with its wrap, so a hidden part takes no room.
	 *
	 * <p>Choice: every container above the part is invalidated, so their kept layouts are measured again even before
	 * the panel was first validated (Swing's own invalidation stops at a container that is not valid yet).
	 */
	private static void reveal(Component part, boolean on)
	{
		part.setVisible(on);
		if (part.getParent() != null)
		{
			part.getParent().setVisible(on);
		}
		for (Container above = part.getParent(); above != null; above = above.getParent())
		{
			above.invalidate();
			if (above instanceof CustomHealthbarsPanel)
			{
				break;
			}
		}
	}

	/**
	 * A line of words that wraps at its width instead of being cut; its text stays the plain words. Before it has a
	 * width it wraps at the card's inside width.
	 */
	static final class WrapLabel extends JLabel
	{
		WrapLabel(String text)
		{
			super(text);
		}

		/** The text's rows at {@code width}, words kept whole. */
		private List<String> rows(FontMetrics metrics, int width)
		{
			final List<String> rows = new ArrayList<>();
			String current = "";
			for (String word : getText().split(" "))
			{
				final String longer = current.isEmpty() ? word : current + " " + word;
				if (!current.isEmpty() && metrics.stringWidth(longer) > width)
				{
					rows.add(current);
					current = word;
				}
				else
				{
					current = longer;
				}
			}
			rows.add(current);
			return rows;
		}

		private int wrapWidth()
		{
			final Insets in = getInsets();
			final int width = getWidth() > 0 ? getWidth() : PluginPanel.PANEL_WIDTH - 4 * PADDING;
			return Math.max(1, width - in.left - in.right);
		}

		@Override
		public Dimension getPreferredSize()
		{
			final FontMetrics metrics = getFontMetrics(getFont());
			final Insets in = getInsets();
			int widest = 0;
			final List<String> rows = rows(metrics, wrapWidth());
			for (String text : rows)
			{
				widest = Math.max(widest, metrics.stringWidth(text));
			}
			return new Dimension(widest + in.left + in.right, rows.size() * metrics.getHeight() + in.top + in.bottom);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			final FontMetrics metrics = g.getFontMetrics(getFont());
			final Insets in = getInsets();
			g.setFont(getFont());
			g.setColor(getForeground());
			int y = in.top + metrics.getAscent();
			for (String text : rows(metrics, wrapWidth()))
			{
				g.drawString(text, in.left, y);
				y += metrics.getHeight();
			}
		}
	}

	private JLabel settingsIcon()
	{
		final JLabel[] self = new JLabel[1];
		self[0] = SupportLinks.namedIconButton(GearGlyph.icon(ICON_SIZE, ColorScheme.LIGHT_GRAY_COLOR),
			GearGlyph.icon(ICON_SIZE, ColorScheme.BRAND_ORANGE), SupportLinks.SETTINGS_TIP, () -> openMenu(self[0]));
		self[0].setBorder(SupportLinks.iconBorder());
		return self[0];
	}

	/** Opens the menu under {@code anchor}; the press that closed it a moment ago opens nothing, so the icon toggles. */
	private void openMenu(JLabel anchor)
	{
		if (!anchor.isShowing() || heldBack(anchor, openedFrom, System.nanoTime() - closedAtNanos))
		{
			return;
		}
		openedFrom = anchor;
		menu.show(anchor, 0, anchor.getHeight());
	}

	/**
	 * Whether a press on a settings icon opens nothing: only the press that just closed the menu, which is a press
	 * on the icon it was opened from, within the guard. A press on the other card's icon opens the menu at once.
	 */
	static boolean heldBack(Object anchor, Object openedFrom, long sinceClosedNanos)
	{
		return anchor == openedFrom && sinceClosedNanos < REOPEN_GUARD_NANOS;
	}

	/** Takes the menu down: OK, a link press, or the reset. */
	void closeMenu()
	{
		menu.setVisible(false);
	}

	/** The settings menu: the header, a rule, the sidebar icon choice, a rule, then the OK row. */
	private JPopupMenu buildMenu()
	{
		final JPopupMenu popup = new JPopupMenu();
		popup.setBorder(new EmptyBorder(5, 5, 5, 5));
		popup.add(support.header());
		popup.addSeparator();
		popup.add(iconMenu);
		popup.addSeparator();
		popup.add(okRow());
		popup.addPopupMenuListener(new PopupMenuListener()
		{
			@Override
			public void popupMenuWillBecomeVisible(PopupMenuEvent e)
			{
				iconMenu.select(current.get());
			}

			@Override
			public void popupMenuWillBecomeInvisible(PopupMenuEvent e)
			{
				closedAtNanos = System.nanoTime();
			}

			@Override
			public void popupMenuCanceled(PopupMenuEvent e)
			{
				closedAtNanos = System.nanoTime();
			}
		});
		return popup;
	}

	/** The menu's last row: "Reset to default" at its left, "OK" at its right. */
	private JPanel okRow()
	{
		final JPanel row = new JPanel();
		row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(2, 6, 2, 6));
		final JButton reset = button(RESET_TEXT);
		reset.addActionListener(e -> resetToDefault.run());
		final JButton ok = button(OK_TEXT);
		ok.addActionListener(e -> closeMenu());
		row.add(reset);
		row.add(Box.createHorizontalGlue());
		row.add(ok);
		return row;
	}

	/** A small button in the menu's 12 px type, no wider than its word. */
	private static JButton button(String text)
	{
		final JButton button = new JButton(text);
		button.setFont(FontManager.getDefaultFont().deriveFont(12f));
		button.setFocusable(false);
		button.setMaximumSize(button.getPreferredSize());
		return button;
	}
}
