package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.Collections;
import java.util.EnumSet;
import net.runelite.api.WorldType;
import org.junit.Test;

public class DiscordRulesTest
{
	private static final long NOW = 1_790_000_000_000L;
	private final DiscordRules rules = new DiscordRules();

	@Test
	public void nothingIsPostedInTheWildernessOnPvpWorldsAndShortlyAfter()
	{
		assertFalse(DiscordRules.isPvp(false, EnumSet.of(WorldType.MEMBERS)));
		assertTrue(DiscordRules.isPvp(true, EnumSet.of(WorldType.MEMBERS)));
		for (WorldType type : new WorldType[]{WorldType.PVP, WorldType.DEADMAN, WorldType.BOUNTY, WorldType.PVP_ARENA,
			WorldType.LAST_MAN_STANDING})
		{
			assertTrue(type.name(), DiscordRules.isPvp(false, Collections.singleton(type)));
		}
		assertTrue(rules.allows(false));
		assertFalse(rules.allows(true));
		rules.onTick(true);
		for (int i = 1; i < DiscordRules.QUIET_TICKS; i++)
		{
			rules.onTick(false);
		}
		assertFalse(rules.allows(false));
		rules.onTick(false);
		assertTrue(rules.allows(false));
	}

	@Test
	public void lootKeysAndWildernessXpAreLeftOut()
	{
		rules.onLoot("Barrows");
		assertTrue(rules.allows(false));
		rules.onLoot("Loot Chest");
		assertFalse(rules.allows(false));
		rules.onTick(false);
		assertFalse(rules.allows(false));

		DiscordRules session = new DiscordRules();
		session.onXp(1_000, NOW);
		session.onXp(1_500, NOW + 600);
		session.onTick(true);
		session.onXp(78_500, NOW + 1_200);
		for (int i = 0; i < DiscordRules.QUIET_TICKS; i++)
		{
			session.onTick(false);
		}
		session.onXp(78_700, NOW + 120_000);
		ActivityEvent played = session.endSession(NOW + 600_000);
		assertEquals(10, played.getAmount());
		assertEquals(700, played.getWorth());
		assertNull(session.endSession(NOW + 900_000));
	}
}
