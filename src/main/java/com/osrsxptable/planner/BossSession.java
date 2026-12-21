package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Value;

public class BossSession
{
	static final long BREAK_MS = 30 * 60_000L;
	static final int PAIR_TICKS = 1;
	static final int LOOT_TICKS = 5;

	public interface BestStore
	{
		Double loadBest(String boss);

		Integer loadGoal(String boss);

		void saveBest(String boss, double seconds);
	}

	private static final class Kill
	{
		final long at;
		final int tick;
		Double seconds;
		int rank;

		Kill(long at, int tick)
		{
			this.at = at;
			this.tick = tick;
		}
	}

	private static final class Boss
	{
		final String name;
		final List<Kill> kills = new ArrayList<>();
		int kc;
		Double best;
		Integer goal;
		long loot;
		int chestKillsLooted;

		Boss(String name)
		{
			this.name = name;
		}

		Kill last()
		{
			return kills.get(kills.size() - 1);
		}
	}

	private static final class Pending
	{
		final String source;
		final boolean chest;
		final long value;
		final int tick;

		Pending(String source, boolean chest, long value, int tick)
		{
			this.source = source;
			this.chest = chest;
			this.value = value;
			this.tick = tick;
		}
	}

	private final BestStore store;
	private final Map<String, Boss> bosses = new LinkedHashMap<>();
	private final List<Pending> pendingLoot = new ArrayList<>();
	private KillLines.KillTime pendingTime;
	private int pendingTimeTick;
	private Boss lastBoss;

	public BossSession(BestStore store)
	{
		this.store = store;
	}

	private static String key(String name)
	{
		String n = name.trim().toLowerCase(Locale.ROOT);
		return n.startsWith("the ") ? n.substring(4) : n;
	}

	public void onCount(KillLines.KillCount count, int tick, long now)
	{
		Boss boss = bosses.get(key(count.getBoss()));
		if (boss == null)
		{
			boss = new Boss(count.getBoss());
			if (store != null)
			{
				boss.best = store.loadBest(boss.name);
				boss.goal = store.loadGoal(boss.name);
			}
			bosses.put(key(count.getBoss()), boss);
		}
		boss.kc = count.getCount();
		boss.kills.add(new Kill(now, tick));
		lastBoss = boss;
		if (pendingTime != null && tick - pendingTimeTick <= PAIR_TICKS)
		{
			applyTime(boss, pendingTime);
		}
		pendingTime = null;
		Iterator<Pending> it = pendingLoot.iterator();
		while (it.hasNext())
		{
			Pending p = it.next();
			if (tick - p.tick > LOOT_TICKS)
			{
				it.remove();
			}
			else if (p.chest ? addChestLoot(boss, p.source, p.value) : addLoot(boss, p.value))
			{
				it.remove();
			}
		}
	}

	public void onTime(KillLines.KillTime time, int tick)
	{
		if (lastBoss != null && tick - lastBoss.last().tick <= PAIR_TICKS)
		{
			Kill kill = lastBoss.last();
			if (kill.seconds == null || time.getRank() > kill.rank)
			{
				applyTime(lastBoss, time);
			}
			return;
		}
		if (pendingTime == null || tick - pendingTimeTick > PAIR_TICKS || time.getRank() > pendingTime.getRank())
		{
			pendingTime = time;
			pendingTimeTick = tick;
		}
	}

	private void applyTime(Boss boss, KillLines.KillTime time)
	{
		Kill kill = boss.last();
		kill.seconds = time.getSeconds();
		kill.rank = time.getRank();
		Double best = boss.best;
		if (time.getPreviousBest() != null && (best == null || time.getPreviousBest() < best))
		{
			best = time.getPreviousBest();
		}
		if (best == null || time.getSeconds() < best)
		{
			best = time.getSeconds();
		}
		if (!best.equals(boss.best))
		{
			boss.best = best;
			if (store != null)
			{
				store.saveBest(boss.name, best);
			}
		}
	}

	public void onNpcLoot(String npcName, long value, int tick)
	{
		if (value <= 0)
		{
			return;
		}
		Boss boss = npcName == null ? null : bosses.get(key(npcName));
		if (boss == null && lastBoss != null && tick - lastBoss.last().tick <= LOOT_TICKS)
		{
			boss = lastBoss;
		}
		if (boss != null)
		{
			addLoot(boss, value);
		}
		else
		{
			addPending(new Pending(npcName, false, value, tick));
		}
	}

	private void addPending(Pending pending)
	{
		pendingLoot.removeIf(p -> pending.tick - p.tick > LOOT_TICKS);
		pendingLoot.add(pending);
	}

	int pendingLootCount()
	{
		return pendingLoot.size();
	}

	public void onChestLoot(String chestName, long value, int tick)
	{
		if (value <= 0)
		{
			return;
		}
		Boss match = null;
		for (Boss boss : bosses.values())
		{
			if (chestMatches(boss, chestName) && boss.chestKillsLooted < boss.kills.size()
				&& (match == null || boss.last().at >= match.last().at))
			{
				match = boss;
			}
		}
		if (match == null || !addChestLoot(match, chestName, value))
		{
			addPending(new Pending(chestName, true, value, tick));
		}
	}

