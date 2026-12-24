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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToLongFunction;
import javax.swing.CellRendererPane;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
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
		pick(panel, "Scurrius (solo, group variant) (50)");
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
		pick(panel, "Oak trees (15)");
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
		assertEquals("My rate: pick a method first", own.getText());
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
		assertTrue(labels(panel).contains("Net GP: not known"));
		pick(panel, "Fastest path");
		assertTrue(labels(panel).contains("GP not counted, price missing: Teak trees (no tick manipulation)"));
	}

	private static PlannerPanel only(Skill skill, int level) throws Exception
	{
		Map<Skill, List<TrainingMethod>> methods = new EnumMap<>(Skill.class);
		methods.put(skill, MethodData.load(new Gson()).get(skill));
		PlannerPanel panel = new PlannerPanel(methods, null);
		panel.setData(xp(level), id -> 10);
		return panel;
	}

	@Test
	public void unlistedCostIsNamed() throws Exception
	{
		PlannerPanel panel = only(Skill.SLAYER, 70);
		assertTrue(labels(panel).contains("GP: cost not listed"));
		pick(panel, "Cheapest path");
		assertTrue(labels(panel).contains("Level 70 to 99: Temple Trekking"));
		assertTrue(labels(panel).toString().contains("Not compared, cost not listed: Duradel tasks: Kalphites (cannon)"));
		pick(panel, "Duradel tasks: Dust devils (barrage) (65)");
		assertTrue(labels(panel).contains("GP: cost not listed"));
	}

	@Test
	public void pathChoiceReturnsWhenTheListRefills() throws Exception
	{
		PlannerPanel panel = only(Skill.AGILITY, 50);
		pick(panel, "Cheapest path");
		panel.setOptions(false, false);
		assertTrue(labels(panel).contains("No method listed"));
		panel.setOptions(false, true);
		assertEquals("Cheapest path", box(panel).getSelectedItem().toString());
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
		assertEquals("Fastest path", box(panel).getSelectedItem().toString());
		panel.setOptions(false, true);
		assertEquals("Teak trees (no tick manipulation) (35)", box(panel).getSelectedItem().toString());
	}

	private static PlannerPanel saving(SavedPlans plans) throws Exception
	{
		Map<Skill, List<TrainingMethod>> methods = new EnumMap<>(Skill.class);
		methods.put(Skill.WOODCUTTING, MethodData.load(new Gson()).get(Skill.WOODCUTTING));
		PlannerPanel panel = new PlannerPanel(methods, null, (boss, goal) ->
		{
		}, plans::save, () ->
		{
		});
		panel.setPlans(plans.load());
		panel.setData(xp(50), id -> 10);
		return panel;
	}

	private static JTextField target(PlannerPanel panel)
	{
		return all(panel, JTextField.class, new ArrayList<>())
			.get(PlannerPanel.trainableSkills().indexOf(Skill.WOODCUTTING));
	}

	private static void type(PlannerPanel panel, String text)
	{
		target(panel).setText(text);
		target(panel).postActionEvent();
	}

	private static SavedPlans plans(Map<String, String> settings)
	{
		return new SavedPlans(new SavedPlans.Settings()
		{
			@Override
			public String get(String key)
			{
				return settings.get(key);
			}

			@Override
			public void set(String key, String value)
			{
				if (value == null)
				{
					settings.remove(key);
				}
				else
				{
					settings.put(key, value);
				}
			}
		});
	}

	@Test
	public void pickAndTargetAreSavedAndLoaded() throws Exception
	{
		Map<String, String> settings = new HashMap<>();
		PlannerPanel panel = saving(plans(settings));
		assertTrue(settings.isEmpty());
		pick(panel, "Yew trees (60)");
		type(panel, "200m");
		type(panel, "abc");
		assertEquals("200M", target(panel).getText());

		PlannerPanel again = saving(plans(settings));
		assertEquals("Yew trees (60)", box(again).getSelectedItem().toString());
		assertEquals("200M", target(again).getText());
		pick(again, "Cheapest path");
		type(again, "");
		assertEquals(Collections.singletonMap("skillMethod.woodcutting", "CHEAPEST"), settings);
		again = saving(plans(settings));
		assertEquals("Cheapest path", box(again).getSelectedItem().toString());
		assertEquals("", target(again).getText());
	}

	@Test
	public void unknownSavedValuesFallBackToTheDefaults() throws Exception
	{
		Map<String, String> settings = new HashMap<>();
		settings.put("skillMethod.woodcutting", "Removed trees");
		settings.put("skillTarget.woodcutting", "500");
		PlannerPanel panel = saving(plans(settings));
		assertEquals("Fastest path", box(panel).getSelectedItem().toString());
		assertEquals("", target(panel).getText());
	}

	@Test
	public void accountsKeepTheirOwnPlans() throws Exception
	{
		SavedPlans first = plans(new HashMap<>());
		SavedPlans second = plans(new HashMap<>());
		PlannerPanel panel = saving(first);
		pick(panel, "Yew trees (60)");
		type(panel, "80");

		panel.setPlans(second.load());
		assertEquals("Fastest path", box(panel).getSelectedItem().toString());
		assertEquals("", target(panel).getText());
		panel.setPlans(first.load());
		assertEquals("Yew trees (60)", box(panel).getSelectedItem().toString());
		assertEquals("80", target(panel).getText());
	}

	@Test
	public void fastestPathIsTheDefaultAndAPickedMethodStays() throws Exception
	{
		PlannerPanel panel = new PlannerPanel(MethodData.load(new Gson()), null);
		panel.setOptions(false, true);
		panel.setData(xp(12), id -> 10);
		for (JComboBox<?> box : all(panel, JComboBox.class, new ArrayList<>()))
		{
			assertEquals(TrainingPath.Choice.FASTEST, box.getSelectedItem());
		}

		panel = woodcutting(12, id -> 10);
		pick(panel, "Oak trees (15)");
		panel.setData(null, id -> 10);
		panel.setData(xp(50), id -> 10);
		panel.setOptions(true, true);
		assertEquals("Oak trees (15)", box(panel).getSelectedItem().toString());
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
			panel.setSlayerTask(1_234, 12.5);
			panel.setBosses(PanelPreview.bosses());
			PlannerPanel.trainableSkills().forEach(s -> panel.expand(s, true));
			for (int item = 0; item < 11; item++)
			{
				for (JComboBox<?> box : all(panel, JComboBox.class, new ArrayList<>()))
				{
					box.setSelectedIndex(Math.min(item, box.getItemCount() - 1));
				}
				PanelPreview.showTab(panel, item == 10 ? "Bosses" : "Skills");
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

	@Test
	public void slayerTaskLineShowsCountThenTimeAndHidesWithoutATask() throws Exception
	{
		PlannerPanel panel = only(Skill.SLAYER, 80);
		panel.setSlayerTask(87, Double.NaN);
		assertTrue(labels(panel).contains("Task: 87 left"));
		panel.setSlayerTask(87, 41 / 60.0);
		assertTrue(labels(panel).contains("Task: 87 left, about 41 m"));
		panel.setSlayerTask(0, Double.NaN);
		assertFalse(labels(panel).toString().contains("Task:"));
	}

	@Test
	public void netLeavesOutBossesWithoutLootSeen() throws Exception
	{
		BossSession session = new BossSession(null);
		for (int i = 1; i <= 2; i++)
		{
			session.onSupply(new SupplyUse.Used("Shark", 8_000), i * 600_000L - 1_000);
			session.onCount(new KillLines.KillCount("Wintertodt", i), i * 1_000, i * 600_000L);
		}
		PlannerPanel panel = only(Skill.SLAYER, 80);
		PanelPreview.showTab(panel, "Bosses");
		panel.setBosses(session.snapshot());
		assertTrue(labels(panel).toString().contains("Supplies"));
		assertFalse(labels(panel).toString().contains("Net"));

		session.onSupply(new SupplyUse.Used("Shark", 2_000), 1_790_000);
		session.onCount(new KillLines.KillCount("Vorkath", 1), 3_000, 1_800_000);
		session.onTime(new KillLines.KillTime(120, null, false, KillLines.TIME_FIGHT), 3_000);
		session.onNpcLoot("Vorkath", 9_000, 3_000);
		panel.setBosses(session.snapshot());
		assertTrue(labels(panel).toString(), labels(panel).contains("Net: 7,000 gp"));
		assertTrue(labels(panel).contains("Not in net, no loot seen: Wintertodt"));
	}
}
