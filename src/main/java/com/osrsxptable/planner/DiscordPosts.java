package com.osrsxptable.planner;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.regex.Pattern;
import lombok.Value;
import net.runelite.client.util.QuantityFormatter;

public final class DiscordPosts
{
	static final int MAX_WAITING = 30;
	static final int MAX_LINES = 15;
	static final int MAX_CHARS = 1_800;
	static final long GAP_MS = 60_000L;
	static final String WRONG_ADDRESS = "This is not a Discord webhook address, so nothing is sent."
		+ " It has to look like https://discord.com/api/webhooks/123/abc";
	private static final Pattern ADDRESS = Pattern.compile(
		"https://(?:discord|discordapp|ptb\\.discord|canary\\.discord)\\.com/api/webhooks/[0-9]+/[A-Za-z0-9_-]+");

	interface Transport
	{
		void post(String address, String text, Reply reply);
	}

	interface Reply
	{
		void done(int code, long waitMillis);
	}

	@Value
	private static class Waiting
	{
		String who;
		ActivityEvent event;
	}

	private final XpPlannerConfig config;
	private final Transport transport;
	private final Runnable onRefused;
	private List<Waiting> waiting = new ArrayList<>();
	private int more;
	private long nextAt;
	private boolean sending;
	private String refused = "";

	DiscordPosts(XpPlannerConfig config, Transport transport, Runnable onRefused)
	{
		this.config = config;
		this.transport = transport;
		this.onRefused = onRefused;
	}

	static boolean isAddress(String address)
	{
		return address != null && ADDRESS.matcher(address.trim()).matches();
	}

	synchronized void add(ActivityEvent event, String character)
	{
		if (!wanted(event, address()))
		{
			return;
		}
		String who = config.discordCharacterName() && character != null ? character : "";
		for (int i = 0; i < waiting.size(); i++)
		{
			Waiting older = waiting.get(i);
			if (older.who.equals(who) && event.mergesWith(older.event))
			{
				waiting.set(i, new Waiting(who, event.plus(older.event)));
				return;
			}
		}
		waiting.add(new Waiting(who, event));
		trim();
	}

	synchronized void clear()
	{
		waiting.clear();
		more = 0;
	}

	synchronized Future<?> send(long now)
	{
		String address = address();
		waiting.removeIf(w -> !wanted(w.event, address));
		if (waiting.isEmpty())
		{
			more = 0;
		}
		if (sending || waiting.isEmpty() || now < nextAt)
		{
			return CompletableFuture.completedFuture(null);
		}
		List<Waiting> sent = waiting;
		int left = more;
		String text = text(sent, left, config.discordCharacterName());
		waiting = new ArrayList<>();
		more = 0;
		sending = true;
		nextAt = now + GAP_MS;
		CompletableFuture<Void> finished = new CompletableFuture<>();
		transport.post(address, text, (code, waitMillis) ->
		{
			answered(address, sent, left, code, now + Math.max(GAP_MS, waitMillis));
			finished.complete(null);
		});
		return finished;
	}

	private void answered(String address, List<Waiting> sent, int left, int code, long next)
	{
		boolean gone = code == 401 || code == 403 || code == 404;
		synchronized (this)
		{
			sending = false;
			if (code == 429)
			{
				nextAt = next;
				sent.addAll(waiting);
				waiting = sent;
				more += left;
				trim();
			}
			if (gone)
			{
				refused = address;
			}
		}
		if (gone)
		{
			onRefused.run();
		}
	}

	private void trim()
	{
		while (waiting.size() > MAX_WAITING)
		{
			waiting.remove(waiting.size() - 1);
			more++;
		}
	}

	private String address()
	{
		String address = config.discordWebhook();
		return address == null ? "" : address.trim();
	}

	private boolean wanted(ActivityEvent event, String address)
	{
		return isAddress(address) && !refused.equals(address) && isOn(event.getKind().group)
			&& (!hasGp(event) || Math.max(Math.abs(event.getCoins()), event.getWorth()) >= config.discordMinimumGp());
	}

	private static boolean hasGp(ActivityEvent event)
	{
		return event.getKind() != ActivityEvent.Kind.LEVEL && event.getKind() != ActivityEvent.Kind.SESSION;
	}

	private boolean isOn(ActivityEvent.Group group)
	{
		switch (group)
		{
			case TRADE:
				return config.discordGrandExchange();
			case LOOT:
				return config.discordLoot();
			case ALCH:
				return config.discordAlchemy();
			case SHOP:
				return config.discordShops();
			case COINS:
			case GROUND:
				return config.discordGround();
			case DEATH:
				return config.discordDeaths();
			case LEVEL:
				return config.discordLevels();
			case SESSION:
				return config.discordSessions();
			default:
				return false;
		}
	}

	private static String text(List<Waiting> events, int left, boolean names)
	{
		StringBuilder text = new StringBuilder();
		String who = "";
		int lines = 0;
		for (Waiting w : events)
		{
			String line = line(w.event);
			if (names && !w.who.equals(who))
			{
				line = (w.who.isEmpty() ? "" : "**" + w.who + "**") + "\n" + line;
			}
			if (lines == MAX_LINES || text.length() + line.length() + 1 > MAX_CHARS)
			{
				break;
			}
			text.append(line).append('\n');
			who = w.who;
			lines++;
		}
		int rest = events.size() - lines + left;
		return rest > 0 ? text + "and " + rest + " more" : text.toString().trim();
	}

	static String line(ActivityEvent e)
	{
		String label = e.getKind().label;
		String item = (e.getAmount() == 1 ? "" : QuantityFormatter.formatNumber(e.getAmount()) + " x ") + e.getItemName();
		String worth = "worth " + gp(e.getWorth());
		switch (e.getKind())
		{
			case LOOT:
				return label + " from " + e.getName() + (e.getAmount() > 1 ? " x" + e.getAmount() : "") + ": " + worth
					+ ", best " + e.getItemName();
			case DEATH:
			case LEFT:
				return label + ": " + e.getItemName() + (e.getAmount() > 1 ? " and " + (e.getAmount() - 1) + " more" : "")
					+ ", " + worth;
			case LEVEL:
				return label + ": " + e.getName() + " " + e.getAmount();
			case SESSION:
				return label + ": " + BossPanel.formatSpan(e.getAmount() * 60_000L) + ", "
					+ QuantityFormatter.formatNumber(e.getWorth()) + " XP";
			default:
				return label + ": " + item + ", " + (e.getCoins() == 0 ? worth
					: (e.getCoins() > 0 ? "+" : "") + gp(e.getCoins()))
					+ (e.getKind() == ActivityEvent.Kind.GE_SELL ? " after tax" : "");
		}
	}

	private static String gp(long amount)
	{
		return QuantityFormatter.formatNumber(amount) + " gp";
	}
}
