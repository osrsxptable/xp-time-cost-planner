package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.IntToLongFunction;
import java.util.stream.Collectors;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;

public class TrainingPathTest
{
	private static final int XP_10 = Experience.getXpForLevel(10);
	private static final int XP_20 = Experience.getXpForLevel(20);
	private static final int XP_40 = Experience.getXpForLevel(40);
	private static final int XP_99 = Experience.getXpForLevel(99);

	private static final TrainingMethod SLOW = method("Slow", 10, 10.0, 1_000, 1);
	private static final TrainingMethod FAST = method("Fast", 20, 30.0, 9_000, 2);
	private static final TrainingMethod LATE = method("Late", 40, 7.0, 5_000, 3);
	private static final TrainingMethod NO_ITEMS = new TrainingMethod("No items", 20, true, null, 2_000, null, null, false);
	private static final List<TrainingMethod> ALL = Arrays.asList(SLOW, FAST, LATE);

	private static TrainingMethod method(String name, int level, Double xp, double rate, int input)
	{
		return new TrainingMethod(name, level, false, xp, rate,
			Collections.singletonList(new TrainingMethod.ItemAmount(input, 1)), null, false);
	}

	private static IntToLongFunction prices(long slow, long fast, long late)
	{
		return id -> id == 1 ? slow : id == 2 ? fast : late;
	}

	private static String names(PlanCalculator.SkillPlan plan)
	{
		return plan.getSteps().stream()
			.map(s -> Experience.getLevelForXp(s.getFromXp()) + "-" + Experience.getLevelForXp(s.getToXp()) + " "
				+ (s.getMethod() == null ? "none" : s.getMethod().getName()))
			.collect(Collectors.joining(", "));
	}

	private static PlanCalculator.SkillPlan path(int from, int to, TrainingPath.Choice choice, IntToLongFunction price)
	{
		return PlanCalculator.path(from, to, ALL, choice, price);
	}

	@Test
	public void fastestSwitchesWhenAFasterMethodOpens()
	{
		PlanCalculator.SkillPlan p = path(XP_10, XP_99, TrainingPath.Choice.FASTEST, prices(10, 300, 7));
		assertEquals("10-20 Slow, 20-99 Fast", names(p));
		assertEquals((XP_20 - XP_10) / 1_000.0 + (XP_99 - XP_20) / 9_000.0, p.getHours(), 1e-9);
		assertFalse(p.isNotCounted());
	}

	@Test
	public void cheapestTakesTheBestGpPerXp()
	{
		PlanCalculator.SkillPlan p = path(XP_10, XP_99, TrainingPath.Choice.CHEAPEST, prices(20, 300, 7));
		assertEquals("10-40 Slow, 40-99 Late", names(p));
	}

	@Test
	public void actionsRoundUpPerStep()
	{
		PlanCalculator.SkillPlan p = path(XP_10, XP_99, TrainingPath.Choice.FASTEST, prices(10, 300, 7));
		long slow = (XP_20 - XP_10 + 9) / 10;
		long fast = (XP_99 - XP_20 + 29) / 30;
		assertEquals(slow, p.getSteps().get(0).getActions());
		assertEquals(fast, p.getSteps().get(1).getActions());
		assertEquals(Long.valueOf(-slow * 10 - fast * 300), p.getGp());
	}

	@Test
	public void profitBeatsNoItemsAndNoItemsBeatCost()
	{
		TrainingMethod profit = new TrainingMethod("Profit", 40, true, 10.0, 100, null,
			Collections.singletonList(new TrainingMethod.ItemAmount(9, 1)), false);
		List<TrainingMethod> methods = Arrays.asList(SLOW, FAST, NO_ITEMS, profit);
		PlanCalculator.SkillPlan p = PlanCalculator.path(XP_10, XP_99, methods, TrainingPath.Choice.CHEAPEST, id -> 5);
		assertEquals("10-20 Slow, 20-40 No items, 40-99 Profit", names(p));
		assertNull(p.getSteps().get(1).getGp());
		assertFalse(p.isGpMissing());
	}

