package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class GroundMoves
{
	private static final int MATCH_TICKS = 1;

	private static final class Change
	{
		private final int item;
		private final int tick;
		private long amount;

		Change(int item, long amount, int tick)
		{
			this.item = item;
			this.amount = amount;
			this.tick = tick;
		}
	}

	private final int clickTicks;
	private final Map<Integer, Integer> clicks = new HashMap<>();
	private final List<Change> inventory = new ArrayList<>();
	private final List<Change> ground = new ArrayList<>();

	GroundMoves(int clickTicks)
	{
		this.clickTicks = clickTicks;
	}

	void clicked(int item, int tick)
	{
		clicks.put(item, tick);
	}

	void onGround(int item, long amount, int tick)
	{
		Integer clicked = clicks.get(item);
		if (clicked != null && tick - clicked <= clickTicks)
		{
			expect(item, amount, tick);
		}
	}

	void expect(int item, long amount, int tick)
	{
		ground.add(new Change(item, amount, tick));
	}

	void inInventory(int item, long amount, int tick)
	{
		inventory.add(new Change(item, amount, tick));
	}

	Map<Integer, Long> onTick(int tick)
	{
		Map<Integer, Long> moved = new HashMap<>();
		for (Change held : inventory)
		{
			for (Change pile : ground)
			{
				long both = pile.item == held.item ? Math.min(pile.amount, held.amount) : 0;
				if (both > 0)
				{
					pile.amount -= both;
					held.amount -= both;
					moved.merge(held.item, both, Long::sum);
				}
			}
		}
		inventory.removeIf(c -> c.amount <= 0 || tick - c.tick >= MATCH_TICKS);
		ground.removeIf(c -> c.amount <= 0 || tick - c.tick >= MATCH_TICKS);
		return moved;
	}
}
