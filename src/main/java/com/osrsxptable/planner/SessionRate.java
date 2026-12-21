package com.osrsxptable.planner;

import java.util.EnumMap;
import java.util.Map;
import net.runelite.api.Skill;

public class SessionRate
{
	static final long BREAK_MS = 10 * 60_000L;
	static final long MIN_ACTIVE_MS = 60_000L;

	private static final class Track
	{
		int xp;
		long lastGainAt = -1;
		long activeMillis;
		long countedXp;
	}

	private final Map<Skill, Track> tracks = new EnumMap<>(Skill.class);

	public void onXp(Skill skill, int xp, long now)
	{
		Track t = tracks.get(skill);
		if (t == null)
		{
			t = new Track();
			t.xp = xp;
			tracks.put(skill, t);
			return;
		}
		int gain = xp - t.xp;
		t.xp = xp;
		if (gain <= 0)
		{
			return;
		}
		if (t.lastGainAt >= 0)
		{
			long gap = now - t.lastGainAt;
			if (gap > 0 && gap <= BREAK_MS)
			{
				t.activeMillis += gap;
				t.countedXp += gain;
			}
		}
		t.lastGainAt = now;
	}

	public double xpPerHour(Skill skill)
	{
		Track t = tracks.get(skill);
		if (t == null || t.activeMillis < MIN_ACTIVE_MS || t.countedXp <= 0)
		{
			return Double.NaN;
		}
		return t.countedXp * 3_600_000.0 / t.activeMillis;
	}

	public Map<Skill, Double> rates()
	{
		Map<Skill, Double> out = new EnumMap<>(Skill.class);
		for (Skill skill : tracks.keySet())
		{
			double rate = xpPerHour(skill);
			if (!Double.isNaN(rate))
			{
				out.put(skill, rate);
			}
		}
		return out;
	}
}
