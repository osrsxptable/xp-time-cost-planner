package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.TileItem;
import net.runelite.api.WorldType;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GrandExchangeOfferChanged;
import net.runelite.api.events.ItemDespawned;
import net.runelite.api.events.ItemQuantityChanged;
import net.runelite.api.events.ItemSpawned;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.util.Text;

public class ActivityTracker
{
	private static final String KEY = "activity";
	private static final int SETTLE_TICKS = 3;
	private static final int SAVE_TICKS = 100;
	private static final int SEND_SECONDS = 10;

	private final Client client;
	private final ClientThread clientThread;
	private final ItemManager itemManager;
	private final ConfigManager configManager;
	private final ScheduledExecutorService executor;
	private final DiscordPosts posts;
	private final DiscordRules rules = new DiscordRules();
	private final SavedActivity saved;
	private final ItemFlow flow = new ItemFlow();
	private final DeathWatch deaths = new DeathWatch();
	private final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
	private final List<GeOffers.Offer> offers = new ArrayList<>();
	private Consumer<ActivityLog.View> onChange;
	private int settle = SETTLE_TICKS;
	private boolean changed;
	private ScheduledFuture<?> sending;
	private String character;

	@Inject
	ActivityTracker(Client client, ClientThread clientThread, ItemManager itemManager, ConfigManager configManager,
		ScheduledExecutorService executor, XpPlannerConfig config, DiscordSender sender)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.itemManager = itemManager;
		this.configManager = configManager;
		this.executor = executor;
		posts = new DiscordPosts(config, sender, this::tellRefused);
		saved = new SavedActivity(new SavedActivity.Settings()
		{
			@Override
			public String get(String account)
			{
				return configManager.getConfiguration(XpPlannerConfig.GROUP, account, KEY);
			}

			@Override
			public void set(String account, String text)
			{
				configManager.setConfiguration(XpPlannerConfig.GROUP, account, KEY, text);
			}
		}, this::itemName);
	}

	void start(Consumer<ActivityLog.View> onChange)
	{
		this.onChange = onChange;
		sending = executor.scheduleWithFixedDelay(() -> posts.send(System.currentTimeMillis()), SEND_SECONDS, SEND_SECONDS,
			TimeUnit.SECONDS);
		clientThread.invokeLater(() ->
		{
			flow.reset();
			deaths.reset();
			changed = true;
			GrandExchangeOffer[] all = client.getGrandExchangeOffers();
			for (int slot = 0; client.getGameState() == GameState.LOGGED_IN && all != null && slot < all.length; slot++)
			{
				offers.add(GeOffers.Offer.of(slot, all[slot]));
			}
		});
	}

	void stop()
	{
		sending.cancel(false);
		posts.clear();
		rules.endSession(0);
		saved.save();
	}

	void clear()
	{
		clientThread.invokeLater(() ->
		{
			if (saved.getLog() != null)
			{
				saved.getLog().clear();
				saved.save();
				onChange.accept(saved.getLog().view());
			}
		});
	}

	@Subscribe
	public void onClientShutdown(ClientShutdown event)
	{
		endSession();
		event.waitFor(posts.send(System.currentTimeMillis()));
		stop();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN)
		{
			saved.save();
			endSession();
			offers.clear();
			levels.clear();
			settle = SETTLE_TICKS;
			if (saved.getLog() != null)
			{
				onChange.accept(saved.getLog().view());
			}
		}
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING || state == GameState.CONNECTION_LOST)
		{
			flow.reset();
			deaths.reset();
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		String account = configManager.getRSProfileKey();
		if (account == null)
		{
			return;
		}
		int tick = client.getTickCount();
		if (!saved.isOpen(account))
		{
			endSession();
			saved.open(account);
			flow.reset();
			deaths.reset();
			levels.clear();
			settle = SETTLE_TICKS;
			changed = true;
		}
		rules.onTick(isPvp());
		Player player = client.getLocalPlayer();
		character = player == null ? null : player.getName();
		readOffers();
		readItems(tick);
		readDeath(tick);
		if (settle > 0)
		{
			settle--;
		}
		else
		{
			readLevels();
			rules.onXp(client.getOverallExperience(), System.currentTimeMillis());
			changed |= saved.getLog().played(System.currentTimeMillis());
		}
		if (tick % SAVE_TICKS == 0)
		{
			saved.save();
		}
		if (changed)
		{
			changed = false;
			onChange.accept(saved.getLog().view());
		}
	}

	private void readOffers()
	{
		for (GeOffers.Offer offer : offers)
		{
			if (saved.getLog().finishes(offer))
			{
				record(offer.isBuy() ? ActivityEvent.Kind.GE_BUY : ActivityEvent.Kind.GE_SELL, offer.getItem(),
					offer.getDone(), offer.isBuy() ? -offer.getGp()
						: GeTax.afterTax(offer.getItem(), offer.getDone(), offer.getGp()), 0, "", 0);
			}
		}
		offers.clear();
	}

	private void readItems(int tick)
	{
		for (ItemFlow.Move move : flow.onTick(carried(InventoryID.INV), tick))
		{
			record(move.getKind(), move.getItem(), move.getAmount(), move.getCoins(),
				move.getCoins() == 0 ? price(move.getItem()) * move.getAmount() : 0, "", 0);
		}
	}

	private void readDeath(int tick)
	{
		DeathWatch.Loss loss = deaths.onTick(client.getBoostedSkillLevel(Skill.HITPOINTS) > 0,
			() -> carried(InventoryID.INV, InventoryID.WORN), client.getVarbitValue(VarbitID.GRAVESTONE_DURATION), tick);
		if (loss == null)
		{
			return;
		}
		Best best = new Best();
		loss.getItems().forEach(best::add);
		if (best.total > 0)
		{
			record(loss.getKind(), best.item, loss.getItems().size(), loss.getCoins(), best.total, "", 0);
		}
	}

	private void readLevels()
	{
		for (Skill skill : PlannerPanel.trainableSkills())
		{
			int level = client.getRealSkillLevel(skill);
			Integer before = levels.get(skill);
			if (before == null || level > before)
			{
				levels.put(skill, level);
			}
			if (before != null && level > before)
			{
				record(ActivityEvent.Kind.LEVEL, 0, level, 0, 0, skill.getName(), 0);
			}
		}
	}

	private void endSession()
	{
		ActivityEvent played = rules.endSession(System.currentTimeMillis());
		if (played != null)
		{
			posts.add(played, character);
		}
	}

	private void record(ActivityEvent.Kind kind, int item, long amount, long coins, long worth, String name, long best)
	{
		ActivityEvent event = ActivityEvent.of(System.currentTimeMillis(), kind, item, amount, coins, worth, name,
			itemName(item), best);
		if (kind.group.listed)
		{
			saved.getLog().add(event);
			changed = true;
		}
		if (rules.allows(isPvp()))
		{
			posts.add(event, character);
		}
	}

	private boolean isPvp()
	{
		return DiscordRules.isPvp(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) == 1, client.getWorldType());
	}

	private boolean isDangerous()
	{
		return client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) == 1 || WorldType.isPvpWorld(client.getWorldType());
	}

	private void tellRefused()
	{
		clientThread.invokeLater(() ->
		{
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "XP Time & Cost Planner: Discord does not accept your"
					+ " webhook address. Nothing more is sent until you change it.", null);
			}
		});
	}

	private void recordLoot(String source, Collection<ItemStack> items, int count)
	{
		if (source == null || !saved.isOpen(configManager.getRSProfileKey()))
		{
			return;
		}
		rules.onLoot(source);
		Best best = new Best();
		for (ItemStack item : items)
		{
			best.add(itemManager.canonicalize(item.getId()), item.getQuantity());
			if (item.getId() == ItemID.COINS)
			{
				flow.lootedCoins(item.getQuantity(), client.getTickCount());
			}
		}
		if (best.item > 0)
		{
			record(ActivityEvent.Kind.LOOT, best.item, Math.max(1, count), 0, best.total, Text.removeTags(source), best.worth);
		}
	}

	private final class Best
	{
		private int item;
		private long worth = -1;
		private long total;

		void add(int id, long amount)
		{
			long value = price(id) * amount;
			total += value;
			if (value > worth)
			{
				worth = value;
				item = id;
			}
		}
	}

	private long price(int item)
	{
		return item > 0 ? itemManager.getItemPrice(item) : 0;
	}

	private String itemName(int item)
	{
		if (item == ItemFlow.SEVERAL)
		{
			return "Several items";
		}
		return item > 0 ? itemManager.getItemComposition(item).getName() : "";
	}

	private Map<Integer, Long> carried(int... containers)
	{
		Map<Integer, Long> items = new HashMap<>();
		for (int id : containers)
		{
			ItemContainer container = client.getItemContainer(id);
			for (Item item : container == null ? new Item[0] : container.getItems())
			{
				if (item.getId() > 0 && item.getQuantity() > 0)
				{
					items.merge(itemManager.canonicalize(item.getId()), (long) item.getQuantity(), Long::sum);
				}
			}
		}
		return items;
	}

	@Subscribe
	public void onGrandExchangeOfferChanged(GrandExchangeOfferChanged event)
	{
		GrandExchangeOffer offer = event.getOffer();
		if (offer.getState() != GrandExchangeOfferState.EMPTY || client.getGameState() == GameState.LOGGED_IN)
		{
			offers.add(GeOffers.Offer.of(event.getSlot(), offer));
		}
	}

	@Subscribe
	public void onServerNpcLoot(ServerNpcLoot event)
	{
		NPCComposition npc = event.getComposition();
		recordLoot(npc == null ? null : npc.getName(), event.getItems(), 1);
	}

	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		if ("EVENT".equals(String.valueOf(event.getType())))
		{
			recordLoot(event.getName(), event.getItems(), event.getAmount());
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		if (event.getActor() == client.getLocalPlayer() && !client.getWorldType().contains(WorldType.LAST_MAN_STANDING))
		{
			deaths.died(carried(InventoryID.INV, InventoryID.WORN), isDangerous(),
				client.getVarbitValue(VarbitID.GRAVESTONE_DURATION), client.getTickCount());
		}
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		String option = event.getMenuOption();
		String target = String.valueOf(event.getMenuTarget());
		int tick = client.getTickCount();
		int item = event.getItemId();
		if (item <= 0 && event.getWidget() != null)
		{
			item = event.getWidget().getItemId();
		}
		boolean ground = event.getMenuAction().name().contains("GROUND_ITEM");
		if (ground && ("Take".equals(option) || target.contains("Telekinetic Grab")))
		{
			flow.clickedTake(itemManager.canonicalize(event.getId()), tick);
		}
		else if (item > 0 && "Drop".equals(option) && event.getParam1() == InterfaceID.Inventory.ITEMS)
		{
			flow.clickedDrop(itemManager.canonicalize(item), tick);
		}
		else if (item > 0 && option.startsWith("Cast") && target.contains("Level Alchemy"))
		{
			flow.clickedAlch(itemManager.canonicalize(item), target.contains("High Level"), tick);
		}
	}

	@Subscribe
	public void onItemSpawned(ItemSpawned event)
	{
		grew(event.getItem(), event.getItem().getQuantity());
	}

	@Subscribe
	public void onItemDespawned(ItemDespawned event)
	{
		flow.pileShrank(itemManager.canonicalize(event.getItem().getId()), event.getItem().getQuantity(), client.getTickCount());
	}

	@Subscribe
	public void onItemQuantityChanged(ItemQuantityChanged event)
	{
		int change = event.getNewQuantity() - event.getOldQuantity();
		if (change > 0)
		{
			grew(event.getItem(), change);
		}
		else
		{
			flow.pileShrank(itemManager.canonicalize(event.getItem().getId()), -change, client.getTickCount());
		}
	}

	private void grew(TileItem item, int amount)
	{
		if (item.getOwnership() == TileItem.OWNERSHIP_SELF)
		{
			flow.pileGrew(itemManager.canonicalize(item.getId()), amount, client.getTickCount());
		}
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() == InterfaceID.SHOPMAIN)
		{
			flow.setShop(true, client.getTickCount());
		}
	}

	@Subscribe
	public void onWidgetClosed(WidgetClosed event)
	{
		if (event.getGroupId() == InterfaceID.SHOPMAIN)
		{
			flow.setShop(false, client.getTickCount());
		}
	}
}
