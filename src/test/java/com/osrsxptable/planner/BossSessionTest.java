package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class BossSessionTest
{
	private static final long MIN = 60_000L;

	private static final class MemoryStore implements BossSession.BestStore
	{
		final Map<String, Double> best = new HashMap<>();
		final Map<String, Integer> goals = new HashMap<>();

		@Override
		public Double loadBest(String boss)
		{
			return best.get(boss);
		}

		@Override
		public Integer loadGoal(String boss)
		{
			return goals.get(boss);
		}

		@Override
		public void saveBest(String boss, double seconds)
		{
			best.put(boss, seconds);
		}
	}

	private static KillLines.KillCount kc(String boss, int n)
	{
		return new KillLines.KillCount(boss, n);
	}

	private static KillLines.KillTime time(double seconds)
	{
		return new KillLines.KillTime(seconds, null, false, KillLines.TIME_FIGHT);
	}

	private static BossSession.BossStats only(BossSession s)
	{
		BossSession.Snapshot snap = s.snapshot();
		assertEquals(1, snap.getBosses().size());
		return snap.getBosses().get(0);
	}

	@Test
	public void hoursToGoal()
	{
		assertEquals(18.0, BossSession.hoursToGoal(32, 500, 26), 1e-9);
		assertEquals(0.0, BossSession.hoursToGoal(500, 500, 26), 1e-9);
		assertEquals(0.0, BossSession.hoursToGoal(600, 500, Double.NaN), 1e-9);
		assertTrue(Double.isNaN(BossSession.hoursToGoal(10, 500, Double.NaN)));
		assertTrue(Double.isNaN(BossSession.hoursToGoal(10, 500, 0)));
	}

	@Test
	public void parseGoal()
	{
		assertEquals(Integer.valueOf(500), BossSession.parseGoal(" 500 "));
		assertEquals(Integer.valueOf(1000), BossSession.parseGoal("1,000"));
		assertEquals(Integer.valueOf(200), BossSession.parseGoal("200 kc"));
		assertNull(BossSession.parseGoal(""));
		assertNull(BossSession.parseGoal("0"));
		assertNull(BossSession.parseGoal("abc"));
	}

	@Test
	public void killsPerHourAndActiveTime()
	{
		assertEquals(30.0, BossSession.killsPerHour(3, 6 * MIN), 1e-9);
		assertTrue(Double.isNaN(BossSession.killsPerHour(0, MIN)));
		assertTrue(Double.isNaN(BossSession.killsPerHour(2, 0)));
		assertEquals(2 * MIN + 4 * MIN,
			BossSession.activeMillis(Arrays.asList(2 * MIN, 4 * MIN, 6 * MIN), Arrays.asList(120.0, 100.0, null)));
		assertEquals(2 * MIN + 90_000,
			BossSession.activeMillis(Arrays.asList(2 * MIN, 120 * MIN), Arrays.asList(120.0, 90.0)));
		assertEquals(2 * MIN,
			BossSession.activeMillis(Arrays.asList(0L, 2 * MIN), Arrays.asList(null, null)));
	}

	@Test
	public void timeBeforeOrAfterTheCountLinePairs()
	{
		BossSession s = new BossSession(new MemoryStore());
		s.onTime(time(108), 100);
		s.onCount(kc("Vorkath", 30), 100, 2 * MIN);
		s.onCount(kc("Vorkath", 31), 200, 4 * MIN);
		s.onTime(time(96), 200);
		BossSession.BossStats b = only(s);
		assertEquals(2, b.getKills());
		assertEquals(31, b.getKc());
		assertEquals(102, b.getAverageSeconds(), 1e-9);
		assertEquals(96, b.getBestSeconds(), 1e-9);
		assertEquals(2 * 3_600_000.0 / (108_000 + 2 * MIN), b.getKillsPerHour(), 1e-9);
	}

	@Test
	public void staleTimeIsNotPaired()
	{
		BossSession s = new BossSession(null);
		s.onTime(time(108), 100);
		s.onCount(kc("Zulrah", 5), 105, MIN);
		BossSession.BossStats b = only(s);
		assertTrue(Double.isNaN(b.getAverageSeconds()));
		assertNull(b.getBestSeconds());
		assertTrue(Double.isNaN(b.getKillsPerHour()));
	}

	@Test
	public void wholeRunTimeWinsOverRoomTime()
	{
		BossSession s = new BossSession(null);
		s.onCount(kc("Tombs of Amascut: Expert Mode", 3), 50, 30 * MIN);
		s.onTime(new KillLines.KillTime(1450, null, false, KillLines.TIME_TOTAL), 50);
		s.onTime(time(300), 50);
		assertEquals(1450, only(s).getAverageSeconds(), 1e-9);
	}

	@Test
	public void bestTimesAreStoredAndUseTheGamesBest()
	{
		MemoryStore store = new MemoryStore();
		store.best.put("Vorkath", 95.0);
		store.goals.put("Vorkath", 500);
		BossSession s = new BossSession(store);
		s.onCount(kc("Vorkath", 40), 10, MIN);
		s.onTime(time(100), 10);
		assertEquals(95.0, only(s).getBestSeconds(), 1e-9);
		assertEquals(Integer.valueOf(500), only(s).getGoal());

		s.onCount(kc("Vorkath", 41), 300, 3 * MIN);
		s.onTime(new KillLines.KillTime(99, 91.0, false, KillLines.TIME_FIGHT), 300);
		assertEquals(91.0, store.best.get("Vorkath"), 1e-9);

		s.onCount(kc("Vorkath", 42), 600, 5 * MIN);
		s.onTime(new KillLines.KillTime(89, null, true, KillLines.TIME_FIGHT), 600);
		assertEquals(89.0, store.best.get("Vorkath"), 1e-9);
		assertEquals(89.0, only(s).getBestSeconds(), 1e-9);
	}

	@Test
	public void goalHoursFromMeasuredRate()
	{
		BossSession s = new BossSession(null);
		for (int i = 0; i < 4; i++)
		{
			s.onCount(kc("Vorkath", 100 + i), i * 100, (i + 1) * 2 * MIN);
			s.onTime(time(120), i * 100);
		}
		s.setGoal("vorkath", 133);
		BossSession.BossStats b = only(s);
		assertEquals(30.0, b.getKillsPerHour(), 1e-9);
		assertEquals(Integer.valueOf(133), b.getGoal());
		assertEquals(1.0, b.getHoursToGoal(), 1e-9);
	}

	@Test
	public void npcLootByNameOrRecentKill()
	{
		BossSession s = new BossSession(null);
		s.onCount(kc("Vorkath", 1), 10, 2 * MIN);
		s.onTime(time(120), 10);
		s.onNpcLoot("Vorkath", 200_000, 12);
		s.onNpcLoot("Dusk", 50_000, 13);
		s.onNpcLoot("Goblin", 5, 40);
		BossSession.BossStats b = only(s);
		assertEquals(250_000, b.getLoot());
		assertEquals(250_000 * 30.0, b.getLootPerHour(), 1e-6);
	}

	@Test
	public void lootBeforeTheCountLineIsKept()
	{
		BossSession s = new BossSession(null);
		s.onNpcLoot("Dusk", 70_000, 20);
		s.onCount(kc("Grotesque Guardians", 9), 21, MIN);
		assertEquals(70_000, only(s).getLoot());
	}

	@Test
	public void unmatchedLootDoesNotPileUp()
	{
		BossSession s = new BossSession(null);
		for (int tick = 0; tick < 1000; tick += 3)
		{
			s.onNpcLoot("Goblin", 10, tick);
		}
		assertTrue(s.pendingLootCount() <= BossSession.LOOT_TICKS);
		assertTrue(s.isEmpty());
	}

	@Test
	public void chestLootOncePerKill()
	{
		BossSession s = new BossSession(null);
		s.onCount(kc("Tombs of Amascut: Expert Mode", 3), 50, 30 * MIN);
		s.onChestLoot("Tombs of Amascut", 4_000_000, 120);
		s.onChestLoot("Tombs of Amascut", 4_000_000, 160);
		assertEquals(4_000_000, only(s).getLoot());
		s.onChestLoot("Barrows chest", 100_000, 170);
		s.onCount(kc("Barrows chest", 74), 171, 31 * MIN);
		BossSession.Snapshot snap = s.snapshot();
		assertEquals("Barrows chest", snap.getBosses().get(0).getName());
		assertEquals(100_000, snap.getBosses().get(0).getLoot());
		assertEquals(4_100_000, snap.getLoot());
		assertEquals(2, snap.getKills());
	}
}
