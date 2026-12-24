package com.osrsxptable.planner;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPCComposition;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@Slf4j
@PluginDescriptor(
	name = "XP Time & Cost Planner",
	description = "Plans the hours and GP to 99, 200M and boss goals, and tracks your supplies, loot and GP in and out",
	tags = {"xp", "99", "max", "planner", "skilling", "calculator", "cost", "hours", "boss", "slayer", "loot", "profit", "gp"}
)
public class XpPlannerPlugin extends Plugin implements BossSession.BestStore
{
	private static final Object[][] CHESTS = {
		{InterfaceID.RAIDS_REWARDS, "Chambers of Xeric", InventoryID.RAIDS_REWARDS},
		{InterfaceID.TOB_CHESTS, "Theatre of Blood", InventoryID.TOB_CHESTS},
		{InterfaceID.TOA_CHESTS, "Tombs of Amascut", InventoryID.TOA_CHESTS},
		{InterfaceID.BARROWS_REWARD, "Barrows chest", InventoryID.TRAIL_REWARDINV},
		{InterfaceID.PMOON_REWARD, "Lunar Chest", InventoryID.PMOON_REWARDINV},
	};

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

	@Inject
	private ConfigManager configManager;

	@Inject
	private EventBus eventBus;

	@Inject
	private ActivityTracker activity;

	private PlannerPanel panel;
	private NavigationButton navButton;
	private Set<Integer> itemIds;
	private boolean dirty;
	private boolean bossesDirty;
	private BossSession bosses;
	private SessionRate xpRates;
	private SupplyUse supplies;
	private SlayerPace slayer;
	private boolean slayerDirty;
	private SavedPlans savedPlans;

	@Override
	protected void startUp() throws Exception
	{
		Map<Skill, List<TrainingMethod>> methods = MethodData.load(gson);
		itemIds = MethodData.itemIds(methods);
		newSession();
		savedPlans = new SavedPlans(new AccountSettings());
		panel = new PlannerPanel(methods, skillIconManager, this::setBossGoal, this::savePlan, activity::clear);
		panel.setOptions(config.defaultTarget() == XpPlannerConfig.DefaultTarget.MAX_XP, config.showMembersMethods());

		BufferedImage icon = buildIcon();
		navButton = NavigationButton.builder()
			.tooltip("XP Time & Cost Planner")
			.icon(icon)
			.priority(8)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		clientThread.invokeLater(this::loadPlans);
		clientThread.invokeLater(this::pushStats);
		PlannerPanel p = panel;
		activity.start(view -> SwingUtilities.invokeLater(() -> p.setActivity(view)));
		eventBus.register(activity);
	}

	@Override
	protected void shutDown()
	{
		eventBus.unregister(activity);
		activity.stop();
		clientToolbar.removeNavigation(navButton);
		panel = null;
		navButton = null;
		bosses = null;
		xpRates = null;
		supplies = null;
		slayer = null;
	}

