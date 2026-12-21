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
	public void raidTimes()
	{
		KillLines.KillTime raid = KillLines.parseTime("<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: "
			+ "<col=ff0000>Solo</col> Duration:</col> <col=ff0000>23:25.40</col> Personal best: </col><col=ff0000>20:19.20</col>");
		assertEquals(1405.4, raid.getSeconds(), 1e-9);
		assertEquals(1219.2, raid.getPreviousBest(), 1e-9);
		assertEquals(KillLines.TIME_RAID, raid.getRank());

		KillLines.KillTime total = KillLines.parseTime("Challenge complete: The Wardens. Duration: <col=ef1020>5:12</col><br>"
			+ "Tombs of Amascut: Expert Mode total completion time: <col=ef1020>22:47</col> (new personal best)");
		assertEquals(1367, total.getSeconds(), 1e-9);
		assertTrue(total.isNewBest());
		assertEquals(KillLines.TIME_TOTAL, total.getRank());

		assertNull(KillLines.parseTime("Challenge complete: The Wardens. Duration: 9:40<br>"
			+ "Tombs of Amascut: Expert Mode challenge completion time: 9:40. Personal best: 8:31"));
	}
}
