package com.osrsxptable.planner;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import lombok.Value;
import net.runelite.api.gameval.ItemID;

public final class DeathWatch
{
	private static final int DYING_TICKS = 2;
	private static final int SETTLE_TICKS = 2;
	private static final int MAX_TICKS = 50;

	@Value
	public static class Loss
	{
		ActivityEvent.Kind kind;
		Map<Integer, Long> items;
		long coins;
	}

	private Map<Integer, Long> before;
	private boolean dangerous;
	private int graveBefore;
	private int diedAt;
	private int aliveAt;

	void reset()
	{
		before = null;
	}

	void died(Map<Integer, Long> carried, boolean dangerous, int graveTicks, int tick)
	{
		before = carried;
		this.dangerous = dangerous;
		graveBefore = graveTicks;
		diedAt = tick;
		aliveAt = -1;
	}

	Loss onTick(boolean alive, Supplier<Map<Integer, Long>> carried, int graveTicks, int tick)
	{
		if (before == null || tick - diedAt < DYING_TICKS)
		{
			return null;
		}
		if (tick - diedAt > MAX_TICKS)
		{
			before = null;
			return null;
		}
		if (aliveAt < 0)
		{
			aliveAt = alive ? tick : -1;
			return null;
		}
		if (tick - aliveAt < SETTLE_TICKS)
		{
			return null;
		}
		Map<Integer, Long> lost = new HashMap<>(ItemFlow.minus(before, carried.get()));
		lost.values().removeIf(amount -> amount < 0);
		before = null;
		if (lost.isEmpty())
		{
			return null;
		}
		return dangerous && graveTicks <= graveBefore
			? new Loss(ActivityEvent.Kind.DEATH, lost, -lost.getOrDefault(ItemID.COINS, 0L))
			: new Loss(ActivityEvent.Kind.LEFT, lost, 0);
	}
}