	private void newSession()
	{
		bosses = new BossSession(this);
		xpRates = new SessionRate();
		supplies = new SupplyUse(id -> itemManager.getItemComposition(id).getName(), itemManager::getItemPrice);
		slayer = new SlayerPace();
		slayerDirty = true;
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		newSession();
		bossesDirty = true;
		dirty = true;
		clientThread.invokeLater(this::loadPlans);
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (bosses == null || !readsType(event.getType()))
		{
			return;
		}
		int tick = client.getTickCount();
		KillLines.KillCount count = KillLines.parseCount(event.getMessage());
		if (count != null)
		{
			bosses.onCount(count, tick, System.currentTimeMillis());
			bossesDirty = true;
			return;
		}
		KillLines.KillTime time = KillLines.parseTime(event.getMessage());
		if (time != null)
		{
			bosses.onTime(time, tick);
			bossesDirty = true;
		}
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (supplies == null)
		{
			return;
		}
		String option = event.getMenuOption();
		int widget = event.getParam1();
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory != null && ("Eat".equals(option) || "Drink".equals(option))
			&& (widget == InterfaceID.Inventory.ITEMS || widget == InterfaceID.Bankside.ITEMS))
		{
			supplies.onConsumeClick(event.getParam0(), inventory.getItems(), client.getTickCount());
			return;
		}
		int itemId = event.getItemId();
		if (itemId <= 0 && event.getWidget() != null)
		{
			itemId = event.getWidget().getItemId();
		}
		supplies.onOtherClick(option, itemId);
	}

	private void readSupplies()
	{
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (supplies == null || bosses == null)
		{
			return;
		}
		Item[] items = inventory == null ? new Item[0] : inventory.getItems();
		for (SupplyUse.Used used : supplies.onTick(items, client.getTickCount()))
		{
			bosses.onSupply(used, System.currentTimeMillis());
		}
	}

	private void readSlayerTask()
	{
		if (slayer == null || panel == null || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		if (slayer.onTask(client.getVarpValue(VarPlayerID.SLAYER_TARGET), client.getVarbitValue(VarbitID.SLAYER_TARGET_BOSSID),
			client.getVarpValue(VarPlayerID.SLAYER_COUNT), System.currentTimeMillis()) || slayerDirty)
		{
			slayerDirty = false;
			int left = slayer.getLeft();
			double hours = slayer.hoursLeft();
			PlannerPanel p = panel;
			SwingUtilities.invokeLater(() -> p.setSlayerTask(left, hours));
		}
	}

	@Subscribe
	public void onServerNpcLoot(ServerNpcLoot event)
	{
		if (bosses == null)
		{
			return;
		}
		NPCComposition npc = event.getComposition();
		bosses.onNpcLoot(npc == null ? null : npc.getName(), value(event.getItems()), client.getTickCount());
		bossesDirty = true;
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		for (Object[] chest : CHESTS)
		{
			if ((int) chest[0] == event.getGroupId())
			{
				clientThread.invokeLater(() -> readChest((String) chest[1], (int) chest[2]));
				return;
			}
		}
	}

	static boolean readsType(ChatMessageType type)
	{
		return type == ChatMessageType.GAMEMESSAGE || type == ChatMessageType.SPAM
			|| type == ChatMessageType.FRIENDSCHATNOTIFICATION;
	}

	private void readChest(String name, int inventoryId)
	{
		ItemContainer container = client.getItemContainer(inventoryId);
		if (bosses == null || container == null)
		{
			return;
		}
		long total = 0;
		for (Item item : container.getItems())
		{
			if (item.getId() > 0 && item.getQuantity() > 0)
			{
				total += (long) itemManager.getItemPrice(item.getId()) * item.getQuantity();
			}
		}
		bosses.onChestLoot(name, total, client.getTickCount());
		bossesDirty = true;
	}

	private long value(Collection<ItemStack> items)
	{
		long total = 0;
		for (ItemStack item : items)
		{
			if (item.getId() > 0 && item.getQuantity() > 0)
			{
				total += (long) itemManager.getItemPrice(item.getId()) * item.getQuantity();
			}
		}
		return total;
	}

	private void setBossGoal(String boss, Integer goal)
	{
		clientThread.invokeLater(() ->
		{
			if (bosses == null)
			{
				return;
			}
			bosses.setGoal(boss, goal);
			if (goal == null)
			{
				configManager.unsetRSProfileConfiguration(XpPlannerConfig.GROUP, "bossGoal." + slug(boss));
			}
			else
			{
				configManager.setRSProfileConfiguration(XpPlannerConfig.GROUP, "bossGoal." + slug(boss), goal);
			}
			bossesDirty = true;
		});
	}

	private void savePlan(Skill skill, SavedPlans.Plan plan)
	{
		clientThread.invokeLater(() -> savedPlans.save(skill, plan));
	}

	private void loadPlans()
	{
		if (panel == null)
		{
			return;
		}
		Map<Skill, SavedPlans.Plan> plans = savedPlans.load();
		PlannerPanel p = panel;
		SwingUtilities.invokeLater(() -> p.setPlans(plans));
	}

	private final class AccountSettings implements SavedPlans.Settings
	{
		@Override
		public String get(String key)
		{
			return configManager.getRSProfileConfiguration(XpPlannerConfig.GROUP, key);
		}

		@Override
		public void set(String key, String value)
		{
			if (value != null)
			{
				configManager.setRSProfileConfiguration(XpPlannerConfig.GROUP, key, value);
			}
			else if (get(key) != null)
			{
				configManager.unsetRSProfileConfiguration(XpPlannerConfig.GROUP, key);
			}
		}
	}

	static String slug(String boss)
	{
		return boss.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
	}

	@Override
	public Double loadBest(String boss)
	{
		String v = configManager.getRSProfileConfiguration(XpPlannerConfig.GROUP, "bossBest." + slug(boss));
		try
		{
			return v == null ? null : Double.valueOf(v);
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}

	@Override
	public Integer loadGoal(String boss)
	{
		String v = configManager.getRSProfileConfiguration(XpPlannerConfig.GROUP, "bossGoal." + slug(boss));
		try
		{
			return v == null ? null : Integer.valueOf(v);
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}

	@Override
	public void saveBest(String boss, double seconds)
	{
		configManager.setRSProfileConfiguration(XpPlannerConfig.GROUP, "bossBest." + slug(boss), seconds);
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
		if ((event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING
			|| event.getGameState() == GameState.CONNECTION_LOST) && bosses != null)
		{
			bosses.resetTicks();
			supplies.reset();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (xpRates != null)
		{
			xpRates.onXp(event.getSkill(), event.getXp(), System.currentTimeMillis());
		}
		dirty = true;
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		readSupplies();
		readSlayerTask();
		if (dirty)
		{
			dirty = false;
			pushStats();
		}
		if (bossesDirty && panel != null && bosses != null)
		{
			bossesDirty = false;
			BossSession.Snapshot snapshot = bosses.snapshot();
			PlannerPanel p = panel;
			SwingUtilities.invokeLater(() -> p.setBosses(snapshot));
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!XpPlannerConfig.GROUP.equals(event.getGroup()) || panel == null)
		{
			return;
		}
		if ("discordWebhook".equals(event.getKey()))
		{
			String address = event.getNewValue();
			if (address != null && !address.trim().isEmpty() && !DiscordPosts.isAddress(address))
			{
				SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(panel, DiscordPosts.WRONG_ADDRESS,
					"XP Time & Cost Planner", JOptionPane.WARNING_MESSAGE));
			}
			return;
		}
		if (!("defaultTarget".equals(event.getKey()) || "showMembersMethods".equals(event.getKey())))
		{
			return;
		}
		boolean max = config.defaultTarget() == XpPlannerConfig.DefaultTarget.MAX_XP;
		boolean members = config.showMembersMethods();
		PlannerPanel p = panel;
		SwingUtilities.invokeLater(() -> p.setOptions(max, members));
	}

	private void pushStats()
	{
		if (panel == null || client.getGameState().getState() < GameState.LOGIN_SCREEN.getState())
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
		Map<Skill, Double> rates = xpRates == null ? null : xpRates.rates();
		PlannerPanel p = panel;
		SwingUtilities.invokeLater(() ->
		{
			p.setRates(rates);
			p.setData(snapshot, id -> prices.getOrDefault(id, 0L));
		});
	}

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
