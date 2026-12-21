package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.BeforeClass;
import org.junit.Test;

public class PlannerPanelTest
{
	@BeforeClass
	public static void headless()
	{
		System.setProperty("java.awt.headless", "true");
	}

	private static <T extends Component> List<T> all(Component c, Class<T> type, List<T> out)
	{
		if (type.isInstance(c))
		{
			out.add(type.cast(c));
		}
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				all(child, type, out);
			}
		}
		return out;
	}

	private static List<String> labels(Component c)
	{
		List<String> texts = new ArrayList<>();
		for (JLabel l : all(c, JLabel.class, new ArrayList<>()))
		{
			texts.add(l.getText());
		}
		return texts;
	}

	private static int[] xp()
	{
		int[] xp = new int[Skill.values().length];
		for (Skill s : PlannerPanel.trainableSkills())
		{
			xp[s.ordinal()] = Experience.getXpForLevel(70);
		}
		return xp;
	}

	@Test
	public void ownRateShownWhenUsedAndUntickedWhenItResets() throws Exception
	{
		Map<Skill, List<TrainingMethod>> methods = MethodData.load(new Gson());
		PlannerPanel panel = new PlannerPanel(methods, null);
		panel.setData(xp(), id -> 0);
		Map<Skill, Double> rates = new EnumMap<>(Skill.class);
		rates.put(Skill.ATTACK, 61_000.0);
		panel.setRates(rates);
		JCheckBox attack = all(panel, JCheckBox.class, new ArrayList<>()).get(0);
		assertTrue(attack.isEnabled());
		attack.doClick();
		assertTrue(labels(panel).contains("XP/h (yours): 61,000"));
		int left = Experience.getXpForLevel(99) - Experience.getXpForLevel(70);
		assertTrue(labels(panel).contains("Hours left: " + PlannerPanel.formatHours(left / 61_000.0)));

		panel.setRates(Collections.emptyMap());
		assertFalse(attack.isSelected());
		assertFalse(attack.isEnabled());
		assertFalse(labels(panel).contains("XP/h (yours): 61,000"));
	}

	@Test
	public void skillWithoutMethodPlansWithOwnRate() throws Exception
	{
		Map<Skill, List<TrainingMethod>> methods = new EnumMap<>(Skill.class);
		PlannerPanel panel = new PlannerPanel(methods, null);
		panel.setData(xp(), id -> 0);
		Map<Skill, Double> rates = new EnumMap<>(Skill.class);
		rates.put(Skill.ATTACK, 50_000.0);
		panel.setRates(rates);
		assertTrue(labels(panel).contains("No method listed"));
		all(panel, JCheckBox.class, new ArrayList<>()).get(0).doClick();
		int left = Experience.getXpForLevel(99) - Experience.getXpForLevel(70);
		assertTrue(labels(panel).contains("XP/h (yours): 50,000"));
		assertTrue(labels(panel).contains("Hours left: " + PlannerPanel.formatHours(left / 50_000.0)));
	}
}
