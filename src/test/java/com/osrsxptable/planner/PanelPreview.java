package com.osrsxptable.planner;

import com.google.gson.Gson;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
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

		int[] xp = new int[Skill.values().length];
		int[] levels = {85, 80, 90, 88, 86, 70, 82, 92, 75, 78, 80, 72, 74, 68, 72, 66, 70, 72, 78, 80, 65, 76, 74, 50};
		for (int i = 0; i < levels.length; i++)
		{
			xp[i] = Experience.getXpForLevel(levels[i]) + 1_234;
		}
		// Fixed sample prices (a GE snapshot from 2026-12-15) so the screenshots do not depend on the live market.
		Map<String, Long> sample;
		try (java.io.Reader r = new java.io.InputStreamReader(
			PanelPreview.class.getResourceAsStream("sample-prices.json"), java.nio.charset.StandardCharsets.UTF_8))
		{
			sample = new Gson().fromJson(r, new com.google.gson.reflect.TypeToken<Map<String, Long>>()
			{
			}.getType());
		}
		java.util.function.IntToLongFunction prices = id -> sample.getOrDefault(String.valueOf(id), 0L);

		SwingUtilities.invokeAndWait(() ->
		{
			try
			{
				PlannerPanel panel = new PlannerPanel(methods, new SkillIconManager());
				panel.setOptions(false, true);
				panel.setData(xp, prices);
				write(panel, new File(dir, "panel-summary.png"), 820);
				panel.expand(Skill.PRAYER, true);
				panel.refresh();
				write(panel, new File(dir, "panel-prayer-expanded.png"), 560);
				panel.expand(Skill.PRAYER, false);
				panel.expand(Skill.COOKING, true);
				panel.refresh();
				write(panel, new File(dir, "panel-cooking-expanded.png"), 620);
			}
			catch (Exception e)
			{
				throw new RuntimeException(e);
			}
		});
		System.out.println("Wrote previews to " + dir);
		System.exit(0);
	}

	private static void write(JComponent c, File file, int maxHeight) throws Exception
	{
		int w = 242;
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
