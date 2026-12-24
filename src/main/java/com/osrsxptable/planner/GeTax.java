package com.osrsxptable.planner;

import com.google.common.collect.ImmutableSet;
import java.util.Set;
import net.runelite.api.gameval.ItemID;

public final class GeTax
{
	static final long CAP = 5_000_000L;
	static final int PERCENT = 2;

	private static final Set<Integer> EXEMPT = ImmutableSet.of(
		ItemID.OSRS_BOND,
		ItemID._4DOSE1ENERGY, ItemID._3DOSE1ENERGY, ItemID._2DOSE1ENERGY, ItemID._1DOSE1ENERGY,

		ItemID.BRONZE_ARROW, ItemID.BRONZE_DART, ItemID.IRON_ARROW, ItemID.IRON_DART, ItemID.MINDRUNE,
		ItemID.STEEL_ARROW, ItemID.STEEL_DART,

		ItemID.BASS, ItemID.BREAD, ItemID.CAKE, ItemID.COOKED_CHICKEN, ItemID.COOKED_MEAT, ItemID.HERRING,
		ItemID.LOBSTER, ItemID.MACKEREL, ItemID.MEAT_PIE, ItemID.PIKE, ItemID.SALMON, ItemID.SHRIMP, ItemID.TUNA,

		ItemID.POH_TABLET_ARDOUGNETELEPORT, ItemID.POH_TABLET_CAMELOTTELEPORT, ItemID.POH_TABLET_FORTISTELEPORT,
		ItemID.POH_TABLET_FALADORTELEPORT, ItemID.NECKLACE_OF_MINIGAMES_8, ItemID.POH_TABLET_KOURENDTELEPORT,
		ItemID.POH_TABLET_LUMBRIDGETELEPORT, ItemID.RING_OF_DUELING_8, ItemID.POH_TABLET_TELEPORTTOHOUSE,
		ItemID.POH_TABLET_VARROCKTELEPORT,

		ItemID.CHISEL, ItemID.GARDENING_TROWEL, ItemID.GLASSBLOWINGPIPE, ItemID.HAMMER, ItemID.NEEDLE,
		ItemID.PESTLE_AND_MORTAR, ItemID.RAKE, ItemID.POH_SAW, ItemID.SECATEURS, ItemID.DIBBER, ItemID.SHEARS,
		ItemID.SPADE, ItemID.WATERING_CAN_0
	);

	private GeTax()
	{
	}

	static long afterTax(int itemId, long sold, long received)
	{
		if (sold <= 0 || EXEMPT.contains(itemId))
		{
			return received;
		}
		return received - Math.min(received / sold * PERCENT / 100, CAP) * sold;
	}
}
