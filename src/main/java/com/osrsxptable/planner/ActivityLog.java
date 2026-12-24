package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import lombok.Value;

public final class ActivityLog
{
	static final int MAX_EVENTS = 400;
	static final int MAX_CHARS = 16_000;
	static final int MERGE_MINUTES = 10;
	private static final long MAX_TICK_MS = 5_000L;
	private static final long MINUTE_MS = 60_000L;

	@Value
	public static class View
	{
		List<ActivityEvent> events;
		long gpIn;
		long gpOut;
		long playedMillis;

		long getNet()
		{
			return gpIn - gpOut;
		}
	}

	private final List<ActivityEvent> events = new ArrayList<>();
	private final GeOffers offers = new GeOffers();
	private long gpIn;
	private long gpOut;
	private long playedMillis;
	private long lastPlayedAt;

	synchronized void add(ActivityEvent event)
	{
		gpIn += Math.max(0, event.getCoins());
		gpOut -= Math.min(0, event.getCoins());
		ActivityEvent added = event;
		for (int i = 0; i < events.size() && events.get(i).getMinute() >= event.getMinute() - MERGE_MINUTES; i++)
		{
			if (event.mergesWith(events.get(i)))
			{
				added = event.plus(events.remove(i));
				break;
			}
		}
		events.add(0, added);
		if (events.size() > MAX_EVENTS)
		{
			events.remove(events.size() - 1);
		}
	}

	synchronized boolean finishes(GeOffers.Offer offer)
	{
		return offers.finishes(offer);
	}

	synchronized boolean played(long now)
	{
		long before = playedMillis;
		long gap = now - lastPlayedAt;
		if (gap > 0 && gap <= MAX_TICK_MS)
		{
			playedMillis += gap;
		}
		lastPlayedAt = now;
		return before / MINUTE_MS != playedMillis / MINUTE_MS;
	}

	synchronized void clear()
	{
		events.clear();
		gpIn = 0;
		gpOut = 0;
		playedMillis = 0;
	}

	synchronized View view()
	{
		return new View(new ArrayList<>(events), gpIn, gpOut, playedMillis);
	}

	synchronized String save()
	{
		StringBuilder out = new StringBuilder(offers.save());
		for (ActivityEvent event : events)
		{
			String text = event.save();
			if (out.length() + 1 + text.length() > MAX_CHARS)
			{
				break;
			}
			out.append(';').append(text);
		}
		return out.toString();
	}

	synchronized void load(String text, IntFunction<String> itemNames)
	{
		String[] parts = text.split(";");
		offers.load(parts[0]);
		for (int i = 1; i < parts.length && events.size() < MAX_EVENTS; i++)
		{
			ActivityEvent event = ActivityEvent.load(parts[i], itemNames);
			if (event != null)
			{
				events.add(event);
			}
		}
	}
}
