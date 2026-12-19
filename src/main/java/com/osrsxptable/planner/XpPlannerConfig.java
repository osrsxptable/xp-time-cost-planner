package com.osrsxptable.planner;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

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
}
