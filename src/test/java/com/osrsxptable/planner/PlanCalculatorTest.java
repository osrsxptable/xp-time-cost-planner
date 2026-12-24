package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntToLongFunction;
import org.junit.Test;

public class PlanCalculatorTest
{
	private static final int RAW = 1;
	private static final int COOKED = 2;
	private static final int BONES = 3;

	private static TrainingMethod.ItemAmount item(int id, double qty)
	{
		return new TrainingMethod.ItemAmount(id, qty);
	}

	private static final TrainingMethod COOKING = new TrainingMethod("Fish", 1, true, 190.0, 250_000,
		Collections.singletonList(item(RAW, 1)), Collections.singletonList(item(COOKED, 1)), false);
	private static final TrainingMethod PRAYER = new TrainingMethod("Bones", 1, false, 252.0, 500_000,
		Collections.singletonList(item(BONES, 1)), null, false);
	private static final TrainingMethod COMBAT = new TrainingMethod("Crabs", 1, true, null, 50_000, null, null, false);

	private static IntToLongFunction prices()
	{
		Map<Integer, Long> p = new HashMap<>();
		p.put(RAW, 400L);
		p.put(COOKED, 500L);
		p.put(BONES, 2_000L);
		return id -> p.getOrDefault(id, 0L);
	}

	@Test
	public void targetXp()
	{
		assertEquals(13_034_431, PlanCalculator.targetXp(99, false));
		assertEquals(200_000_000, PlanCalculator.targetXp(99, true));
		assertEquals(0, PlanCalculator.targetXp(1, false));
		assertEquals(PlanCalculator.targetXp(126, false), PlanCalculator.targetXp(500, false));
	}

	@Test
	public void xpLeft()
	{
		assertEquals(13_034_431 - 1_000_000, PlanCalculator.xpLeft(1_000_000, 13_034_431));
		assertEquals(0, PlanCalculator.xpLeft(14_000_000, 13_034_431));
	}

	@Test
	public void hoursAndActions()
	{
		assertEquals(4.0, PlanCalculator.hours(1_000_000, 250_000), 1e-9);
		assertEquals(0.0, PlanCalculator.hours(0, 250_000), 1e-9);
		assertTrue(Double.isNaN(PlanCalculator.hours(10, 0)));
		// 1000 / 190 = 5.26 -> 6 actions
		assertEquals(6, PlanCalculator.actions(1000, 190.0));
		assertEquals(0, PlanCalculator.actions(0, 190.0));
		assertEquals(-1, PlanCalculator.actions(1000, null));
	}

	@Test
	public void gpProfitForProcessing()
	{
		assertEquals(100.0, PlanCalculator.gpPerAction(COOKING, prices()), 1e-9);
		// 19,000 XP / 190 = 100 actions x 100 gp profit
		assertEquals(Long.valueOf(10_000), PlanCalculator.gpToTarget(COOKING, 19_000, prices()));
	}

	@Test
	public void gpCostForBuyableSkill()
	{
		// 25,200 XP / 252 = 100 bones x 2,000 gp
		assertEquals(Long.valueOf(-200_000), PlanCalculator.gpToTarget(PRAYER, 25_200, prices()));
	}

	@Test
	public void gpFractionalQuantities()
	{
		TrainingMethod half = new TrainingMethod("Half", 1, false, 10.0, 1000,
			Collections.singletonList(item(BONES, 0.5)), null, false);
		assertEquals(Long.valueOf(-10_000), PlanCalculator.gpToTarget(half, 100, prices()));
	}

	@Test
	public void gpNoneWithoutItemsOrActions()
	{
		assertNull(PlanCalculator.gpToTarget(COMBAT, 1_000_000, prices()));
		TrainingMethod noAction = new TrainingMethod("x", 1, false, null, 1000,
			Collections.singletonList(item(BONES, 1)), null, false);
		assertNull(PlanCalculator.gpToTarget(noAction, 1000, prices()));
	}

	@Test
	public void summaryAddsSkillsBelowTarget()
	{
		PlanCalculator.SkillPlan a = PlanCalculator.plan(0, 19_000, COOKING, prices());
		PlanCalculator.SkillPlan b = PlanCalculator.plan(0, 25_200, PRAYER, prices());
		PlanCalculator.SkillPlan c = PlanCalculator.plan(0, 100_000, COMBAT, prices());
		PlanCalculator.SkillPlan done = PlanCalculator.plan(20_000_000, 13_034_431, PRAYER, prices());
		PlanCalculator.Summary s = PlanCalculator.summarize(Arrays.asList(a, b, c, done));
		assertEquals(3, s.getSkillsLeft());
		assertEquals(19_000 / 250_000.0 + 25_200 / 500_000.0 + 2.0, s.getHours(), 1e-9);
		assertEquals(Long.valueOf(10_000 - 200_000), s.getGp());
		assertEquals(0, s.getSkillsNotCounted());
		assertEquals(0, s.getSkillsGpMissing());
	}

	@Test
	public void summaryFlagsSkillWithoutMethod()
	{
		PlanCalculator.SkillPlan none = PlanCalculator.plan(0, 1000, null, prices());
		PlanCalculator.Summary s = PlanCalculator.summarize(Collections.singletonList(none));
		assertEquals(1, s.getSkillsNotCounted());
		assertNull(s.getGp());
		assertEquals(1, s.getSkillsLeft());
		assertEquals(0.0, s.getHours(), 1e-9);
	}

	@Test
	public void ownRateReplacesMethodRateForHours()
	{
		PlanCalculator.SkillPlan p = PlanCalculator.plan(0, 19_000, COOKING, prices(), 95_000);
		assertEquals(0.2, p.getHours(), 1e-9);
		assertEquals(100, p.getActions());
		assertEquals(Long.valueOf(10_000), p.getGp());
		assertEquals(19_000 / 250_000.0, PlanCalculator.plan(0, 19_000, COOKING, prices(), Double.NaN).getHours(), 1e-9);
		assertEquals(2.0, PlanCalculator.plan(0, 100_000, null, prices(), 50_000).getHours(), 1e-9);
	}

	@Test
	public void parseTarget()
	{
		assertEquals(99, PlannerPanel.parseTarget(" 99 "));
		assertEquals(-1, PlannerPanel.parseTarget("200M"));
		assertEquals(-1, PlannerPanel.parseTarget("max"));
		assertEquals(0, PlannerPanel.parseTarget("abc"));
		assertEquals(0, PlannerPanel.parseTarget("127"));
		assertEquals(126, PlannerPanel.parseTarget("126"));
	}
}
