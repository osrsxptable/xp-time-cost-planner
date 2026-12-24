package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import com.google.common.collect.ImmutableMap;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class DeathWatchTest
{
	private static final Map<Integer, Long> BEFORE = ImmutableMap.of(ItemID.ABYSSAL_WHIP, 1L, ItemID.COINS, 104_000L);
	private static final Map<Integer, Long> KEPT = ImmutableMap.of(ItemID.ABYSSAL_WHIP, 1L);

	private static DeathWatch.Loss die(Map<Integer, Long> after, boolean dangerous, int graveBefore, int graveAfter)
	{
		DeathWatch deaths = new DeathWatch();
		deaths.died(BEFORE, dangerous, graveBefore, 100);
		assertNull(deaths.onTick(false, () -> BEFORE, graveBefore, 103));
		assertNull(deaths.onTick(true, () -> BEFORE, graveBefore, 105));
		DeathWatch.Loss loss = deaths.onTick(true, () -> after, graveAfter, 107);
		assertNull(deaths.onTick(true, () -> KEPT, graveAfter, 108));
		return loss;
	}

	private static DeathWatch.Loss loss(ActivityEvent.Kind kind, long coins)
	{
		return new DeathWatch.Loss(kind, ImmutableMap.of(ItemID.COINS, 104_000L), coins);
	}

	@Test
	public void coinsAreLostOnlyInDangerousPlacesWithoutAGravestone()
	{
		DeathWatch.Loss left = loss(ActivityEvent.Kind.LEFT, 0);
		DeathWatch.Loss lost = loss(ActivityEvent.Kind.DEATH, -104_000);
		assertEquals(left, die(KEPT, false, 0, 0));
		assertEquals(left, die(KEPT, false, 0, 1_500));
		assertEquals(left, die(KEPT, true, 0, 1_500));
		assertEquals(lost, die(KEPT, true, 0, 0));
		assertEquals(lost, die(KEPT, true, 400, 393));
		assertNull(die(BEFORE, true, 0, 0));
	}
}
