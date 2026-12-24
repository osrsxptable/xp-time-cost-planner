package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.IntToLongFunction;
import net.runelite.api.Experience;

/**
 * Pure maths behind the panel: XP left, hours, actions and GP to a target.
 * GP is signed: positive is profit, negative is cost.
 */
public final class PlanCalculator
{
	public static final int MAX_XP = Experience.MAX_SKILL_XP;

	private PlanCalculator()
	{
	}

	/** XP needed for a target level (1-126), or 200M when maxXp is set. */
	public static int targetXp(int targetLevel, boolean maxXp)
	{
		if (maxXp)
		{
			return MAX_XP;
		}
		int level = Math.max(1, Math.min(Experience.MAX_VIRT_LEVEL, targetLevel));
		return Experience.getXpForLevel(level);
	}

	public static int xpLeft(int currentXp, int targetXp)
	{
		return Math.max(0, targetXp - currentXp);
	}

	public static double hours(long xpLeft, double xpPerHour)
	{
		if (xpLeft <= 0)
		{
			return 0;
		}
		return xpPerHour > 0 ? xpLeft / xpPerHour : Double.NaN;
	}

	/** Actions needed, rounded up, or -1 when the method has no per-action XP. */
	public static long actions(long xpLeft, Double xpPerAction)
	{
		if (xpPerAction == null || xpPerAction <= 0)
		{
			return -1;
		}
		return xpLeft <= 0 ? 0 : (long) Math.ceil(xpLeft / xpPerAction);
	}

	/** Value of outputs minus inputs for one action, in GP. */
	public static double gpPerAction(TrainingMethod method, IntToLongFunction price)
	{
		double gp = 0;
		for (TrainingMethod.ItemAmount out : method.getOutputs())
		{
			gp += out.getQty() * price.applyAsLong(out.getId());
		}
		for (TrainingMethod.ItemAmount in : method.getInputs())
		{
			gp -= in.getQty() * price.applyAsLong(in.getId());
		}
		return gp;
	}

	/** GP for one XP: 0 for a method without items, or null when a price or cost is missing. */
	public static Double gpPerXp(TrainingMethod method, IntToLongFunction price)
	{
		if (method.isCostNotListed())
		{
			return null;
		}
		if (!method.hasItems())
		{
			return 0.0;
		}
		if (method.getXpPerAction() == null || method.getXpPerAction() <= 0 || !hasPrices(method, price))
		{
			return null;
		}
		return gpPerAction(method, price) / method.getXpPerAction();
	}

	private static boolean hasPrices(TrainingMethod method, IntToLongFunction price)
	{
		return method.getInputs().stream().allMatch(i -> price.applyAsLong(i.getId()) > 0)
			&& method.getOutputs().stream().allMatch(i -> price.applyAsLong(i.getId()) > 0);
	}

	/** GP profit (positive) or cost (negative) to the target, or null without items or when a price or cost is missing. */
	public static Long gpToTarget(TrainingMethod method, long xpLeft, IntToLongFunction price)
	{
		long actions = actions(xpLeft, method.getXpPerAction());
		if (method.isCostNotListed() || !method.hasItems() || actions < 0 || !hasPrices(method, price))
		{
			return null;
		}
		return Math.round(actions * gpPerAction(method, price));
	}

	/** The plan for one skill with the chosen method, counted from the level the method needs. */
	public static SkillPlan plan(int currentXp, int targetXp, TrainingMethod method, IntToLongFunction price)
	{
		return plan(currentXp, targetXp, method, price, Double.NaN);
	}

	public static SkillPlan plan(int currentXp, int targetXp, TrainingMethod method, IntToLongFunction price,
		double ownXpPerHour)
	{
		boolean own = ownXpPerHour > 0;
		if (method == null)
		{
			int left = xpLeft(currentXp, targetXp);
			return new SkillPlan(left, own ? hours(left, ownXpPerHour) : left == 0 ? 0 : Double.NaN, -1, null,
				left > 0 && !own, false, Collections.emptyList(), Collections.emptyList());
		}
		SkillPlan plan = path(currentXp, targetXp, Collections.singletonList(method), TrainingPath.Choice.FASTEST,
			price);
		if (!own || Double.isNaN(plan.getHours()))
		{
			return plan;
		}
		int counted = xpLeft(Math.max(currentXp, Experience.getXpForLevel(method.getLevel())), targetXp);
		return plan.withHours(hours(counted, ownXpPerHour));
	}

	/** The plan for one skill, changing method along the way. */
	public static SkillPlan path(int currentXp, int targetXp, Collection<TrainingMethod> methods,
		TrainingPath.Choice choice, IntToLongFunction price)
	{
		List<TrainingPath.Step> steps = TrainingPath.steps(currentXp, targetXp, methods, choice, price);
		double hours = steps.isEmpty() ? 0 : Double.NaN;
		long actions = steps.isEmpty() ? 0 : -1;
		Long gp = null;
		boolean notCounted = false;
		boolean gpMissing = false;
		List<TrainingMethod> used = new ArrayList<>();
		for (TrainingPath.Step s : steps)
		{
			if (s.getMethod() == null)
			{
				notCounted = true;
				continue;
			}
			hours = (used.isEmpty() ? 0 : hours) + s.getHours();
			actions = used.isEmpty() ? s.getActions() : -1;
			used.add(s.getMethod());
			gpMissing |= s.isGpMissing();
			if (s.getGp() != null)
			{
				gp = (gp == null ? 0 : gp) + s.getGp();
			}
		}
		List<TrainingMethod> skipped = new ArrayList<>();
		for (TrainingMethod m : methods)
		{
			if (choice == TrainingPath.Choice.CHEAPEST && !used.contains(m) && gpPerXp(m, price) == null
				&& currentXp < targetXp && Experience.getXpForLevel(m.getLevel()) < targetXp)
			{
				skipped.add(m);
			}
		}
		return new SkillPlan(xpLeft(currentXp, targetXp), hours, actions, gp, notCounted, gpMissing, steps, skipped);
	}

	/** Totals across skills; levels without a method and GP that is not known are left out. */
	public static Summary summarize(Collection<SkillPlan> plans)
	{
		double hours = 0;
		Long gp = null;
		int skillsLeft = 0;
		int notCounted = 0;
		int gpMissing = 0;
		for (SkillPlan p : plans)
		{
			if (p.getXpLeft() <= 0)
			{
				continue;
			}
			skillsLeft++;
			notCounted += p.isNotCounted() ? 1 : 0;
			gpMissing += p.isGpMissing() ? 1 : 0;
			if (!Double.isNaN(p.getHours()))
			{
				hours += p.getHours();
			}
			if (p.getGp() != null)
			{
				gp = (gp == null ? 0 : gp) + p.getGp();
			}
		}
		return new Summary(hours, gp, skillsLeft, notCounted, gpMissing);
	}

	@lombok.Value
	public static class SkillPlan
	{
		int xpLeft;
		@lombok.With
		double hours;
		long actions;
		Long gp;
		boolean notCounted;
		boolean gpMissing;
		List<TrainingPath.Step> steps;
		List<TrainingMethod> skipped;
	}

	@lombok.Value
	public static class Summary
	{
		double hours;
		Long gp;
		int skillsLeft;
		int skillsNotCounted;
		int skillsGpMissing;
	}
}
