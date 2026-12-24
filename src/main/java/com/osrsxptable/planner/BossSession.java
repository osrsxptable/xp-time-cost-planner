package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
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
		m.put("branda the fire queen", "royal titans");
		m.put("eldric the ice king", "royal titans");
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
		final List<SupplyUse.Used> used = new ArrayList<>();
		long millis;
		long span;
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
		long active;
		int countedKills;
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
	private final TreeMap<Long, List<SupplyUse.Used>> supplies = new TreeMap<>();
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

	public void onSupply(SupplyUse.Used used, long now)
	{
		supplies.computeIfAbsent(now, at -> new ArrayList<>()).add(used);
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

	private static long countedMillis(List<Long> killTimes, List<Double> killSeconds, int i)
	{
		long gap = i == 0 ? -1 : killTimes.get(i) - killTimes.get(i - 1);
		if (gap > 0 && gap <= BREAK_MS)
		{
			return gap;
		}
		return killSeconds.get(i) == null ? 0 : Math.round(killSeconds.get(i) * 1000);
	}

	static long activeMillis(List<Long> killTimes, List<Double> killSeconds)
	{
		long active = 0;
		for (int i = 0; i < killTimes.size(); i++)
		{
			active += countedMillis(killTimes, killSeconds, i);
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

	private void assignSupplies()
	{
		List<Kill> kills = new ArrayList<>();
		for (Boss boss : bosses.values())
		{
			List<Long> times = new ArrayList<>();
			List<Double> seconds = new ArrayList<>();
			boss.kills.forEach(kill -> times.add(kill.at));
			boss.kills.forEach(kill -> seconds.add(kill.seconds));
			boss.active = activeMillis(times, seconds);
			boss.countedKills = 0;
			for (int i = 0; i < times.size(); i++)
			{
				boss.kills.get(i).millis = countedMillis(times, seconds, i);
				boss.countedKills += boss.kills.get(i).millis > 0 ? 1 : 0;
			}
			for (Kill kill : boss.kills)
			{
				kill.span = kill.millis > 0 ? kill.millis : boss.active / Math.max(1, boss.countedKills);
				kills.add(kill);
			}
		}
		kills.sort(Comparator.comparing((Kill kill) -> kill.millis == 0).thenComparingLong(kill -> kill.at));
		TreeMap<Long, List<SupplyUse.Used>> left = new TreeMap<>(supplies);
		for (Kill kill : kills)
		{
			Map<Long, List<SupplyUse.Used>> inside = left.subMap(kill.at - kill.span, false, kill.at, true);
			kill.used.clear();
			inside.values().forEach(kill.used::addAll);
			inside.clear();
		}
	}

	private static long timeCovered(List<Kill> kills)
	{
		List<Kill> ordered = new ArrayList<>(kills);
		ordered.sort(Comparator.comparingLong(kill -> kill.at - kill.millis));
		long total = 0;
		long end = Long.MIN_VALUE;
		for (Kill kill : ordered)
		{
			total += Math.max(0, kill.at - Math.max(kill.at - kill.millis, end));
			end = Math.max(end, kill.at);
		}
		return total;
	}

	private static Money money(List<Kill> kills)
	{
		long loot = 0;
		long countedLoot = 0;
		long supplies = 0;
		long countedSupplies = 0;
		Set<String> unpriced = new LinkedHashSet<>();
		for (Kill kill : kills)
		{
			long used = 0;
			for (SupplyUse.Used supply : kill.used)
			{
				used += supply.getValue();
				if (supply.getValue() == 0)
				{
					unpriced.add(supply.getName());
				}
			}
			loot += kill.loot;
			supplies += used;
			if (kill.millis > 0)
			{
				countedLoot += kill.loot;
				countedSupplies += used;
			}
		}
		long active = timeCovered(kills);
		return new Money(loot, perHour(countedLoot, active), supplies, perHour(countedSupplies, active),
			new ArrayList<>(unpriced));
	}

	public Snapshot snapshot()
	{
		assignSupplies();
		List<Boss> ordered = new ArrayList<>(bosses.values());
		ordered.sort(Comparator.comparingLong((Boss b) -> b.last().at).reversed());
		List<BossStats> rows = new ArrayList<>();
		List<Kill> kills = new ArrayList<>();
		List<Kill> lootSeen = new ArrayList<>();
		List<String> notInNet = new ArrayList<>();
		for (Boss boss : ordered)
		{
			double average = boss.kills.stream().filter(kill -> kill.seconds != null)
				.mapToDouble(kill -> kill.seconds).average().orElse(Double.NaN);
			double kph = killsPerHour(boss.countedKills, boss.active);
			Money money = money(boss.kills);
			rows.add(new BossStats(boss.name, boss.kills.size(), boss.kc, average, boss.best, kph, money, boss.goal,
				boss.goal == null ? Double.NaN : hoursToGoal(boss.kc, boss.goal, kph)));
			kills.addAll(boss.kills);
			if (money.getLoot() > 0)
			{
				lootSeen.addAll(boss.kills);
			}
			else
			{
				notInNet.add(boss.name);
			}
		}
		return new Snapshot(rows, kills.size(), timeCovered(kills), money(kills), money(lootSeen), notInNet);
	}

	@Value
	public static class Money
	{
		long loot;
		double lootPerHour;
		long supplies;
		double suppliesPerHour;
		List<String> unpriced;

		long getNet()
		{
			return loot - supplies;
		}

		double getNetPerHour()
		{
			return lootPerHour - suppliesPerHour;
		}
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
		Money money;
		Integer goal;
		double hoursToGoal;
	}

	@Value
	public static class Snapshot
	{
		List<BossStats> bosses;
		int kills;
		long activeMillis;
		Money money;
		Money netMoney;
		List<String> notInNet;
	}
}
