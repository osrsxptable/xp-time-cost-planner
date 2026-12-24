package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Item;
import org.junit.Test;

public class SupplyUseTest
{
	private static final int SHARK = 1;
	private static final int DOSE_4 = 2;
	private static final int DOSE_3 = 3;
	private static final int DOSE_1 = 4;
	private static final int VIAL = 5;
	private static final int PIE = 6;
	private static final int HALF_PIE = 7;
	private static final int PADDLEFISH = 8;
	private static final int SWEETS = 9;

	private static final Map<Integer, String> NAMES = new HashMap<>();
	private static final Map<Integer, Long> PRICES = new HashMap<>();

	private static void item(int id, String name, long price)
	{
		NAMES.put(id, name);
		PRICES.put(id, price);
	}

	static
	{
		item(SHARK, "Shark", 800);
		item(DOSE_4, "Prayer potion(4)", 10_000);
		item(DOSE_3, "Prayer potion(3)", 7_500);
		item(DOSE_1, "Prayer potion(1)", 2_600);
		item(VIAL, "Vial", 5);
		item(PIE, "Summer pie", 1_200);
		item(HALF_PIE, "Half a summer pie", 0);
		item(PADDLEFISH, "Paddlefish", 0);
		item(SWEETS, "Purple sweets", 900);
	}

	private final SupplyUse supplies = new SupplyUse(NAMES::get, id -> PRICES.getOrDefault(id, 0L));

	private static Item[] inventory(int... ids)
	{
		return Arrays.stream(ids).mapToObj(id -> new Item(id, 1)).toArray(Item[]::new);
	}

	private void uses(Item[] before, Item[] after, String name, long value)
	{
		supplies.onConsumeClick(0, before, 10);
		assertEquals(Collections.singletonList(new SupplyUse.Used(name, value)), supplies.onTick(after, 11));
		assertTrue(supplies.onTick(after, 12).isEmpty());
	}

	private void nothing(Item[] after)
	{
		List<SupplyUse.Used> used = supplies.onTick(after, 11);
		assertTrue(used.toString(), used.isEmpty());
	}

	@Test
	public void potionCostsOneDoseAndTheVialIsNoLoss()
	{
		uses(inventory(DOSE_4, DOSE_3), inventory(DOSE_3, DOSE_3), "Prayer potion", 2_500);
		uses(inventory(DOSE_1), inventory(VIAL), "Prayer potion", 2_600);
		uses(inventory(DOSE_1), inventory(-1), "Prayer potion", 2_600);
	}

	@Test
	public void foodCostsOneItemAndTheSecondBiteIsAlreadyPaid()
	{
		uses(inventory(SHARK, SHARK), inventory(-1, SHARK), "Shark", 800);
		uses(new Item[]{new Item(SWEETS, 50)}, new Item[]{new Item(SWEETS, 49)}, "Purple sweets", 900);
		uses(inventory(PIE), inventory(HALF_PIE), "Summer pie", 1_200);
		supplies.onConsumeClick(0, inventory(HALF_PIE), 10);
		nothing(inventory(-1));
	}

	@Test
	public void itemWithoutPriceIsNamedWithNoValue()
	{
		uses(inventory(PADDLEFISH), inventory(-1), "Paddlefish", 0);
	}

	@Test
	public void droppedBankedTradedOrSwappedItemsAreNotUsed()
	{
		nothing(inventory(-1));

		supplies.onConsumeClick(0, inventory(SHARK, VIAL), 10);
		nothing(inventory(VIAL, SHARK));

		supplies.onConsumeClick(0, inventory(SHARK, VIAL), 10);
		supplies.onOtherClick("Drop", SHARK);
		nothing(inventory(-1, VIAL));

		supplies.onConsumeClick(0, inventory(SHARK), 10);
		supplies.onOtherClick("Deposit inventory", -1);
		nothing(inventory(-1));

		supplies.onConsumeClick(0, inventory(SHARK, SHARK, SHARK), 10);
		nothing(inventory(-1, -1, -1));

		supplies.onConsumeClick(0, inventory(DOSE_4), 10);
		nothing(inventory(-1));

		supplies.onOtherClick("Drop", SHARK);
		supplies.onConsumeClick(0, inventory(SHARK, SHARK), 10);
		nothing(inventory(SHARK, -1));
		assertEquals(1, supplies.onTick(inventory(-1, -1), 12).size());

		supplies.onConsumeClick(0, inventory(SHARK), 10);
		assertTrue(supplies.onTick(inventory(-1), 20).isEmpty());
	}
}
