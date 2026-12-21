package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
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

	private static final Map<String, String> LOOT_SOURCES;

	static
	{
		Map<String, String> m = new HashMap<>();
		m.put("dusk", "grotesque guardians");
		LOOT_SOURCES = Collections.unmodifiableMap(m);
	}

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
		long loot;
		boolean chestLooted;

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

	private static boolean within(int tick, int earlier, int window)
	{
		int delta = tick - earlier;
		return delta >= 0 && delta <= window;
	}

	public void resetTicks()
	{
		pendingTime = null;
		pendingLoot.clear();
		lastBoss = null;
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
		if (pendingTime != null && within(tick, pendingTimeTick, PAIR_TICKS))
		{
			applyTime(boss, pendingTime);
		}
		pendingTime = null;
		Iterator<Pending> it = pendingLoot.iterator();
		while (it.hasNext())
		{
			Pending p = it.next();
			if (!within(tick, p.tick, LOOT_TICKS))
			{
				it.remove();
			}
			else if (p.chest ? addChestLoot(boss, p.source, p.value) : addNpcLoot(boss, p.source, p.value))
			{
				it.remove();
			}
		}
	}

	public void onTime(KillLines.KillTime time, int tick)
	{
		if (lastBoss != null && within(tick, lastBoss.last().tick, PAIR_TICKS))
		{
			Kill kill = lastBoss.last();
			if (kill.seconds == null || time.getRank() > kill.rank)
			{
				applyTime(lastBoss, time);
			}
			return;
		}
		if (pendingTime == null || !within(tick, pendingTimeTick, PAIR_TICKS) || time.getRank() > pendingTime.getRank())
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

	private static String lootKey(String npcName)
	{
		String k = key(npcName);
		return LOOT_SOURCES.getOrDefault(k, k);
	}

	public void onNpcLoot(String npcName, long value, int tick)
	{
		if (value <= 0 || npcName == null)
		{
			return;
		}
		Boss boss = bosses.get(lootKey(npcName));
		if (boss == null || !addNpcLoot(boss, npcName, value))
		{
			addPending(new Pending(npcName, false, value, tick));
		}
	}

	private void addPending(Pending pending)
	{
		pendingLoot.removeIf(p -> !within(pending.tick, p.tick, LOOT_TICKS));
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
			if (chestMatches(boss, chestName) && !boss.last().chestLooted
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
		Kill kill = boss.last();
		if (!chestMatches(boss, chestName) || kill.chestLooted)
		{
			return false;
		}
		kill.chestLooted = true;
		kill.loot += value;
		return true;
	}

	private static boolean addNpcLoot(Boss boss, String npcName, long value)
	{
		if (!lootKey(npcName).equals(key(boss.name)))
		{
			return false;
		}
		boss.last().loot += value;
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

	static boolean[] countedKills(List<Long> killTimes, List<Double> killSeconds)
	{
		boolean[] counted = new boolean[killTimes.size()];
		for (int i = 0; i < counted.length; i++)
		{
			long gap = i == 0 ? -1 : killTimes.get(i) - killTimes.get(i - 1);
			counted[i] = (gap > 0 && gap <= BREAK_MS) || killSeconds.get(i) != null;
		}
		return counted;
	}

	static long activeMillis(List<Long> killTimes, List<Double> killSeconds)
	{
		boolean[] counted = countedKills(killTimes, killSeconds);
		long active = 0;
		for (int i = 0; i < counted.length; i++)
		{
			long gap = i == 0 ? -1 : killTimes.get(i) - killTimes.get(i - 1);
			if (gap > 0 && gap <= BREAK_MS)
			{
				active += gap;
			}
			else if (counted[i])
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
		long totalCountedLoot = 0;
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
			boolean[] counted = countedKills(times, seconds);
			long active = activeMillis(times, seconds);
			int countedKills = 0;
			long loot = 0;
			long countedLoot = 0;
			for (int i = 0; i < counted.length; i++)
			{
				long l = boss.kills.get(i).loot;
				loot += l;
				if (counted[i])
				{
					countedKills++;
					countedLoot += l;
				}
			}
			double kph = killsPerHour(countedKills, active);
			rows.add(new BossStats(boss.name, boss.kills.size(), boss.kc, timed > 0 ? sum / timed : Double.NaN,
				boss.best, kph, loot, perHour(countedLoot, active), boss.goal,
				boss.goal == null ? Double.NaN : hoursToGoal(boss.kc, boss.goal, kph)));
			totalActive += active;
			totalLoot += loot;
			totalCountedLoot += countedLoot;
			totalKills += boss.kills.size();
		}
		return new Snapshot(rows, totalKills, totalLoot, totalActive, perHour(totalCountedLoot, totalActive));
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
