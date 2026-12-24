package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;
import net.runelite.api.Item;

public class SupplyUse
{
	static final int WAIT_TICKS = 2;

	private static final Pattern DOSES = Pattern.compile("^(.+?)( ?)\\(([1-9])\\)$");
	private static final Pattern LEFTOVER = Pattern.compile("^(?:[12]/[23] |Half an? |Slice of |Chocolate slice$).*",
		Pattern.CASE_INSENSITIVE);

	@Value
	public static class Used
	{
		String name;
		long value;
	}

	private static final class Pending
	{
		int itemId;
		int stack;
		String name;
		int doses = 1;
		int count;
		String nextName;
		int nextCount;
		int tick;
	}

	private final IntFunction<String> names;
	private final IntToLongFunction prices;
	private final Map<Integer, Pending> pending = new HashMap<>();

	public SupplyUse(IntFunction<String> names, IntToLongFunction prices)
	{
		this.names = names;
		this.prices = prices;
	}

	public void reset()
	{
		pending.clear();
	}

	public void onConsumeClick(int slot, Item[] inventory, int tick)
	{
		if (slot < 0 || slot >= inventory.length || inventory[slot].getId() <= 0)
		{
			return;
		}
		int itemId = inventory[slot].getId();
		String name = names.apply(itemId);
		if (name == null)
		{
			return;
		}
		Pending p = new Pending();
		p.itemId = itemId;
		p.stack = inventory[slot].getQuantity();
		p.name = name;
		p.count = count(inventory, itemId);
		p.tick = tick;
		Matcher m = DOSES.matcher(name);
		if (m.matches())
		{
			p.name = m.group(1);
			p.doses = Integer.parseInt(m.group(3));
			p.nextName = p.doses == 1 ? null : m.group(1) + m.group(2) + "(" + (p.doses - 1) + ")";
			p.nextCount = count(inventory, p.nextName);
		}
		pending.put(slot, p);
	}

	public void onOtherClick(String option, int itemId)
	{
		if (itemId > 0)
		{
			pending.values().removeIf(p -> p.itemId == itemId);
		}
		else if (option != null && option.startsWith("Deposit"))
		{
			pending.clear();
		}
	}

	public List<Used> onTick(Item[] inventory, int tick)
	{
		List<Used> used = new ArrayList<>();
		Iterator<Map.Entry<Integer, Pending>> it = pending.entrySet().iterator();
		while (it.hasNext())
		{
			Map.Entry<Integer, Pending> entry = it.next();
			Pending p = entry.getValue();
			int age = tick - p.tick;
			int left = count(inventory, p.itemId);
			if (age >= 0 && age < WAIT_TICKS && holds(inventory, entry.getKey(), p))
			{
				p.count = left;
				continue;
			}
			int lost = p.count - left;
			if (age >= 0 && age <= WAIT_TICKS && lost == 1 && !holds(inventory, entry.getKey(), p)
				&& (p.nextName == null || count(inventory, p.nextName) > p.nextCount)
				&& !LEFTOVER.matcher(p.name).matches())
			{
				long price = prices.applyAsLong(p.itemId);
				used.add(new Used(p.name, price <= 0 ? 0 : Math.max(1, Math.round(price / (double) p.doses))));
			}
			if (lost != 0 || age < 0 || age >= WAIT_TICKS)
			{
				it.remove();
			}
		}
		return used;
	}

	private static boolean holds(Item[] inventory, int slot, Pending p)
	{
		return slot < inventory.length && inventory[slot].getId() == p.itemId && inventory[slot].getQuantity() >= p.stack;
	}

	private static int count(Item[] inventory, int itemId)
	{
		int total = 0;
		for (Item item : inventory)
		{
			total += item.getId() == itemId ? item.getQuantity() : 0;
		}
		return total;
	}

	private int count(Item[] inventory, String name)
	{
		int total = 0;
		for (Item item : inventory)
		{
			total += name != null && item.getId() > 0 && name.equals(names.apply(item.getId())) ? item.getQuantity() : 0;
		}
		return total;
	}
}
