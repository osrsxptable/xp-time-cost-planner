package com.osrsxptable.planner;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntToLongFunction;
import javax.imageio.ImageIO;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;
import net.runelite.client.ui.laf.RuneLiteLAF;

public class PanelPreview
{
	public static void main(String[] args) throws Exception
	{
		File dir = new File(args.length > 0 ? args[0] : "preview");
		dir.mkdirs();
		RuneLiteLAF.setup();
		Map<Skill, List<TrainingMethod>> methods = MethodData.load(new Gson());

		Map<String, Long> sample;
		try (java.io.Reader r = new java.io.InputStreamReader(
			PanelPreview.class.getResourceAsStream("sample-prices.json"), java.nio.charset.StandardCharsets.UTF_8))
		{
			sample = new Gson().fromJson(r, new com.google.gson.reflect.TypeToken<Map<String, Long>>()
			{
			}.getType());
		}
		IntToLongFunction prices = id -> sample.getOrDefault(String.valueOf(id), 0L);

		SwingUtilities.invokeAndWait(() ->
		{
			try
			{
				PlannerPanel panel = new PlannerPanel(methods, new SkillIconManager());
				panel.setOptions(false, true);
				panel.setData(xp(85, 80, 90, 88, 86, 70, 82, 92, 75, 78, 80, 72, 74, 68, 72, 66, 70, 72, 78, 80, 65,
					76, 74, 50), prices);
				write(panel, new File(dir, "panel-summary.png"), 900);
				open(panel, dir, "panel-prayer-expanded.png", Skill.PRAYER, "Superior dragon bones at gilded altar (70)");
				open(panel, dir, "panel-cooking-expanded.png", Skill.COOKING, "Anglerfish (84)");

				panel.setSlayerTask(87, Double.NaN);
				write(panel, new File(dir, "panel-slayer-no-pace.png"), 900);
				panel.setSlayerTask(87, 41 / 60.0);
				write(panel, new File(dir, "panel-slayer-pace.png"), 900);
				open(panel, dir, "panel-slayer-expanded.png", Skill.SLAYER, "Fastest path");
				showTab(panel, "Bosses");
				write(panel, new File(dir, "panel-bosses-empty.png"), 900);
				panel.setBosses(bosses());
				write(panel, new File(dir, "panel-bosses.png"), 900);
				showTab(panel, "Activity");
				layOutRows(find(panel, ActivityPanel.class));
				write(panel, new File(dir, "panel-activity-empty.png"), 900);
				panel.setActivity(activity(0));
				write(panel, new File(dir, "panel-activity.png"), 900);
				find(panel, ActivityPanel.class).setFilter(ActivityEvent.Group.TRADE);
				write(panel, new File(dir, "panel-activity-ge.png"), 900);
				find(panel, ActivityPanel.class).setFilter(ActivityPanel.ALL);
				panel.setActivity(activity(ActivityLog.MAX_EVENTS));
				write(panel, new File(dir, "panel-activity-full.png"), 1400);
				showTab(panel, "Skills");

				account(methods, prices, dir, "low", 12);
				account(methods, prices, dir, "mid", 55);
				account(methods, prices, dir, "high", 97);

				List<JComboBox<?>> boxes = new ArrayList<>();
				collect(panel, boxes);
				JComboBox<?> sailing = boxes.get(PlannerPanel.trainableSkills().indexOf(Skill.SAILING));
				write(list(sailing), new File(dir, "panel-method-list.png"), 600, PluginPanel.PANEL_WIDTH - 28);

				PlannerPanel free = new PlannerPanel(methods, new SkillIconManager());
				free.setOptions(false, false);
				free.setData(xp(12), prices);
				open(free, dir, "panel-free-smithing-fastest.png", Skill.SMITHING, "Fastest path");
				open(free, dir, "panel-free-cooking-fastest.png", Skill.COOKING, "Fastest path");

				PlannerPanel unpriced = new PlannerPanel(methods, new SkillIconManager());
				unpriced.setOptions(true, true);
				unpriced.setData(xp(55), id -> id == 383 || id == 3142 || id == 13439 ? 0 : prices.applyAsLong(id));
				open(unpriced, dir, "panel-no-price-fastest.png", Skill.COOKING, "Fastest path");
				open(unpriced, dir, "panel-no-price-cheapest.png", Skill.COOKING, "Cheapest path");
			}
			catch (Exception e)
			{
				throw new RuntimeException(e);
			}
		});
		System.out.println("Wrote previews to " + dir);
		System.exit(0);
	}

