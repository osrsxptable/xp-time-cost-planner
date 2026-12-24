package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.google.common.collect.ImmutableMap;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class ItemFlowTest
{
	private static final int COINS = ItemID.COINS;
	private static final int SHARK = ItemID.SHARK;
	private static final int WHIP = ItemID.ABYSSAL_WHIP;

	private final ItemFlow flow = new ItemFlow();

	private static Map<Integer, Long> held(int item, long amount, int other, long otherAmount)
	{
		return ImmutableMap.of(item, amount, other, otherAmount);
	}

	private static List<ItemFlow.Move> one(ActivityEvent.Kind kind, int item, long amount, long coins)
	{
		return Collections.singletonList(new ItemFlow.Move(kind, item, amount, coins));
	}

	@Test
	public void shopBuysAndSellsFollowTheCoins()
	{
		flow.onTick(held(COINS, 1_000, SHARK, 5), 100);
		flow.setShop(true, 101);
		assertEquals(one(ActivityEvent.Kind.SHOP_BUY, SHARK, 2, -300), flow.onTick(held(COINS, 700, SHARK, 7), 101));
		assertEquals(one(ActivityEvent.Kind.SHOP_SELL, SHARK, 3, 210), flow.onTick(held(COINS, 910, SHARK, 4), 102));
		assertTrue(flow.onTick(held(COINS, 910, SHARK, 3), 103).isEmpty());
		flow.setShop(false, 104);
		flow.onTick(held(COINS, 910, SHARK, 3), 104);
		assertTrue(flow.onTick(held(COINS, 1_910, SHARK, 2), 110).isEmpty());
	}

	@Test
	public void anAlchCountsItsCoinsOnce()
	{
		flow.onTick(held(COINS, 1_000, WHIP, 2), 100);
		flow.clickedAlch(WHIP, true, 100);
		flow.lootedCoins(500, 101);
		assertEquals(one(ActivityEvent.Kind.HIGH_ALCH, WHIP, 1, 72_000), flow.onTick(held(COINS, 73_000, WHIP, 1), 101));
		assertTrue(flow.onTick(held(COINS, 73_000, WHIP, 1), 102).isEmpty());
	}

	@Test
	public void coinsPickedUpNeedTheClickAndThePileAndDroppedOnesAreNotIncome()
	{
		flow.onTick(held(COINS, 1_000, SHARK, 5), 100);
		flow.pileShrank(COINS, 250, 110);
		assertTrue(flow.onTick(held(COINS, 1_250, SHARK, 5), 110).isEmpty());
		flow.clickedTake(COINS, 112);
		flow.clickedTake(SHARK, 113);
		flow.pileShrank(COINS, 250, 115);
		flow.pileShrank(SHARK, 1, 115);
		assertEquals(Arrays.asList(new ItemFlow.Move(ActivityEvent.Kind.PICKUP, COINS, 250, 250),
			new ItemFlow.Move(ActivityEvent.Kind.TAKE, SHARK, 1, 0)), flow.onTick(held(COINS, 1_500, SHARK, 6), 115));
		flow.clickedDrop(COINS, 120);
		flow.pileGrew(COINS, 1_000, 121);
		assertEquals(one(ActivityEvent.Kind.DROP, COINS, 1_000, 0), flow.onTick(held(COINS, 500, SHARK, 6), 121));
		flow.clickedTake(COINS, 125);
		flow.pileShrank(COINS, 1_100, 126);
		assertEquals(one(ActivityEvent.Kind.PICKUP, COINS, 100, 100), flow.onTick(held(COINS, 1_600, SHARK, 6), 126));
	}

	@Test
	public void coinsDroppedLongAgoDoNotHideLaterIncome()
	{
		flow.onTick(held(COINS, 1_000, SHARK, 5), 100);
		flow.clickedDrop(COINS, 100);
		flow.pileGrew(COINS, 900, 101);
		assertEquals(one(ActivityEvent.Kind.DROP, COINS, 900, 0), flow.onTick(held(COINS, 100, SHARK, 5), 101));
		flow.lootedCoins(500, 401);
		assertTrue(flow.onTick(held(COINS, 600, SHARK, 5), 401).isEmpty());
		flow.lootedCoins(500, 402);
		assertEquals(one(ActivityEvent.Kind.PICKUP, COINS, 500, 500), flow.onTick(held(COINS, 1_100, SHARK, 5), 402));
	}
}
