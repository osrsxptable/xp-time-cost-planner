package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.ChatMessageType;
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
	public void raidTimerWinsOverRoomTime()
	{
		BossSession s = new BossSession(null);
		s.onCount(kc("Tombs of Amascut: Expert Mode", 3), 50, 30 * MIN);
		s.onTime(new KillLines.KillTime(1450, null, false, KillLines.TIME_RAID_TIMER), 50);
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
	public void npcLootOnlyFromThatBoss()
	{
		BossSession s = new BossSession(null);
		s.onCount(kc("Vorkath", 1), 10, 2 * MIN);
		s.onTime(time(120), 10);
		s.onNpcLoot("Vorkath", 200_000, 12);
		s.onNpcLoot("Dusk", 50_000, 13);
		s.onNpcLoot("Goblin", 5, 14);
		BossSession.BossStats b = only(s);
		assertEquals(200_000, b.getLoot());
		assertEquals(200_000 * 30.0, b.getLootPerHour(), 1e-6);

		BossSession g = new BossSession(null);
		g.onNpcLoot("Sergeant Strongstack", 50_000, 98);
		g.onCount(kc("General Graardor", 40), 100, MIN);
		g.onNpcLoot("General Graardor", 30_000, 101);
		assertEquals(30_000, only(g).getLoot());
	}

	@Test
	public void lootLongAfterTheKillStillCountsForThatBoss()
	{
		BossSession s = new BossSession(null);
		s.onCount(kc("Grotesque Guardians", 9), 21, MIN);
		s.onNpcLoot("Dusk", 70_000, 40);
		assertEquals(70_000, only(s).getLoot());
	}

	@Test
	public void lootPerHourOnlyFromCountedKills()
	{
		BossSession s = new BossSession(null);
		for (int i = 0; i < 3; i++)
		{
			s.onChestLoot("Barrows chest", 300_000, i * 500);
			s.onCount(kc("Barrows chest", 10 + i), i * 500 + 1, (i + 1) * 5 * MIN);
		}
		BossSession.BossStats b = only(s);
		assertEquals(900_000, b.getLoot());
		assertEquals(12.0, b.getKillsPerHour(), 1e-9);
		assertEquals(3_600_000.0, b.getLootPerHour(), 1e-6);
		assertEquals(3_600_000.0, s.snapshot().getLootPerHour(), 1e-6);
		assertEquals(b.getLootPerHour(), b.getLoot() / (double) b.getKills() * b.getKillsPerHour(), 1e-6);
	}

	@Test
	public void coxRaidLineFromClanNotificationPairs()
	{
		assertTrue(XpPlannerPlugin.readsType(ChatMessageType.FRIENDSCHATNOTIFICATION));
		assertTrue(XpPlannerPlugin.readsType(ChatMessageType.GAMEMESSAGE));
		assertFalse(XpPlannerPlugin.readsType(ChatMessageType.PUBLICCHAT));
		BossSession s = new BossSession(null);
		s.onTime(KillLines.parseTime("<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: "
			+ "<col=ff0000>24+ players</col> Duration:</col> <col=ff0000>37:04.20</col> (new personal best)</col>>"), 700);
		s.onCount(KillLines.parseCount("Your completed Chambers of Xeric count is: <col=ff0000>51</col>."), 700, 40 * MIN);
		BossSession.BossStats b = only(s);
		assertEquals(2224.2, b.getAverageSeconds(), 1e-9);
		assertEquals(2224.2, b.getBestSeconds(), 1e-9);
		assertEquals(3_600_000.0 / 2_224_200, b.getKillsPerHour(), 1e-9);
	}

	@Test
	public void theatreOfBloodSequenceUsesTheRaidTimer()
	{
		BossSession s = new BossSession(null);
		String[] lines = {
			"Wave 'The Final Challenge' (Normal Mode) complete!<br>Duration: <col=ff0000>2:42.0</col><br>"
				+ "Theatre of Blood completion time: <col=ff0000>17:00.20</col> (new personal best)",
			"Theatre of Blood total completion time: <col=ff0000>24:40.20</col>. Personal best: 20:45.00",
		};
		for (String line : lines)
		{
			KillLines.KillTime t = KillLines.parseTime(line);
			if (t != null)
			{
				s.onTime(t, 900);
			}
		}
		s.onCount(KillLines.parseCount("Your completed Theatre of Blood count is: <col=ff0000>73</col>."), 900, 30 * MIN);
		assertEquals(1020.2, only(s).getAverageSeconds(), 1e-9);
	}

	@Test
	public void tombsOfAmascutPairUsesTheRaidTimer()
	{
		BossSession s = new BossSession(null);
		s.onTime(KillLines.parseTime("Challenge complete: The Wardens. Duration: <col=ef1020>9:40</col><br>"
			+ "Tombs of Amascut: Expert Mode challenge completion time: <col=ef1020>9:40</col>. Personal best: 8:31"), 300);
		assertNull(KillLines.parseTime("Tombs of Amascut total completion time: <col=ef1020>0:01</col> (new personal best)"));
		s.onCount(KillLines.parseCount("Your completed Tombs of Amascut: Expert Mode count is: <col=ff0000>1</col>."), 300, 20 * MIN);
		BossSession.BossStats b = only(s);
		assertEquals(580, b.getAverageSeconds(), 1e-9);
		assertEquals(511, b.getBestSeconds(), 1e-9);
	}

	@Test
	public void nightmareTeamLinePairs()
	{
		BossSession s = new BossSession(null);
		s.onCount(KillLines.parseCount("Your Nightmare kill count is: <col=ff0000>1130</col>"), 50, 10 * MIN);
		s.onTime(KillLines.parseTime("Team size: <col=ff0000>5 players</col> Fight duration: <col=ff0000>3:28</col> (new personal best)"), 50);
		assertEquals(208, only(s).getAverageSeconds(), 1e-9);
	}

	@Test
	public void relogTickResetDoesNotPairOldLines()
	{
		BossSession s = new BossSession(null);
		s.onTime(time(100), 5_000);
		s.onNpcLoot("Vorkath", 90_000, 5_000);
		s.resetTicks();
		s.onCount(kc("Vorkath", 7), 3, 10 * MIN);
		assertTrue(Double.isNaN(only(s).getAverageSeconds()));
		assertEquals(0, only(s).getLoot());

		BossSession n = new BossSession(null);
		n.onTime(time(100), 5_000);
		n.onCount(kc("Zulrah", 7), 3, 10 * MIN);
		assertTrue(Double.isNaN(only(n).getAverageSeconds()));
		n.onTime(time(70), 2);
		assertTrue(Double.isNaN(only(n).getAverageSeconds()));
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
