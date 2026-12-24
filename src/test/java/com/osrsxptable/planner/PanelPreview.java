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
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;

/**
 * Renders the panel with sample stats and fixed prices to PNG files, without a game client.
 * Run with: ./gradlew preview
 */
public class PanelPreview
{
	public static void main(String[] args) throws Exception
	{
		File dir = new File(args.length > 0 ? args[0] : "preview");
		dir.mkdirs();
		RuneLiteLAF.setup();
		Map<Skill, List<TrainingMethod>> methods = MethodData.load(new Gson());

		// Fixed sample prices (a GE snapshot from 2026-12-15) so the screenshots do not depend on the live market.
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
