package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToLongFunction;
import javax.swing.CellRendererPane;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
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
			if (l.isVisible() && l.getText() != null)
			{
				texts.add(l.getText().replace("<br>", " ").replaceAll("<[^>]+>", ""));
			}
		}
		return texts;
	}

	private static int[] xp()
	{
		return xp(70);
	}

	private static int[] xp(int level)
	{
		int[] xp = new int[Skill.values().length];
		for (Skill s : PlannerPanel.trainableSkills())
		{
			xp[s.ordinal()] = Experience.getXpForLevel(level);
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

	private static PlannerPanel woodcutting(int level, IntToLongFunction price) throws Exception
	{
		Map<Skill, List<TrainingMethod>> methods = new EnumMap<>(Skill.class);
		methods.put(Skill.WOODCUTTING, MethodData.load(new Gson()).get(Skill.WOODCUTTING));
		PlannerPanel panel = new PlannerPanel(methods, null);
		panel.setData(xp(level), price);
		return panel;
	}

	@SuppressWarnings("unchecked")
	private static JComboBox<Object> box(PlannerPanel panel)
	{
		for (JComboBox<?> box : all(panel, JComboBox.class, new ArrayList<>()))
		{
			if (box.getItemCount() > 0)
			{
				return (JComboBox<Object>) box;
			}
		}
		throw new AssertionError("no methods");
	}

	private static void pick(PlannerPanel panel, String name)
	{
		JComboBox<Object> box = box(panel);
		for (int i = 0; i < box.getItemCount(); i++)
		{
			if (box.getItemAt(i).toString().equals(name))
			{
				box.setSelectedIndex(i);
				return;
			}
		}
		throw new AssertionError(name);
	}

	@Test
	public void pathListsStepsAndTurnsOwnRateOff() throws Exception
	{
		PlannerPanel panel = woodcutting(15, id -> 10);
		assertEquals("Oak trees (15)", box(panel).getSelectedItem().toString());
		Map<Skill, Double> rates = new EnumMap<>(Skill.class);
		rates.put(Skill.WOODCUTTING, 50_000.0);
		panel.setRates(rates);
		JCheckBox own = all(panel, JCheckBox.class, new ArrayList<>()).stream().filter(Component::isEnabled)
			.findFirst().get();
		own.doClick();
		assertTrue(own.isSelected());

		pick(panel, "Fastest path");
		assertFalse(own.isSelected());
		assertFalse(own.isEnabled());
		assertEquals("My rate: single method only", own.getText());
		List<String> labels = labels(panel);
		assertTrue(labels.contains("Level 15 to 30: Oak trees"));
		assertTrue(labels.contains("Level 30 to 35: Willow trees"));
		assertTrue(labels.contains("Level 35 to 99: Teak trees (no tick manipulation)"));

		pick(panel, "Oak trees (15)");
		assertTrue(own.isEnabled());
		assertFalse(labels(panel).contains("Level 15 to 30: Oak trees"));
	}

	@Test
	public void methodAboveLevelSaysFromWhichLevel() throws Exception
	{
		PlannerPanel panel = woodcutting(50, id -> 10);
		pick(panel, "Redwood trees (90)");
		double hours = (Experience.getXpForLevel(99) - Experience.getXpForLevel(90)) / 70_000.0;
		List<String> labels = labels(panel);
		assertTrue(labels.contains("Hours from level 90: " + PlannerPanel.formatHours(hours)));
		assertTrue(labels.contains("Works from level 90. Not counted: levels 50 to 89."));
		assertTrue(labels.contains("\u2192 99  " + PlannerPanel.formatHours(hours) + "*"));
	}

	@Test
	public void missingPriceIsNamed() throws Exception
	{
		PlannerPanel panel = woodcutting(50, id -> 0);
		assertTrue(labels(panel).contains("GP: price missing"));
		assertTrue(labels(panel).contains("Net GP: price missing"));
		pick(panel, "Fastest path");
		assertTrue(labels(panel).contains("GP not counted, price missing: Teak trees (no tick manipulation)"));
	}

	@Test
	public void choiceSurvivesLogoutAndMembersSwitch() throws Exception
	{
		PlannerPanel panel = woodcutting(50, id -> 10);
		pick(panel, "Cheapest path");
		panel.setData(null, id -> 10);
		panel.setData(xp(50), id -> 10);
		panel.setOptions(false, false);
		assertEquals("Cheapest path", box(panel).getSelectedItem().toString());
		assertFalse(labels(panel).toString().contains("Teak"));

		panel.setOptions(false, true);
		pick(panel, "Teak trees (no tick manipulation) (35)");
		panel.setOptions(false, false);
		assertEquals("Willow trees (30)", box(panel).getSelectedItem().toString());
	}

	@Test
	public void targetReachedShowsNothingToDo() throws Exception
	{
		PlannerPanel panel = woodcutting(99, id -> 10);
		pick(panel, "Cheapest path");
		assertTrue(labels(panel).contains("Target reached, nothing to do"));
		assertFalse(labels(panel).toString().contains("Level 99 to"));
	}

	private static void layout(Component c)
	{
		c.doLayout();
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				layout(child);
			}
		}
	}

	@Test
	public void noTextIsCutOffAtPanelWidth() throws Exception
	{
		RuneLiteLAF.setup();
		Map<Skill, List<TrainingMethod>> methods = MethodData.load(new Gson());
		for (int level : new int[]{1, 12, 55, 97, 120})
		{
			PlannerPanel panel = new PlannerPanel(methods, new SkillIconManager());
			panel.setOptions(true, true);
			panel.setData(xp(level), id -> id % 7 == 0 ? 0 : id);
			PlannerPanel.trainableSkills().forEach(s -> panel.expand(s, true));
			for (int item = 0; item < 10; item++)
			{
				for (JComboBox<?> box : all(panel, JComboBox.class, new ArrayList<>()))
				{
					box.setSelectedIndex(Math.min(item, box.getItemCount() - 1));
				}
				all(panel, Component.class, new ArrayList<>()).forEach(Component::invalidate);
				panel.setSize(PluginPanel.PANEL_WIDTH, panel.getPreferredSize().height);
				layout(panel);
				for (JPanel row : all(panel, JPanel.class, new ArrayList<>()))
				{
					if (row.getLayout() instanceof BorderLayout)
					{
						Component west = ((BorderLayout) row.getLayout()).getLayoutComponent(BorderLayout.WEST);
						Component east = ((BorderLayout) row.getLayout()).getLayoutComponent(BorderLayout.EAST);
						assertTrue(level + " " + labels(row),
							west == null || east == null || west.getX() + west.getWidth() < east.getX());
					}
				}
				List<Component> texts = new ArrayList<>();
				texts.addAll(all(panel, JLabel.class, new ArrayList<>()));
				texts.addAll(all(panel, JCheckBox.class, new ArrayList<>()));
				for (Component text : texts)
				{
					if (text.isVisible() && !(text.getParent() instanceof CellRendererPane))
					{
						String value = text instanceof JLabel ? ((JLabel) text).getText() : ((JCheckBox) text).getText();
						assertTrue(level + " " + value, text.getWidth() >= text.getPreferredSize().width);
						assertTrue(level + " " + value, text.getHeight() >= text.getPreferredSize().height);
					}
				}
			}
		}
	}
}
