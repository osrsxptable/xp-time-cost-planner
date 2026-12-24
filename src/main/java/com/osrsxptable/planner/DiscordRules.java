package com.osrsxptable.planner;

import java.util.Collection;
import net.runelite.api.WorldType;

final class DiscordRules
{
	static final int QUIET_TICKS = 100;
	private static final int LOOT_KEY_TICKS = 3;
	private static final String LOOT_KEY_CHEST = "Loot Chest";
	private static final long MINUTE_MS = 60_000L;

	private int quiet;
	private long sessionFrom;
	private long sessionXp;
	private long lastXp;

	static boolean isPvp(boolean wilderness, Collection<WorldType> world)
	{
		return wilderness || WorldType.isPvpWorld(world) || world.contains(WorldType.LAST_MAN_STANDING)
			|| world.contains(WorldType.BOUNTY) || world.contains(WorldType.PVP_ARENA);
	}

	void onTick(boolean pvp)
	{
		quiet = pvp ? QUIET_TICKS : Math.max(0, quiet - 1);
	}

	void onLoot(String source)
	{
		if (LOOT_KEY_CHEST.equals(source))
		{
			quiet = Math.max(quiet, LOOT_KEY_TICKS);
		}
	}

	boolean allows(boolean pvp)
	{
		return quiet == 0 && !pvp;
	}

	void onXp(long xp, long now)
	{
		if (sessionFrom == 0)
		{
			sessionFrom = now;
			sessionXp = xp;
		}
		else if (quiet > 0)
		{
			sessionXp += xp - lastXp;
		}
		lastXp = xp;
	}

	ActivityEvent endSession(long now)
	{
		long minutes = (now - sessionFrom) / MINUTE_MS;
		boolean posted = sessionFrom > 0 && minutes > 0 && quiet == 0;
		sessionFrom = 0;
		return posted ? ActivityEvent.of(now, ActivityEvent.Kind.SESSION, 0, minutes, 0, Math.max(0, lastXp - sessionXp), "",
			"", 0) : null;
	}
}