	@Test
	public void levelsWithoutMethodAreNotCounted()
	{
		PlanCalculator.SkillPlan p = path(0, XP_20, TrainingPath.Choice.FASTEST, id -> 5);
		assertEquals("1-10 none, 10-20 Slow", names(p));
		assertTrue(p.isNotCounted());
		assertEquals((XP_20 - XP_10) / 1_000.0, p.getHours(), 1e-9);
		assertEquals(XP_20, p.getXpLeft());

		PlanCalculator.SkillPlan none = path(0, Experience.getXpForLevel(5), TrainingPath.Choice.CHEAPEST, id -> 5);
		assertEquals("1-5 none", names(none));
		assertTrue(Double.isNaN(none.getHours()));
		PlanCalculator.Summary s = PlanCalculator.summarize(Arrays.asList(p, none));
		assertEquals(2, s.getSkillsNotCounted());
		assertEquals(p.getHours(), s.getHours(), 1e-9);
	}

	@Test
	public void missingPriceIsNeverTheCheapest()
	{
		PlanCalculator.SkillPlan p = path(XP_10, XP_99, TrainingPath.Choice.CHEAPEST, prices(10, 0, 700));
		assertEquals("10-99 Slow", names(p));
		assertEquals(Collections.singletonList(FAST), p.getSkipped());
		assertFalse(p.isGpMissing());
	}

	@Test
	public void onlyMissingPricesKeepTheHoursAndFlagTheGp()
	{
		PlanCalculator.SkillPlan p = path(XP_10, XP_99, TrainingPath.Choice.CHEAPEST, prices(0, 300, 0));
		assertEquals("10-20 Slow, 20-99 Fast", names(p));
		assertTrue(p.isGpMissing());
		assertEquals(p.getSteps().get(1).getGp(), p.getGp());
		assertNull(p.getSteps().get(0).getGp());
		assertTrue(p.getHours() > 0);

		PlanCalculator.SkillPlan single = PlanCalculator.plan(XP_10, XP_99, SLOW, id -> 0);
		assertNull(single.getGp());
		assertTrue(single.isGpMissing());
		assertEquals(1, PlanCalculator.summarize(Collections.singletonList(single)).getSkillsGpMissing());
	}

	@Test
	public void targetReachedHasNoSteps()
	{
		PlanCalculator.SkillPlan p = path(XP_99, XP_99, TrainingPath.Choice.FASTEST, id -> 5);
		assertTrue(p.getSteps().isEmpty());
		assertEquals(0.0, p.getHours(), 0);
		assertFalse(p.isNotCounted());
	}

	@Test
	public void levelsAbove99AndMaxXp()
	{
		int from = Experience.getXpForLevel(110) + 5;
		PlanCalculator.SkillPlan p = path(from, PlanCalculator.MAX_XP, TrainingPath.Choice.FASTEST, id -> 5);
		assertEquals(1, p.getSteps().size());
		assertEquals((200_000_000 - from) / 9_000.0, p.getHours(), 1e-6);
		assertEquals("10-20 Slow, 20-126 Fast", names(path(XP_10, PlanCalculator.MAX_XP,
			TrainingPath.Choice.FASTEST, id -> 5)));
		assertEquals("99-120 Fast", names(path(XP_99, Experience.getXpForLevel(120),
			TrainingPath.Choice.FASTEST, id -> 5)));
	}

	@Test
	public void singleMethodCountsFromItsLevel()
	{
		PlanCalculator.SkillPlan p = PlanCalculator.plan(XP_10, XP_99, LATE, id -> 7);
		assertEquals("10-40 none, 40-99 Late", names(p));
		assertEquals((XP_99 - XP_40) / 5_000.0, p.getHours(), 1e-9);
		assertEquals((XP_99 - XP_40 + 6) / 7, p.getActions());
		assertEquals((XP_99 - XP_40) / 50_000.0,
			PlanCalculator.plan(XP_10, XP_99, LATE, id -> 7, 50_000).getHours(), 1e-9);
		assertTrue(Double.isNaN(PlanCalculator.plan(XP_10, XP_20, LATE, id -> 7, 50_000).getHours()));
	}

	@Test
	public void freeToPlayPathUsesOnlyFreeMethods() throws Exception
	{
		List<TrainingMethod> free = MethodData.load(new Gson()).get(Skill.WOODCUTTING).stream()
			.filter(m -> !m.isMembers()).collect(Collectors.toList());
		assertEquals("1-15 Regular trees, 15-30 Oak trees, 30-99 Willow trees",
			names(PlanCalculator.path(0, XP_99, free, TrainingPath.Choice.FASTEST, id -> 5)));
	}
}
