package com.osrsxptable.planner;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import lombok.Value;
import net.runelite.api.Skill;

public final class SavedPlans
{
	private static final String METHOD = "skillMethod.";
	private static final String TARGET = "skillTarget.";

	/** String settings of one game account; a null value removes the key. */
	public interface Settings
	{
		String get(String key);

		void set(String key, String value);
	}

	/** The picked method or path, or null; the target is 0 for the default, -1 for 200M, else a level. */
	@Value
	public static class Plan
	{
		static final Plan NONE = new Plan(null, 0);

		String method;
		int target;
	}

	private final Settings settings;

	public SavedPlans(Settings settings)
	{
		this.settings = settings;
	}

	public Map<Skill, Plan> load()
	{
		Map<Skill, Plan> plans = new EnumMap<>(Skill.class);
		for (Skill skill : PlannerPanel.trainableSkills())
		{
			String target = settings.get(key(TARGET, skill));
			plans.put(skill, new Plan(settings.get(key(METHOD, skill)),
				target == null ? 0 : PlannerPanel.parseTarget(target)));
		}
		return plans;
	}

	public void save(Skill skill, Plan plan)
	{
		settings.set(key(METHOD, skill), plan.getMethod());
		settings.set(key(TARGET, skill), plan.getTarget() == 0 ? null : PlannerPanel.targetText(plan.getTarget()));
	}

	private static String key(String prefix, Skill skill)
	{
		return prefix + skill.name().toLowerCase(Locale.ROOT);
	}
}
