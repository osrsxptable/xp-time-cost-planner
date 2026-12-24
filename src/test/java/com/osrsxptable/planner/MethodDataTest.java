package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;
import org.junit.Test;

public class MethodDataTest
{
	@Test
	public void everySkillHasTwoToEightValidMethods() throws Exception
	{
		Map<Skill, List<TrainingMethod>> data = MethodData.load(new Gson());
		for (Skill skill : PlannerPanel.trainableSkills())
		{
			List<TrainingMethod> list = data.get(skill);
			assertNotNull(skill + " missing", list);
			assertTrue(skill + " has " + list.size(), list.size() >= 2 && list.size() <= 8);
			for (TrainingMethod m : list)
			{
				assertNotNull(m.getName());
				assertEquals(skill + " " + m.getName(), 1,
					list.stream().filter(o -> m.getName().equals(o.getName())).count());
				assertTrue(skill + " " + m.getName(), m.getXpPerHour() > 0);
				assertTrue(skill + " " + m.getName(), m.getLevel() >= 1 && m.getLevel() <= 99);
				assertTrue(skill + " " + m.getName(), m.getXpPerAction() == null || m.getXpPerAction() > 0);
				m.getInputs().forEach(i -> assertTrue(i.getId() > 0 && i.getQty() > 0));
				m.getOutputs().forEach(i -> assertTrue(i.getId() > 0 && i.getQty() > 0));
			}
		}
	}
}