	static void showTab(PlannerPanel panel, String name)
	{
		MaterialTab tab = tab(panel, name);
		((MaterialTabGroup) tab.getParent()).select(tab);
	}

	private static MaterialTab tab(Container c, String name)
	{
		for (Component child : c.getComponents())
		{
			if (child instanceof MaterialTab && name.equals(((MaterialTab) child).getText()))
			{
				return (MaterialTab) child;
			}
			MaterialTab found = child instanceof Container ? tab((Container) child, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private static <T extends Component> T find(Container c, Class<T> type)
	{
		for (Component child : c.getComponents())
		{
			T found = type.isInstance(child) ? type.cast(child)
				: child instanceof Container ? find((Container) child, type) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	@SuppressWarnings("unchecked")
	private static void layOutRows(ActivityPanel panel)
	{
		JList<ActivityEvent> list = find(panel, JList.class);
		ListCellRenderer<? super ActivityEvent> rows = list.getCellRenderer();
		list.setCellRenderer((l, event, index, selected, focused) ->
		{
			Component row = rows.getListCellRendererComponent(l, event, index, selected, focused);
			row.setSize(l.getWidth(), l.getFixedCellHeight());
			layoutAll(row);
			return row;
		});
	}

	private static ActivityLog.View activity(int more)
	{
		ActivityLog log = new ActivityLog();
		long now = System.currentTimeMillis();
		for (int i = more; i > 0; i--)
		{
			event(log, now - 86_400_000L - i * 1_800_000L, ActivityEvent.Kind.GE_SELL, 536, 100 + i, 200_000L + i * 1_000, 0, "",
				"Dragon bones");
		}
		String earlier = log.save();
		log = new ActivityLog();
		log.load(earlier, id -> id == 536 ? "Dragon bones" : "");
		for (int minute = 0; minute <= 125; minute++)
		{
			for (int tick = 0; tick < 12; tick++)
			{
				log.played(now - (125 - minute) * 60_000L + tick * 5_000L);
			}
		}
		event(log, now - 7_200_000L, ActivityEvent.Kind.GE_BUY, 859, 1_000, -1_132_000, 0, "", "Magic longbow");
		event(log, now - 6_900_000L, ActivityEvent.Kind.SHOP_BUY, 561, 500, -95_400, 0, "", "Nature rune");
		event(log, now - 6_000_000L, ActivityEvent.Kind.HIGH_ALCH, 859, 640, 983_040, 0, "", "Magic longbow");
		event(log, now - 4_800_000L, ActivityEvent.Kind.LOOT, 11286, 14, 0, 3_412_000, "Vorkath", "Draconic visage");
		event(log, now - 4_500_000L, ActivityEvent.Kind.LOOT, 4151, 126, 0, 2_140_300, "Abyssal demon", "Abyssal whip");
		event(log, now - 4_200_000L, ActivityEvent.Kind.PICKUP, 995, 48_210, 48_210, 0, "", "Coins");
		event(log, now - 3_600_000L, ActivityEvent.Kind.LEFT, 11832, 9, 0, 34_500_000, "", "Bandos chestplate");
		event(log, now - 3_000_000L, ActivityEvent.Kind.DEATH, 12695, 4, -21_400, 83_200, "", "Super combat potion(4)");
		event(log, now - 1_200_000L, ActivityEvent.Kind.SHOP_SELL, 1127, 5, 124_800, 0, "", "Rune platebody");
		event(log, now - 600_000L, ActivityEvent.Kind.GE_SELL, 4151, 1, 1_486_660, 0, "", "Abyssal whip");
		event(log, now, ActivityEvent.Kind.LOOT, 20724, 1, 0, 2_950_000, "The Leviathan of the Scar", "Imbued heart");
		return log.view();
	}

	private static void event(ActivityLog log, long at, ActivityEvent.Kind kind, int item, long amount, long coins,
		long worth, String name, String itemName)
	{
		log.add(ActivityEvent.of(at, kind, item, amount, coins, worth, name, itemName, worth));
	}

	static BossSession.Snapshot bosses()
	{
		BossSession session = new BossSession(null);
		long now = 0;
		now = kills(session, now, "Wintertodt", 73, 3, 330, 0, 24_000);
		now = kills(session, now, "Corrupted Hunllef", 140, 2, 480, 0, 0);
		now = kills(session, now, "Vorkath", 611, 14, 128, 172_000, 21_500);
		session.setGoal("Vorkath", 1_000);
		return session.snapshot();
	}

	private static long kills(BossSession session, long now, String boss, int kc, int kills, int seconds, long loot,
		long supplies)
	{
		for (int i = 0; i < kills; i++)
		{
			now += (seconds + 20) * 1000L;
			int tick = (int) (now / 600);
			session.onSupply(supplies > 0 ? new SupplyUse.Used("Prayer potion", supplies)
				: new SupplyUse.Used("Paddlefish", 0), now - 30_000);
			if (supplies == 0)
			{
				session.onSupply(new SupplyUse.Used("Egniol potion", 0), now - 20_000);
			}
			session.onTime(new KillLines.KillTime(seconds + i % 3, null, false, KillLines.TIME_FIGHT), tick);
			session.onCount(new KillLines.KillCount(boss, kc + i), tick, now);
			session.onNpcLoot(boss, loot + i * loot / 40, tick);
		}
		return now;
	}

	private static int[] xp(int... levels)
	{
		int[] xp = new int[Skill.values().length];
		for (int i = 0; i < xp.length; i++)
		{
			xp[i] = Experience.getXpForLevel(levels[Math.min(i, levels.length - 1)]) + 100;
		}
		return xp;
	}

	private static void account(Map<Skill, List<TrainingMethod>> methods, IntToLongFunction prices, File dir,
		String name, int level) throws Exception
	{
		PlannerPanel panel = new PlannerPanel(methods, new SkillIconManager());
		panel.setOptions(level > 90, true);
		panel.setData(xp(level), prices);
		write(panel, new File(dir, "panel-" + name + "-summary.png"), 1400);
		for (Skill skill : new Skill[]{Skill.WOODCUTTING, Skill.COOKING, Skill.SAILING, Skill.CONSTRUCTION,
			Skill.SLAYER})
		{
			String file = "panel-" + name + "-" + skill.getName().toLowerCase(Locale.ROOT);
			open(panel, dir, file + "-fastest.png", skill, "Fastest path");
			open(panel, dir, file + "-cheapest.png", skill, "Cheapest path");
		}
		open(panel, dir, "panel-" + name + "-single.png", Skill.WOODCUTTING, "Redwood trees (90)");
	}

	private static void open(PlannerPanel panel, File dir, String file, Skill skill, String choice) throws Exception
	{
		panel.expand(skill, true);
		if (choice != null)
		{
			List<JComboBox<?>> boxes = new ArrayList<>();
			collect(panel, boxes);
			JComboBox<?> box = boxes.get(PlannerPanel.trainableSkills().indexOf(skill));
			for (int i = 0; i < box.getItemCount(); i++)
			{
				if (box.getItemAt(i).toString().equals(choice))
				{
					box.setSelectedIndex(i);
				}
			}
		}
		panel.refresh();
		write(panel, new File(dir, file), 1400);
		panel.expand(skill, false);
	}

	private static <T> JList<T> list(JComboBox<T> box)
	{
		JList<T> list = new JList<>(box.getModel());
		list.setCellRenderer(box.getRenderer());
		return list;
	}

	private static void collect(Component c, List<JComboBox<?>> boxes)
	{
		if (c instanceof JComboBox)
		{
			boxes.add((JComboBox<?>) c);
		}
		else if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				collect(child, boxes);
			}
		}
	}

	private static void write(JComponent c, File file, int maxHeight) throws Exception
	{
		write(c, file, maxHeight, PluginPanel.PANEL_WIDTH);
	}

	private static void write(JComponent c, File file, int maxHeight, int w) throws Exception
	{
		invalidateAll(c);
		Dimension pref = c.getPreferredSize();
		int h = Math.min(maxHeight, pref.height);
		c.setSize(w, pref.height);
		layoutAll(c);
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		c.paint(g);
		g.dispose();
		ImageIO.write(img, "png", file);
	}

	private static void layoutAll(java.awt.Component c)
	{
		c.doLayout();
		if (c instanceof java.awt.Container)
		{
			for (java.awt.Component child : ((java.awt.Container) c).getComponents())
			{
				layoutAll(child);
			}
		}
	}

	private static void invalidateAll(java.awt.Component c)
	{
		c.invalidate();
		if (c instanceof java.awt.Container)
		{
			for (java.awt.Component child : ((java.awt.Container) c).getComponents())
			{
				invalidateAll(child);
			}
		}
	}
}
