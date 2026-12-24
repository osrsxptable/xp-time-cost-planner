package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Value;
import net.runelite.api.gameval.ItemID;

public final class ItemFlow
{
	static final int SEVERAL = -1;
	private static final int DROP_TICKS = 10;
	private static final int TAKE_TICKS = 50;
	private static final int ALCH_TICKS = 10;
	private static final int OWN_COINS_TICKS = 300;

	@Value
	public static class Move
	{
		ActivityEvent.Kind kind;
		int item;
		long amount;
		long coins;
	}

	private GroundMoves drops;
	private GroundMoves takes;
	private Map<Integer, Long> last;
	private long droppedCoins;
	private int droppedTick;
	private boolean shopOpen;
	private int shopTick;
	private int alchItem;
	private int alchTick;
	private ActivityEvent.Kind alch;

	public ItemFlow()
	{
		reset();
	}

	void reset()
	{
		drops = new GroundMoves(DROP_TICKS);
		takes = new GroundMoves(TAKE_TICKS);
		last = null;
		droppedCoins = 0;
		shopOpen = false;
		shopTick = -ALCH_TICKS;
		alch = null;
	}

	void clickedDrop(int item, int tick)
	{
		drops.clicked(item, tick);
	}

	void clickedTake(int item, int tick)
	{
		takes.clicked(item, tick);
	}

	void clickedAlch(int item, boolean high, int tick)
	{
		alchItem = item;
		alchTick = tick;
		alch = high ? ActivityEvent.Kind.HIGH_ALCH : ActivityEvent.Kind.LOW_ALCH;
	}

	void setShop(boolean open, int tick)
	{
		shopOpen = open;
		shopTick = tick;
	}

	void pileGrew(int item, long amount, int tick)
	{
		drops.onGround(item, amount, tick);
	}

	void pileShrank(int item, long amount, int tick)
	{
		takes.onGround(item, amount, tick);
	}

	void lootedCoins(long amount, int tick)
	{
		takes.expect(ItemID.COINS, amount, tick);
	}

	List<Move> onTick(Map<Integer, Long> inventory, int tick)
	{
		List<Move> moves = new ArrayList<>();
		Map<Integer, Long> change = last == null ? new HashMap<>() : minus(inventory, last);
		last = inventory;
		long coins = change.getOrDefault(ItemID.COINS, 0L);
		if (shopOpen || tick - shopTick <= 1)
		{
			Move trade = trade(change, coins);
			if (trade != null)
			{
				moves.add(trade);
				change.clear();
			}
		}
		else if (alch != null && coins > 0 && tick - alchTick <= ALCH_TICKS && change.getOrDefault(alchItem, 0L) == -1)
		{
			moves.add(new Move(alch, alchItem, 1, coins));
			change.remove(alchItem);
			change.remove(ItemID.COINS);
		}
		change.forEach((item, amount) -> (amount > 0 ? takes : drops).inInventory(item, Math.abs(amount), tick));
		Map<Integer, Long> took = takes.onTick(tick);
		Map<Integer, Long> dropped = drops.onTick(tick);
		long taken = took.getOrDefault(ItemID.COINS, 0L);
		if (tick - droppedTick > OWN_COINS_TICKS)
		{
			droppedCoins = 0;
		}
		long own = Math.min(taken, droppedCoins);
		droppedCoins += dropped.getOrDefault(ItemID.COINS, 0L) - own;
		droppedTick = dropped.containsKey(ItemID.COINS) ? tick : droppedTick;
		if (taken > own)
		{
			moves.add(new Move(ActivityEvent.Kind.PICKUP, ItemID.COINS, taken - own, taken - own));
		}
		took.remove(ItemID.COINS);
		took.forEach((item, amount) -> moves.add(new Move(ActivityEvent.Kind.TAKE, item, amount, 0)));
		dropped.forEach((item, amount) -> moves.add(new Move(ActivityEvent.Kind.DROP, item, amount, 0)));
		return moves;
	}

	private static Move trade(Map<Integer, Long> change, long coins)
	{
		int item = 0;
		long amount = 0;
		for (Map.Entry<Integer, Long> e : change.entrySet())
		{
			if (e.getKey() != ItemID.COINS && coins != 0 && e.getValue() > 0 == coins < 0)
			{
				item = item == 0 ? e.getKey() : SEVERAL;
				amount += Math.abs(e.getValue());
			}
		}
		return item == 0 ? null : new Move(coins < 0 ? ActivityEvent.Kind.SHOP_BUY : ActivityEvent.Kind.SHOP_SELL, item,
			amount, coins);
	}

	static Map<Integer, Long> minus(Map<Integer, Long> now, Map<Integer, Long> before)
	{
		Map<Integer, Long> change = new HashMap<>(now);
		before.forEach((item, amount) -> change.merge(item, -amount, Long::sum));
		change.values().removeIf(amount -> amount == 0);
		return change;
	}
}
