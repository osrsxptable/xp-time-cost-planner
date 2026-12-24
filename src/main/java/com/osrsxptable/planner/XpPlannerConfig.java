package com.osrsxptable.planner;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Units;

@ConfigGroup(XpPlannerConfig.GROUP)
public interface XpPlannerConfig extends Config
{
	String GROUP = "xptimecostplanner";

	enum DefaultTarget
	{
		LEVEL_99("Level 99"),
		MAX_XP("200M XP");

		private final String label;

		DefaultTarget(String label)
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
		keyName = "defaultTarget",
		name = "Default target",
		description = "Target used for every skill unless you type another one in the panel",
		position = 1
	)
	default DefaultTarget defaultTarget()
	{
		return DefaultTarget.LEVEL_99;
	}

	@ConfigItem(
		keyName = "showMembersMethods",
		name = "Show members methods",
		description = "List training methods that need membership",
		position = 2
	)
	default boolean showMembersMethods()
	{
		return true;
	}

	@ConfigSection(
		name = "Discord",
		description = "Post your own events to your own Discord webhook",
		position = 3,
		closedByDefault = true
	)
	String DISCORD = "discord";

	@ConfigItem(
		keyName = "discordWebhook",
		name = "Webhook address",
		description = "Your own Discord webhook. The events you switch on below are sent to it."
			+ "<br>Discord also sees your IP address. Leave empty to send nothing.",
		secret = true,
		section = DISCORD,
		position = 4
	)
	default String discordWebhook()
	{
		return "";
	}

	@ConfigItem(
		keyName = "discordLoot",
		name = "Loot",
		description = "Post loot from monsters, chests and clues",
		section = DISCORD,
		position = 5
	)
	default boolean discordLoot()
	{
		return false;
	}

	@ConfigItem(
		keyName = "discordGrandExchange",
		name = "Grand Exchange",
		description = "Post finished buys and sells",
		section = DISCORD,
		position = 6
	)
	default boolean discordGrandExchange()
	{
		return false;
	}

	@ConfigItem(
		keyName = "discordShops",
		name = "Shops",
		description = "Post what you buy from and sell to shops",
		section = DISCORD,
		position = 7
	)
	default boolean discordShops()
	{
		return false;
	}

	@ConfigItem(
		keyName = "discordAlchemy",
		name = "Alchemy",
		description = "Post high and low alchemy",
		section = DISCORD,
		position = 8
	)
	default boolean discordAlchemy()
	{
		return false;
	}

	@ConfigItem(
		keyName = "discordDeaths",
		name = "Deaths",
		description = "Post what you lose when you die",
		section = DISCORD,
		position = 9
	)
	default boolean discordDeaths()
	{
		return false;
	}

	@ConfigItem(
		keyName = "discordLevels",
		name = "Level-ups",
		description = "Post new levels",
		section = DISCORD,
		position = 10
	)
	default boolean discordLevels()
	{
		return false;
	}

	@ConfigItem(
		keyName = "discordSessions",
		name = "Play sessions",
		description = "Post how long you played and the XP you gained",
		section = DISCORD,
		position = 11
	)
	default boolean discordSessions()
	{
		return false;
	}

	@ConfigItem(
		keyName = "discordGround",
		name = "Dropped and picked up",
		description = "Post items you drop and pick up",
		section = DISCORD,
		position = 12
	)
	default boolean discordGround()
	{
		return false;
	}

	@Units(" gp")
	@ConfigItem(
		keyName = "discordMinimumGp",
		name = "Smallest value",
		description = "Leave out events worth less than this. Does not apply to level-ups and play sessions.",
		section = DISCORD,
		position = 13
	)
	default int discordMinimumGp()
	{
		return 0;
	}

	@ConfigItem(
		keyName = "discordCharacterName",
		name = "Include my character name",
		description = "Put your character's name above your events",
		section = DISCORD,
		position = 14
	)
	default boolean discordCharacterName()
	{
		return false;
	}
}
