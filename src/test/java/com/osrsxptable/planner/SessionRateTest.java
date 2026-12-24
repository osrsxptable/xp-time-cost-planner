package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import net.runelite.api.Skill;
import org.junit.Test;

public class SessionRateTest
{
	private static final long MIN = 60_000L;

	@Test
	public void noRateUntilAMinuteOfGains()
	{
		SessionRate r = new SessionRate();
		r.onXp(Skill.WOODCUTTING, 1_000_000, 0);
		assertTrue(Double.isNaN(r.xpPerHour(Skill.WOODCUTTING)));
		r.onXp(Skill.WOODCUTTING, 1_000_100, 10_000);
		r.onXp(Skill.WOODCUTTING, 1_000_200, 40_000);
		assertTrue(Double.isNaN(r.xpPerHour(Skill.WOODCUTTING)));
		assertTrue(r.rates().isEmpty());
	}

	@Test
	public void rateFromGainsAfterTheFirst()
	{
		SessionRate r = new SessionRate();
		r.onXp(Skill.WOODCUTTING, 1_000_000, 0);
		r.onXp(Skill.WOODCUTTING, 1_000_500, MIN);
		for (int i = 1; i <= 10; i++)
		{
			r.onXp(Skill.WOODCUTTING, 1_000_500 + i * 1_000, MIN + i * MIN);
		}
		assertEquals(60_000, r.xpPerHour(Skill.WOODCUTTING), 1e-6);
		assertEquals(60_000, r.rates().get(Skill.WOODCUTTING), 1e-6);
	}

	@Test
	public void breaksAndBoostsDoNotCount()
	{
		SessionRate r = new SessionRate();
		r.onXp(Skill.MINING, 0, 0);
		r.onXp(Skill.MINING, 100, MIN);
		r.onXp(Skill.MINING, 1_100, 2 * MIN);
		r.onXp(Skill.MINING, 1_100, 3 * MIN);
		r.onXp(Skill.MINING, 2_100, 60 * MIN);
		r.onXp(Skill.MINING, 3_100, 61 * MIN);
		assertEquals(60_000, r.xpPerHour(Skill.MINING), 1e-6);
	}

	@Test
	public void slayerPaceLeavesOutBreaks()
	{
		SlayerPace p = new SlayerPace();
		p.onTask(42, 0, 100, 0);
		p.onTask(42, 0, 99, MIN);
		assertEquals(99, p.getLeft());
		assertTrue(Double.isNaN(p.hoursLeft()));
		p.onTask(42, 0, 95, 3 * MIN);
		p.onTask(42, 0, 94, 60 * MIN);
		p.onTask(42, 0, 90, 62 * MIN);
		assertEquals(90, p.getLeft());
		assertEquals(0.75, p.hoursLeft(), 1e-9);
	}

	@Test
	public void newSlayerTaskResetsThePace()
	{
		int[][] next = {{43, 0, 80}, {42, 5, 80}, {42, 0, 150}, {42, 0, 0}, {0, 0, 0}};
		for (int[] task : next)
		{
			SlayerPace p = new SlayerPace();
			p.onTask(42, 0, 100, 0);
			p.onTask(42, 0, 99, MIN);
			p.onTask(42, 0, 90, 3 * MIN);
			assertEquals(90 * 2 / 9.0 / 60, p.hoursLeft(), 1e-9);
			p.onTask(task[0], task[1], task[2], 4 * MIN);
			assertTrue(Double.isNaN(p.hoursLeft()));
			assertEquals(task[2], p.getLeft());
		}
	}
}
