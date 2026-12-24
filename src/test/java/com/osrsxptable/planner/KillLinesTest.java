package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class KillLinesTest
{
	private static void count(String line, String boss, int kc)
	{
		KillLines.KillCount c = KillLines.parseCount(line);
		assertEquals(line, new KillLines.KillCount(boss, kc), c);
	}

	@Test
	public void killCountLines()
	{
		count("Your Vorkath kill count is: <col=ff0000>31</col>.", "Vorkath", 31);
		count("Your Zulrah kill count is: 1,024.", "Zulrah", 1024);
		count("Your Barrows chest count is: @mes_hl_red@73@mes_hl_red@.", "Barrows chest", 73);
		count("Your completed Tombs of Amascut: Expert Mode count is: 214.", "Tombs of Amascut: Expert Mode", 214);
		count("Your completion count for the Theatre of Blood is: 12.", "Theatre of Blood", 12);
		count("Your subdued Wintertodt count is: 1,302.", "Wintertodt", 1302);
		count("Your Gauntlet completion count is: 9.", "Gauntlet", 9);
		count("Your Lunar Chest count is: 40.", "Lunar Chest", 40);
		count("Your The Nightmare kill count is: 5.", "Nightmare", 5);
	}

	@Test
	public void ignoresOtherLines()
	{
		assertNull(KillLines.parseCount("Your Seers' Village Rooftop lap count is: 88."));
		assertNull(KillLines.parseCount("Your herbiboar harvest count is: 20."));
		assertNull(KillLines.parseCount("Your Agility Arena Total Ticket count is: 206."));
		assertNull(KillLines.parseCount("Fight duration: 1:36."));
		assertNull(KillLines.parseCount("Your reward is: 500 coins."));
		assertNull(KillLines.parseCount(null));
		assertNull(KillLines.parseTime("Your Zulrah kill count is: 1,024."));
		assertNull(KillLines.parseTime("The duration of your antifire potion is ending."));
		assertNull(KillLines.parseTime("Lap duration: 1:01.20 (new personal best)."));
		assertNull(KillLines.parseTime("Challenge complete: Zebak. Duration: 2:10. Total: 15:20"));
		assertNull(KillLines.parseTime("Wave 'The Maiden of Sugadinti' (Normal Mode) complete!<br>Duration: 2:10<br>Total: 2:10"));
	}

	@Test
	public void fightTimeWithPreviousBest()
	{
		KillLines.KillTime t = KillLines.parseTime("Fight duration: <col=ff0000>2:06.40</col>. Personal best: 1:19.20.");
		assertEquals(126.4, t.getSeconds(), 1e-9);
		assertEquals(79.2, t.getPreviousBest(), 1e-9);
		assertFalse(t.isNewBest());
		assertEquals(KillLines.TIME_FIGHT, t.getRank());
	}

	@Test
	public void fightTimeNewBest()
	{
		KillLines.KillTime t = KillLines.parseTime("Fight duration: <col=ff0000>1:36</col> (new personal best).");
		assertEquals(96, t.getSeconds(), 1e-9);
		assertNull(t.getPreviousBest());
		assertTrue(t.isNewBest());
	}

	@Test
	public void otherTimeShapes()
	{
		assertEquals(10338.4, KillLines.parseTime("Duration: <col=ff0000>172:18.40</col>. Personal best: 134:52.20").getSeconds(), 1e-9);
		assertEquals(320.6, KillLines.parseTime("Subdued in <col=ef1020>5:20.60</col> (new personal best).").getSeconds(), 1e-9);
		assertEquals(70, KillLines.parseTime("Challenge duration: <col=ff0000>1:10.00</col>. Personal best: 0:59.20").getSeconds(), 1e-9);
		assertEquals(3725, KillLines.parseTime("Fight duration: 1:02:05.").getSeconds(), 1e-9);
	}

	@Test
	public void raidTimesUseTheGamesRaidTimer()
	{
		KillLines.KillTime cox = KillLines.parseTime("<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: "
			+ "<col=ff0000>11-15 players</col> Duration:</col> <col=ff0000>23:25.40</col> Personal best: </col><col=ff0000>20:19.20</col>");
		assertEquals(1405.4, cox.getSeconds(), 1e-9);
		assertEquals(1219.2, cox.getPreviousBest(), 1e-9);
		assertEquals(KillLines.TIME_RAID, cox.getRank());
		KillLines.KillTime coxPb = KillLines.parseTime("<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: "
			+ "<col=ff0000>24+ players</col> Duration:</col> <col=ff0000>37:04.20</col> (new personal best)</col>>");
		assertEquals(2224.2, coxPb.getSeconds(), 1e-9);
		assertTrue(coxPb.isNewBest());

		KillLines.KillTime tob = KillLines.parseTime("Wave 'The Final Challenge' (Normal Mode) complete!<br>"
			+ "Duration: <col=ff0000>2:42.0</col><br>Theatre of Blood completion time: <col=ff0000>17:00.20</col> (new personal best)");
		assertEquals(1020.2, tob.getSeconds(), 1e-9);
		assertTrue(tob.isNewBest());
		assertEquals(KillLines.TIME_RAID_TIMER, tob.getRank());
		assertNull(KillLines.parseTime("Theatre of Blood total completion time: <col=ff0000>24:40.20</col>. Personal best: 20:45.00"));

		KillLines.KillTime toa = KillLines.parseTime("Challenge complete: The Wardens. Duration: <col=ef1020>9:40</col><br>"
			+ "Tombs of Amascut: Expert Mode challenge completion time: <col=ef1020>9:40</col>. Personal best: 8:31");
		assertEquals(580, toa.getSeconds(), 1e-9);
		assertEquals(511, toa.getPreviousBest(), 1e-9);
		assertEquals(KillLines.TIME_RAID_TIMER, toa.getRank());
		assertNull(KillLines.parseTime("Tombs of Amascut total completion time: <col=ef1020>0:01</col> (new personal best)"));
	}

	@Test
	public void teamSizePrefixedFightTimes()
	{
		KillLines.KillTime a = KillLines.parseTime("Team size: <col=ff0000>5 players</col> Fight duration: <col=ff0000>3:28</col> (new personal best)");
		assertEquals(208, a.getSeconds(), 1e-9);
		assertTrue(a.isNewBest());
		KillLines.KillTime b = KillLines.parseTime("Team size: <col=ff0000>Solo</col> Fight duration: <col=ff0000>10:47</col>. Personal best: 8:44");
		assertEquals(647, b.getSeconds(), 1e-9);
		assertEquals(524, b.getPreviousBest(), 1e-9);
		count("Your Nightmare kill count is: <col=ff0000>1,130</col>", "Nightmare", 1130);
	}

	@Test
	public void waveTimeIsNotAKillTime()
	{
		assertNull(KillLines.parseTime("Wave 3 completed! Wave duration: <col=ff0000>1:02.40</col>"));
		assertEquals(1492.2, KillLines.parseTime("Wave 12 completed! Wave duration: <col=ff0000>1:02.40</col><br>"
			+ "Colosseum duration: <col=ff0000>24:52.20</col>. Personal best: 20:10.00").getSeconds(), 1e-9);
	}

	@Test
	public void runeliteFixtureCounts()
	{
		count("Your completed Chambers of Xeric count is: <col=ff0000>51</col>.", "Chambers of Xeric", 51);
		count("Your completed Theatre of Blood: Entry Mode count is: <col=ff0000>73</col>.", "Theatre of Blood: Entry Mode", 73);
		count("Your completion count for TzHaar-Ket-Rak's First Challenge is: <col=ff0000>3</col>.",
			"TzHaar-Ket-Rak's First Challenge", 3);
		count("Your Grotesque Guardians kill count is: <col=ff0000>179</col>.", "Grotesque Guardians", 179);
		count("Your TzKal-Zuk kill count is: <col=ff0000>2</col>.", "TzKal-Zuk", 2);
		assertNull(KillLines.parseCount("Your Prifddinas Agility Course lap count is: @mes_hl_red@2</col>."));
		assertNull(KillLines.parseTime("Floor 5 time: <col=ff0000>3:10</col>. Personal best: 3:04<br>Overall time: <col=ff0000>7:47</col> (new personal best)<br>"));
		assertNull(KillLines.parseTime("Lap duration: @mes_hl_red@1:01</col> (new personal best)."));
		assertEquals(104 * 60 + 31.2, KillLines.parseTime("Duration: <col=ff0000>104:31.20</col> (new personal best)").getSeconds(), 1e-9);
		assertEquals(134.2, KillLines.parseTime("Fight duration: <col=ff0000>2:41.40</col>. Personal best: 2:14.20").getPreviousBest(), 1e-9);
		assertEquals(379.8, KillLines.parseTime("Subdued in <col=ef1020>6:19.80</col>. Personal best: 5:42.60.").getSeconds(), 1e-9);
		assertEquals(624.2, KillLines.parseTime("Challenge duration: <col=ff0000>10:24.20</col>. Personal best: 7:52.40.").getSeconds(), 1e-9);
	}
}
