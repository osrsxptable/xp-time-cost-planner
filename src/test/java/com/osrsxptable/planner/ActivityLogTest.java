package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class ActivityLogTest
{
	private static final long NOW = 1_790_000_000_000L;
	private static final int WHIP = ItemID.ABYSSAL_WHIP;

	private static ActivityEvent event(ActivityEvent.Kind kind, long at, long amount, long coins, long worth, String name)
	{
		return ActivityEvent.of(at, kind, WHIP, amount, coins, worth, name, "Abyssal whip", worth);
	}

	private static GeOffers.Offer offer(GrandExchangeOfferState state, int done, long gp)
	{
		return new GeOffers.Offer(2, state, WHIP, 10, 1_000, done, gp);
	}

	private static ActivityLog reloaded(ActivityLog log)
	{
		ActivityLog next = new ActivityLog();
		next.load(log.save(), id -> "Abyssal whip");
		return next;
	}

	@Test
	public void lootCountsOnlyWhenSoldAndBuysOnlyWhenPaid()
	{
		ActivityLog log = new ActivityLog();
		log.add(event(ActivityEvent.Kind.LOOT, NOW, 1, 0, 1_500_000, "Abyssal demon"));
		assertEquals(0, log.view().getGpIn());
		log.add(event(ActivityEvent.Kind.GE_SELL, NOW, 1, 1_470_000, 0, ""));
		log.add(event(ActivityEvent.Kind.GE_BUY, NOW, 2, -200_000, 0, ""));
		log.add(event(ActivityEvent.Kind.HIGH_ALCH, NOW, 1, 72_000, 0, ""));
		log.add(event(ActivityEvent.Kind.HIGH_ALCH, NOW, 1, 72_000, 0, ""));
		assertEquals(1_614_000, log.view().getGpIn());
		assertEquals(200_000, log.view().getGpOut());
		assertEquals(1_414_000, log.view().getNet());
		assertEquals(4, log.view().getEvents().size());
		assertEquals(2, log.view().getEvents().get(0).getAmount());
		assertEquals(144_000, log.view().getEvents().get(0).getCoins());
		assertEquals(0, reloaded(log).view().getGpIn());
	}

	@Test
	public void anOfferSentAgainAtLoginIsRecordedOnce()
	{
		ActivityLog log = new ActivityLog();
		assertFalse(log.finishes(offer(GrandExchangeOfferState.SELLING, 0, 0)));
		assertFalse(log.finishes(offer(GrandExchangeOfferState.SELLING, 4, 4_000)));
		ActivityLog second = reloaded(log);
		assertTrue(second.finishes(offer(GrandExchangeOfferState.SOLD, 10, 10_000)));
		assertFalse(second.finishes(offer(GrandExchangeOfferState.SOLD, 10, 10_000)));
		assertFalse(reloaded(second).finishes(offer(GrandExchangeOfferState.SOLD, 10, 10_000)));
	}

	@Test
	public void anOfferNeverSeenOpenIsNotRecorded()
	{
		ActivityLog log = new ActivityLog();
		assertFalse(log.finishes(offer(GrandExchangeOfferState.BOUGHT, 10, 10_000)));
		log.finishes(offer(GrandExchangeOfferState.SELLING, 0, 0));
		assertFalse(log.finishes(offer(GrandExchangeOfferState.BOUGHT, 10, 10_000)));
	}

	@Test
	public void aCancelledOfferCountsOnlyWhatWasTraded()
	{
		ActivityLog log = new ActivityLog();
		log.finishes(offer(GrandExchangeOfferState.BUYING, 0, 0));
		assertFalse(log.finishes(offer(GrandExchangeOfferState.CANCELLED_BUY, 0, 0)));
		log.finishes(offer(GrandExchangeOfferState.BUYING, 3, 2_700));
		assertTrue(log.finishes(offer(GrandExchangeOfferState.CANCELLED_BUY, 3, 2_700)));
	}

	@Test
	public void taxIsRoundedDownPerItemCappedAndSkippedForExemptItems()
	{
		assertEquals(4_900, GeTax.afterTax(ItemID.DEATHRUNE, 100, 4_900));
		assertEquals(9_801, GeTax.afterTax(ItemID.DEATHRUNE, 99, 9_999));
		assertEquals(2_990_000_000L, GeTax.afterTax(ItemID.TWISTED_BOW, 2, 3_000_000_000L));
		assertEquals(14_000_000, GeTax.afterTax(ItemID.OSRS_BOND, 1, 14_000_000));
	}

	@Test
	public void theSavedTextStaysWithinItsLimits()
	{
		ActivityLog log = new ActivityLog();
		for (int i = 0; i < 5_000; i++)
		{
			log.add(event(ActivityEvent.Kind.LOOT, NOW + i, Integer.MAX_VALUE, 0, Long.MAX_VALUE / 10_000,
				"A very long name; with, separators and more than forty characters " + i));
			log.add(event(ActivityEvent.Kind.GE_SELL, NOW + i, i, 1, 0, ""));
		}
		assertEquals(ActivityLog.MAX_EVENTS, log.view().getEvents().size());
		assertTrue(log.save().length() <= ActivityLog.MAX_CHARS);
		assertEquals(5_000, log.view().getGpIn());
		ActivityLog next = reloaded(log);
		assertFalse(next.view().getEvents().isEmpty());
		assertEquals(log.view().getEvents().get(0).getAmount(), next.view().getEvents().get(0).getAmount());
		assertEquals(log.view().getEvents().get(1).getName(), next.view().getEvents().get(1).getName());
	}

	@Test
	public void eachAccountKeepsItsOwnEventsAndTotals()
	{
		Map<String, String> store = new HashMap<>();
		SavedActivity saved = new SavedActivity(new SavedActivity.Settings()
		{
			@Override
			public String get(String account)
			{
				return store.get(account);
			}

			@Override
			public void set(String account, String text)
			{
				store.put(account, text);
			}
		}, id -> "Abyssal whip");
		saved.open("first");
		saved.getLog().finishes(offer(GrandExchangeOfferState.SELLING, 0, 0));
		saved.getLog().add(event(ActivityEvent.Kind.GE_SELL, NOW, 1, 1_470_000, 0, ""));
		saved.getLog().played(NOW);
		saved.getLog().played(NOW + 5_000);
		saved.open("second");
		assertTrue(saved.getLog().view().getEvents().isEmpty());
		assertEquals(0, saved.getLog().view().getGpIn());
		assertFalse(saved.getLog().finishes(offer(GrandExchangeOfferState.SOLD, 10, 10_000)));
		saved.open("first");
		saved.getLog().played(NOW + 200_000);
		ActivityLog.View view = saved.getLog().view();
		assertEquals(1, view.getEvents().size());
		assertEquals(1_470_000, view.getGpIn());
		assertEquals(5_000, view.getPlayedMillis());
		assertTrue(saved.getLog().finishes(offer(GrandExchangeOfferState.SOLD, 10, 10_000)));
	}
}
