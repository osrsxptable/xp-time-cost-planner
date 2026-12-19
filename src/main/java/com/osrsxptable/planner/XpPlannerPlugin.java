package com.osrsxptable.planner;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@Slf4j
@PluginDescriptor(
	name = "XP Time & Cost Planner",
	description = "Hours and GP cost or profit to 99 or 200M per skill, with a choice of training methods",
	tags = {"xp", "99", "max", "planner", "skilling", "cost", "hours"}
)
public class XpPlannerPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ItemManager itemManager;

	@Inject
	private SkillIconManager skillIconManager;

	@Inject
	private XpPlannerConfig config;

	@Inject
	private Gson gson;

	private PlannerPanel panel;
	private NavigationButton navButton;
	private Set<Integer> itemIds;
	private boolean dirty;

	@Override
	protected void startUp() throws Exception
	{
		Map<Skill, List<TrainingMethod>> methods = MethodData.load(gson);
		itemIds = MethodData.itemIds(methods);
		panel = new PlannerPanel(methods, skillIconManager);
		panel.setOptions(config.defaultTarget() == XpPlannerConfig.DefaultTarget.MAX_XP, config.showMembersMethods());

		BufferedImage icon = buildIcon();
		navButton = NavigationButton.builder()
			.tooltip("XP Time & Cost Planner")
			.icon(icon)
			.priority(8)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		clientThread.invokeLater(this::pushStats);
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		panel = null;
		navButton = null;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			dirty = true;
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			pushStats();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		dirty = true;
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (dirty)
		{
			dirty = false;
			pushStats();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!XpPlannerConfig.GROUP.equals(event.getGroup()) || panel == null)
		{
			return;
		}
		boolean max = config.defaultTarget() == XpPlannerConfig.DefaultTarget.MAX_XP;
		boolean members = config.showMembersMethods();
		PlannerPanel p = panel;
		SwingUtilities.invokeLater(() -> p.setOptions(max, members));
	}

	/** Reads XP and prices on the client thread, then hands a snapshot to the panel. */
	private void pushStats()
	{
		if (panel == null)
		{
			return;
		}
		int[] xp = null;
		if (client.getGameState() == GameState.LOGGED_IN)
		{
			xp = new int[Skill.values().length];
			for (Skill skill : PlannerPanel.trainableSkills())
			{
				xp[skill.ordinal()] = client.getSkillExperience(skill);
			}
		}
		Map<Integer, Long> prices = new HashMap<>();
		for (int id : itemIds)
		{
			prices.put(id, (long) itemManager.getItemPrice(id));
		}
		int[] snapshot = xp;
		PlannerPanel p = panel;
		SwingUtilities.invokeLater(() -> p.setData(snapshot, id -> prices.getOrDefault(id, 0L)));
	}

	/** A small "XP" badge for the sidebar button. */
	private static BufferedImage buildIcon()
	{
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(new Color(0xFF, 0x98, 0x1F));
		g.fillRoundRect(0, 1, 16, 14, 4, 4);
		g.setColor(Color.BLACK);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
		g.drawString("XP", 2, 12);
		g.dispose();
		return img;
	}

	@Provides
	XpPlannerConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(XpPlannerConfig.class);
	}
}
