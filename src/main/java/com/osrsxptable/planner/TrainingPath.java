package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.IntToLongFunction;
import lombok.Value;
import net.runelite.api.Experience;

/**
 * Splits the way to a target into steps, using the best usable method at each level.
 */
public final class TrainingPath
{
	public enum Choice
	{
		FASTEST("Fastest path"),
		CHEAPEST("Cheapest path");

		private final String label;

		Choice(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	/** One stretch of XP; the method is null when none is usable there. */
	@Value
	public static class Step
	{
		int fromXp;
		int toXp;
		TrainingMethod method;
		double hours;
		long actions;
		Long gp;

		boolean isGpMissing()
		{
			return method != null && gp == null && (method.isCostNotListed() || method.hasItems());
		}
	}

	private TrainingPath()
	{
	}

	public static List<Step> steps(int currentXp, int targetXp, Collection<TrainingMethod> methods, Choice choice,
		IntToLongFunction price)
	{
		List<Step> steps = new ArrayList<>();
		int start = currentXp;
		int from = currentXp;
		TrainingMethod method = null;
		while (from < targetXp)
		{
			int level = Experience.getLevelForXp(from);
			int to = targetXp;
			TrainingMethod best = null;
			for (TrainingMethod m : methods)
			{
				if (m.getLevel() > level)
				{
					to = Math.min(to, Experience.getXpForLevel(m.getLevel()));
				}
				else if (best == null || isBetter(m, best, choice, price))
				{
					best = m;
				}
			}
			if (best != method && from > start)
			{
				steps.add(step(start, from, method, price));
				start = from;
			}
			method = best;
			from = to;
		}
		if (start < targetXp)
		{
			steps.add(step(start, targetXp, method, price));
		}
		return steps;
	}

	private static Step step(int from, int to, TrainingMethod method, IntToLongFunction price)
	{
		int xp = to - from;
		return method == null ? new Step(from, to, null, Double.NaN, -1, null)
			: new Step(from, to, method, PlanCalculator.hours(xp, method.getXpPerHour()),
				PlanCalculator.actions(xp, method.getXpPerAction()), PlanCalculator.gpToTarget(method, xp, price));
	}

	private static boolean isBetter(TrainingMethod a, TrainingMethod b, Choice choice, IntToLongFunction price)
	{
		int speed = Double.compare(a.getXpPerHour(), b.getXpPerHour());
		int gp = Double.compare(gpRank(a, price), gpRank(b, price));
		return choice == Choice.FASTEST ? speed > 0 || (speed == 0 && gp > 0) : gp > 0 || (gp == 0 && speed > 0);
	}

	private static double gpRank(TrainingMethod method, IntToLongFunction price)
	{
		Double gp = PlanCalculator.gpPerXp(method, price);
		return gp == null ? Double.NEGATIVE_INFINITY : gp;
	}
}
