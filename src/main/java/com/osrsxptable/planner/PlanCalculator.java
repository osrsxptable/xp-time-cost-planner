package com.osrsxptable.planner;

import java.util.Collection;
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

	/** GP profit (positive) or cost (negative) to the target, or null when the method has no priced items. */
	public static Long gpToTarget(TrainingMethod method, long xpLeft, IntToLongFunction price)
	{
		long actions = actions(xpLeft, method.getXpPerAction());
		if (!method.hasItems() || actions < 0)
		{
			return null;
		}
		return Math.round(actions * gpPerAction(method, price));
	}

	/** The plan for one skill with the chosen method. */
	public static SkillPlan plan(int currentXp, int targetXp, TrainingMethod method, IntToLongFunction price)
	{
		return plan(currentXp, targetXp, method, price, Double.NaN);
	}

	public static SkillPlan plan(int currentXp, int targetXp, TrainingMethod method, IntToLongFunction price,
		double ownXpPerHour)
	{
		int left = xpLeft(currentXp, targetXp);
		boolean own = ownXpPerHour > 0;
		if (method == null)
		{
			return new SkillPlan(left, own ? hours(left, ownXpPerHour) : Double.NaN, -1, null);
		}
		return new SkillPlan(left, hours(left, own ? ownXpPerHour : method.getXpPerHour()),
			actions(left, method.getXpPerAction()), gpToTarget(method, left, price));
	}

	/** Totals across skills; skills without a method or price are left out of that total. */
	public static Summary summarize(Collection<SkillPlan> plans)
	{
		double hours = 0;
		long gp = 0;
		int skillsLeft = 0;
		boolean missingRate = false;
		for (SkillPlan p : plans)
		{
			if (p.getXpLeft() <= 0)
			{
				continue;
			}
			skillsLeft++;
			if (Double.isNaN(p.getHours()))
			{
				missingRate = true;
			}
			else
			{
				hours += p.getHours();
			}
			if (p.getGp() != null)
			{
				gp += p.getGp();
			}
		}
		return new Summary(hours, gp, skillsLeft, missingRate);
	}

	@lombok.Value
	public static class SkillPlan
	{
		int xpLeft;
		double hours;
		long actions;
		Long gp;
	}

	@lombok.Value
	public static class Summary
	{
		double hours;
		long gp;
		int skillsLeft;
		boolean missingRate;
	}
}
