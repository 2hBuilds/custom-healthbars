package com.customhealthbars;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

/**
 * The plugin's settings. Flat on purpose: every item is declared here and this interface extends {@link Config}
 * alone, because RuneLite stores defaults only for the methods declared on the interface it is given. The group and
 * the keys are frozen at first release; renaming one silently discards every player's setting.
 */
@ConfigGroup(CustomHealthbarsConfig.GROUP)
public interface CustomHealthbarsConfig extends Config
{
	String GROUP = "custom-healthbars";
	/** The sidebar icon's key, frozen at first release. */
	String SIDEBAR_ICON = "sidebarIcon";

	/** The default blue of Fleica's mock-up. */
	Color BLUE = new Color(0x2F6BFF);

	@ConfigItem(
		keyName = "inInstances",
		name = "Work in instances",
		description = "Show health bars in instanced areas (most boss rooms).",
		position = 1
	)
	default boolean inInstances()
	{
		return true;
	}

	@ConfigItem(
		keyName = "withBossBar",
		name = "Work with a boss bar",
		description = "Show the damage on its way while the game's boss health bar is showing.",
		position = 2
	)
	default boolean withBossBar()
	{
		return true;
	}

	@ConfigSection(
		name = "Health bar",
		description = "Custom Healthbars' own health bar on the monsters you attack.",
		position = 3
	)
	String barSection = "barSection";

	@ConfigItem(
		keyName = "healthBar",
		name = "Health bar",
		description = "Draws the damage on its way on the monster's health bar.",
		position = 3,
		section = barSection
	)
	default boolean healthBar()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "damageColour",
		name = "Damage colour",
		description = "The colour of the damage on its way, in themes that do not have their own.",
		position = 4,
		section = barSection
	)
	default Color damageColour()
	{
		return BLUE;
	}

	@ConfigItem(
		keyName = "reduceMotion",
		name = "Reduce motion",
		description = "Health bar changes snap instead of sliding, and nothing pulses.",
		position = 5,
		section = barSection
	)
	default boolean reduceMotion()
	{
		return false;
	}

	@ConfigItem(
		keyName = "barTheme",
		name = "Theme",
		description = "How Custom Healthbars' health bar looks. Game is the game's own bar with the damage on its way added.",
		position = 6,
		section = barSection
	)
	default BarThemeChoice barTheme()
	{
		return BarThemeChoice.INFERNO;
	}

	@ConfigItem(
		keyName = "barSize",
		name = "Size",
		description = "How much larger than the game's own bar. The Game theme is always the game's size.",
		position = 7,
		section = barSection
	)
	default BarSize barSize()
	{
		return BarSize.GAME;
	}

	@ConfigItem(
		keyName = "barTweaks",
		name = "Theme tweaks",
		description = "Changes on top of the theme, as words: fill=RRGGBB, glow=off or glow=RRGGBB, emblem=none or skull, cross, flame, heart, snow, star, damage=RRGGBB. The side panel writes them for you.",
		position = 8,
		section = barSection
	)
	default String barTweaks()
	{
		return "";
	}

	@ConfigItem(
		keyName = "bossTheme",
		name = "Boss bar theme",
		description = "How the game's top boss bar looks. Same as monsters uses Theme and Theme tweaks above.",
		position = 9,
		section = barSection
	)
	default BossThemeChoice bossTheme()
	{
		return BossThemeChoice.SAME;
	}

	@ConfigItem(
		keyName = "bossTweaks",
		name = "Boss bar tweaks",
		description = "Changes on top of the boss bar's theme, as words like Theme tweaks. Used only when Boss bar theme is not Same as monsters. The side panel writes them for you.",
		position = 10,
		section = barSection
	)
	default String bossTweaks()
	{
		return "";
	}

	@ConfigItem(
		keyName = "youTheme",
		name = "Your bar's theme",
		description = "How the bar over your own character looks. Game leaves the game's own bar.",
		position = 11,
		section = barSection
	)
	default BarThemeChoice youTheme()
	{
		return BarThemeChoice.GAME;
	}

	@ConfigItem(
		keyName = "barNumber",
		name = "Number",
		description = "Shows the monster's hitpoints beside its health bar. The number is Custom Healthbars' own count.",
		position = 12,
		section = barSection
	)
	default BarNumber barNumber()
	{
		return BarNumber.OFF;
	}

	@ConfigItem(
		keyName = "sidebarButton",
		name = "Sidebar button",
		description = "Shows Custom Healthbars' button on RuneLite's sidebar. Off hides it; the theme and its tweaks stay as set.",
		position = 13
	)
	default boolean sidebarButton()
	{
		return true;
	}

	/** The sidebar button's picture: with the 2h coin (the default) or the plugin's picture alone. */
	@ConfigItem(
		keyName = SIDEBAR_ICON,
		name = "Sidebar icon",
		description = "The picture on the sidebar button.",
		position = 14
	)
	default SidebarIcon sidebarIcon()
	{
		return SidebarIcon.WITH_COIN;
	}

	/**
	 * The sidebar icon's choices. RuneLite stores the enum NAMES, so they are frozen at first release: the plugin
	 * changes only the words, and a further designed picture is a further value.
	 */
	enum SidebarIcon
	{
		WITH_COIN("Heart and bar with 2h coin", true),
		NO_COIN("Heart and bar only", false);

		private final String words;
		private final boolean coin;

		SidebarIcon(String words, boolean coin)
		{
			this.words = words;
			this.coin = coin;
		}

		/** Whether the 2h coin is laid on top of the picture. */
		boolean coin()
		{
			return coin;
		}

		@Override
		public String toString()
		{
			return words;
		}
	}
	/** How a picture theme fills a bar wider or narrower than its art ({@link Engine#stretch}). */
	enum WideBars
	{
		REPEAT("Repeat detail"),
		STRETCH("Stretch");

		private final String label;

		WideBars(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(
		keyName = "wideBars",
		name = "Wide bars",
		description = "For the picture themes on bars wider or narrower than their art. Repeat detail keeps the detail its own size; Stretch pulls the picture to fit.",
		position = 15,
		section = barSection
	)
	default WideBars wideBars()
	{
		return WideBars.REPEAT;
	}

	/** How wide a picture theme's boss bar is drawn. */
	enum BossWidth
	{
		GAME("Game's width"),
		ART("Full art");

		private final String label;

		BossWidth(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(
		keyName = "bossWidth",
		name = "Boss bar width",
		description = "For the picture themes. Full art draws the boss bar at the picture's own width when the game's bar is narrower, as in fixed layout.",
		position = 16,
		section = barSection
	)
	default BossWidth bossWidth()
	{
		return BossWidth.GAME;
	}

}