	private static boolean chestMatches(Boss boss, String chestName)
	{
		return key(boss.name).startsWith(key(chestName));
	}

	private static boolean addChestLoot(Boss boss, String chestName, long value)
	{
		if (!chestMatches(boss, chestName) || boss.chestKillsLooted >= boss.kills.size())
		{
			return false;
		}
		boss.chestKillsLooted = boss.kills.size();
		boss.loot += value;
		return true;
	}

	private static boolean addLoot(Boss boss, long value)
	{
		boss.loot += value;
		return true;
	}

	public void setGoal(String bossName, Integer goal)
	{
		Boss boss = bosses.get(key(bossName));
		if (boss != null)
		{
			boss.goal = goal;
		}
	}

	public boolean isEmpty()
	{
		return bosses.isEmpty();
	}

	static long activeMillis(List<Long> killTimes, List<Double> killSeconds)
	{
		if (killTimes.isEmpty())
		{
			return 0;
		}
		Double first = killSeconds.get(0);
		long active = first == null ? 0 : Math.round(first * 1000);
		for (int i = 1; i < killTimes.size(); i++)
		{
			long gap = killTimes.get(i) - killTimes.get(i - 1);
			if (gap > 0 && gap <= BREAK_MS)
			{
				active += gap;
			}
			else if (killSeconds.get(i) != null)
			{
				active += Math.round(killSeconds.get(i) * 1000);
			}
		}
		return active;
	}

	static double killsPerHour(int kills, long activeMillis)
	{
		if (kills <= 0 || activeMillis <= 0)
		{
			return Double.NaN;
		}
		return kills * 3_600_000.0 / activeMillis;
	}

	static double perHour(long amount, long activeMillis)
	{
		return activeMillis > 0 ? amount * 3_600_000.0 / activeMillis : Double.NaN;
	}

	public static double hoursToGoal(int kc, int goal, double killsPerHour)
	{
		if (goal <= kc)
		{
			return 0;
		}
		if (Double.isNaN(killsPerHour) || killsPerHour <= 0)
		{
			return Double.NaN;
		}
		return (goal - kc) / killsPerHour;
	}

	public static Integer parseGoal(String text)
	{
		String t = text == null ? "" : text.trim().replace(",", "").toLowerCase(Locale.ROOT);
		if (t.endsWith("kc"))
		{
			t = t.substring(0, t.length() - 2).trim();
		}
		if (t.isEmpty())
		{
			return null;
		}
		try
		{
			int goal = Integer.parseInt(t);
			return goal > 0 ? goal : null;
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}

	public Snapshot snapshot()
	{
		List<Boss> ordered = new ArrayList<>(bosses.values());
		ordered.sort(Comparator.comparingLong((Boss b) -> b.last().at).reversed());
		List<BossStats> rows = new ArrayList<>();
		long totalActive = 0;
		long totalLoot = 0;
		int totalKills = 0;
		for (Boss boss : ordered)
		{
			List<Long> times = new ArrayList<>();
			List<Double> seconds = new ArrayList<>();
			double sum = 0;
			int timed = 0;
			for (Kill kill : boss.kills)
			{
				times.add(kill.at);
				seconds.add(kill.seconds);
				if (kill.seconds != null)
				{
					sum += kill.seconds;
					timed++;
				}
			}
			long active = activeMillis(times, seconds);
			int counted = seconds.get(0) == null ? boss.kills.size() - 1 : boss.kills.size();
			counted -= skippedBreaks(times, seconds);
			double kph = killsPerHour(counted, active);
			rows.add(new BossStats(boss.name, boss.kills.size(), boss.kc, timed > 0 ? sum / timed : Double.NaN,
				boss.best, kph, boss.loot, perHour(boss.loot, active), boss.goal,
				boss.goal == null ? Double.NaN : hoursToGoal(boss.kc, boss.goal, kph)));
			totalActive += active;
			totalLoot += boss.loot;
			totalKills += boss.kills.size();
		}
		return new Snapshot(rows, totalKills, totalLoot, totalActive, perHour(totalLoot, totalActive));
	}

	private static int skippedBreaks(List<Long> times, List<Double> seconds)
	{
		int skipped = 0;
		for (int i = 1; i < times.size(); i++)
		{
			long gap = times.get(i) - times.get(i - 1);
			if ((gap <= 0 || gap > BREAK_MS) && seconds.get(i) == null)
			{
				skipped++;
			}
		}
		return skipped;
	}

	@Value
	public static class BossStats
	{
		String name;
		int kills;
		int kc;
		double averageSeconds;
		Double bestSeconds;
		double killsPerHour;
		long loot;
		double lootPerHour;
		Integer goal;
		double hoursToGoal;
	}

	@Value
	public static class Snapshot
	{
		List<BossStats> bosses;
		int kills;
		long loot;
		long activeMillis;
		double lootPerHour;
	}
}
