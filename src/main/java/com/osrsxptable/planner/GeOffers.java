package com.osrsxptable.planner;

import lombok.Value;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;

public final class GeOffers
{
	static final int SLOTS = 8;

	@Value
	public static class Offer
	{
		int slot;
		GrandExchangeOfferState state;
		int item;
		int total;
		long price;
		int done;
		long gp;

		static Offer of(int slot, GrandExchangeOffer offer)
		{
			return new Offer(slot, offer.getState(), offer.getItemId(), offer.getTotalQuantity(), offer.getPrice(),
				offer.getQuantitySold(), offer.getSpent());
		}

		boolean isBuy()
		{
			return state == GrandExchangeOfferState.BUYING || state == GrandExchangeOfferState.BOUGHT
				|| state == GrandExchangeOfferState.CANCELLED_BUY;
		}

		boolean isOpen()
		{
			return state == GrandExchangeOfferState.BUYING || state == GrandExchangeOfferState.SELLING;
		}

		private String key()
		{
			return (isBuy() ? "b." : "s.") + Integer.toString(item, 36) + "." + Integer.toString(total, 36) + "."
				+ Long.toString(price, 36);
		}
	}

	private final String[] open = new String[SLOTS];

	public boolean finishes(Offer offer)
	{
		int slot = offer.getSlot();
		if (slot < 0 || slot >= SLOTS)
		{
			return false;
		}
		String seen = open[slot];
		open[slot] = offer.isOpen() ? offer.key() : null;
		return !offer.isOpen() && offer.getState() != GrandExchangeOfferState.EMPTY && offer.getDone() > 0
			&& offer.key().equals(seen);
	}

	String save()
	{
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < SLOTS; i++)
		{
			out.append(i == 0 ? "" : ",").append(open[i] == null ? "" : open[i]);
		}
		return out.toString();
	}

	void load(String text)
	{
		String[] parts = text.split(",", -1);
		for (int i = 0; i < SLOTS; i++)
		{
			open[i] = i < parts.length && !parts[i].isEmpty() ? parts[i] : null;
		}
	}
}
