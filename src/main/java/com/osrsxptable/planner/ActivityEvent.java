package com.osrsxptable.planner;

import java.util.function.IntFunction;
import lombok.Value;

@Value
public class ActivityEvent
{
	private static final int MAX_NAME = 40;

	enum Group
	{
		TRADE("Grand Exchange", true),
		LOOT("Loot", true),
		ALCH("Alchemy", true),
		SHOP("Shops", true),
		COINS("Coins picked up", true),
		DEATH("Deaths", true),
		GROUND("Dropped and picked up", false),
		LEVEL("Level-ups", false),
		SESSION("Play sessions", false);

		final boolean listed;
		private final String label;

		Group(String label, boolean listed)
		{
			this.label = label;
			this.listed = listed;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	enum Kind
	{
		GE_BUY('b', "Bought on GE", Group.TRADE, false),
		GE_SELL('s', "Sold on GE", Group.TRADE, false),
		LOOT('l', "Loot", Group.LOOT, true),
		HIGH_ALCH('h', "High alchemy", Group.ALCH, true),
		LOW_ALCH('a', "Low alchemy", Group.ALCH, true),
		SHOP_BUY('p', "Bought in shop", Group.SHOP, true),
		SHOP_SELL('q', "Sold to shop", Group.SHOP, true),
		PICKUP('u', "Picked up", Group.COINS, true),
		DEATH('x', "Lost on death", Group.DEATH, false),
		LEFT('g', "Left on death", Group.DEATH, false),
		DROP('d', "Dropped", Group.GROUND, true),
		TAKE('k', "Picked up", Group.GROUND, true),
		LEVEL('v', "Level up", Group.LEVEL, false),
		SESSION('t', "Play session", Group.SESSION, false);

		final char code;
		final String label;
		final Group group;
		final boolean merges;

		Kind(char code, String label, Group group, boolean merges)
		{
			this.code = code;
			this.label = label;
			this.group = group;
			this.merges = merges;
		}
	}

	long minute;
	Kind kind;
	int item;
	long amount;
	long coins;
	long worth;
	String name;
	String itemName;
	long bestWorth;

	static ActivityEvent of(long now, Kind kind, int item, long amount, long coins, long worth, String name,
		String itemName, long bestWorth)
	{
		return new ActivityEvent(now / 60_000L, kind, item, amount, coins, worth, clean(name), itemName, bestWorth);
	}

	boolean mergesWith(ActivityEvent older)
	{
		return kind.merges && kind == older.kind && name.equals(older.name) && (kind == Kind.LOOT || item == older.item);
	}

	ActivityEvent plus(ActivityEvent older)
	{
		boolean newBest = bestWorth > older.bestWorth;
		return new ActivityEvent(minute, kind, newBest ? item : older.item, amount + older.amount, coins + older.coins,
			worth + older.worth, name, newBest ? itemName : older.itemName, Math.max(bestWorth, older.bestWorth));
	}

	String save()
	{
		return kind.code + String.join(",", Long.toString(minute, 36), Integer.toString(item, 36),
			Long.toString(amount, 36), Long.toString(coins, 36), Long.toString(worth, 36), name);
	}

	static ActivityEvent load(String text, IntFunction<String> itemNames)
	{
		String[] parts = text.split(",", -1);
		if (parts.length != 6 || parts[0].isEmpty())
		{
			return null;
		}
		for (Kind kind : Kind.values())
		{
			if (kind.code == parts[0].charAt(0))
			{
				try
				{
					int item = Integer.parseInt(parts[1], 36);
					return new ActivityEvent(Long.parseLong(parts[0].substring(1), 36), kind, item,
						Long.parseLong(parts[2], 36), Long.parseLong(parts[3], 36), Long.parseLong(parts[4], 36),
						parts[5], itemNames.apply(item), 0);
				}
				catch (NumberFormatException e)
				{
					return null;
				}
			}
		}
		return null;
	}

	private static String clean(String name)
	{
		String text = name.replaceAll("[;,\\s]+", " ").trim();
		return text.length() > MAX_NAME ? text.substring(0, MAX_NAME) : text;
	}
}
