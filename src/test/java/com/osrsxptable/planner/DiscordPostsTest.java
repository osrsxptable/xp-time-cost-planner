package com.osrsxptable.planner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class DiscordPostsTest
{
	private static final long NOW = 1_790_000_000_000L;
	private static final long MINUTE = DiscordPosts.GAP_MS;
	private static final String ADDRESS = "https://discord.com/api/webhooks/123/abc";

	private static class Settings implements XpPlannerConfig
	{
		private String address = ADDRESS;
		private boolean on = true;
		private boolean name;
		private int minimum;

		@Override
		public String discordWebhook()
		{
			return address;
		}

		@Override
		public boolean discordLoot()
		{
			return on;
		}

		@Override
		public boolean discordGrandExchange()
		{
			return on;
		}

		@Override
		public boolean discordLevels()
		{
			return on;
		}

		@Override
		public boolean discordSessions()
		{
			return on;
		}

		@Override
		public boolean discordDeaths()
		{
			return on;
		}

		@Override
		public int discordMinimumGp()
		{
			return minimum;
		}

		@Override
		public boolean discordCharacterName()
		{
			return name;
		}
	}

	private final Settings settings = new Settings();
	private final List<String> texts = new ArrayList<>();
	private final List<DiscordPosts.Reply> replies = new ArrayList<>();
	private int refusals;
	private final DiscordPosts posts = posts(settings);

	private DiscordPosts posts(XpPlannerConfig config)
	{
		return new DiscordPosts(config, (address, text, reply) ->
		{
			texts.add(text);
			replies.add(reply);
		}, () -> refusals++);
	}

	private static ActivityEvent loot(String from, long worth)
	{
		return ActivityEvent.of(NOW, ActivityEvent.Kind.LOOT, ItemID.ABYSSAL_WHIP, 1, 0, worth, from, "Abyssal whip", worth);
	}

	private void answer(int code, long wait)
	{
		replies.get(replies.size() - 1).done(code, wait);
	}

	@Test
	public void onlyDiscordWebhookAddressesAreAccepted()
	{
		assertTrue(DiscordPosts.isAddress(ADDRESS));
		assertTrue(DiscordPosts.isAddress(" https://discordapp.com/api/webhooks/123/a-b_C "));
		assertTrue(DiscordPosts.isAddress("https://ptb.discord.com/api/webhooks/123/abc"));
		assertTrue(DiscordPosts.isAddress("https://canary.discord.com/api/webhooks/123/abc"));
		for (String wrong : new String[]{null, "", "http://discord.com/api/webhooks/123/abc",
			"https://discord.com/api/webhooks/", "https://discord.com/api/webhooks/123",
			"https://discord.com/api/users/123/abc", "https://discord.com.example.com/api/webhooks/123/abc",
			"https://notdiscord.com/api/webhooks/123/abc", "https://evil.discord.com/api/webhooks/123/abc",
			"https://discord.com@example.com/api/webhooks/123/abc", "https://discord.com:8443/api/webhooks/123/abc",
			"https://example.com/?u=https://discord.com/api/webhooks/123/abc",
			"https://discord.com/api/webhooks/123/abc/../../../x", "https://discord.com/api/webhooks/123/a b"})
		{
			assertFalse(String.valueOf(wrong), DiscordPosts.isAddress(wrong));
		}
	}

	@Test
	public void nothingIsSentUnlessSwitchedOn()
	{
		DiscordPosts untouched = posts(new XpPlannerConfig()
		{
		});
		untouched.add(loot("Abyssal demon", 1_500_000), "Tester");
		untouched.send(NOW);

		settings.on = false;
		posts.add(loot("Abyssal demon", 1_500_000), "Tester");
		settings.on = true;
		posts.send(NOW);
		settings.address = "https://example.com/api/webhooks/123/abc";
		posts.add(loot("Abyssal demon", 1_500_000), "Tester");
		posts.send(NOW);
		settings.address = ADDRESS;
		posts.add(loot("Abyssal demon", 1_500_000), "Tester");
		settings.address = "";
		posts.send(NOW);
		settings.address = ADDRESS;
		posts.send(NOW);
		assertTrue(texts.isEmpty());
	}

	@Test
	public void aMessageHoldsOnlyTheEventLines()
	{
		settings.minimum = 100_000;
		posts.add(loot("Abyssal demon", 1_500_000), "Tester");
		posts.add(loot("Abyssal demon", 1_600_000), "Tester");
		posts.add(loot("Goblin", 99_999), "Tester");
		posts.add(ActivityEvent.of(NOW, ActivityEvent.Kind.GE_BUY, ItemID.YEW_LOGS, 1_000, -250_000, 0, "", "Yew logs", 0), "Tester");
		posts.add(ActivityEvent.of(NOW, ActivityEvent.Kind.GE_SELL, ItemID.ABYSSAL_WHIP, 1, 1_470_000, 0, "", "Abyssal whip", 0), "Tester");
		posts.add(ActivityEvent.of(NOW, ActivityEvent.Kind.LEFT, ItemID.ABYSSAL_WHIP, 4, 0, 1_800_000, "", "Abyssal whip", 0), "Tester");
		posts.add(ActivityEvent.of(NOW, ActivityEvent.Kind.LEVEL, 0, 87, 0, 0, "Slayer", "", 0), "Tester");
		posts.add(ActivityEvent.of(NOW, ActivityEvent.Kind.SESSION, 0, 125, 0, 85_000, "", "", 0), "Tester");
		posts.send(NOW);
		assertEquals("Loot from Abyssal demon x2: worth 3,100,000 gp, best Abyssal whip\n"
			+ "Bought on GE: 1,000 x Yew logs, -250,000 gp\n"
			+ "Sold on GE: Abyssal whip, +1,470,000 gp after tax\n"
			+ "Left on death: Abyssal whip and 3 more, worth 1,800,000 gp\n"
			+ "Level up: Slayer 87\n"
			+ "Play session: 2 h 5 m, 85,000 XP", texts.get(0));
		assertEquals("{\"content\":\"Level up: Slayer 87\",\"allowed_mentions\":{\"parse\":[]}}",
			DiscordSender.body(new Gson(), "Level up: Slayer 87"));

		answer(204, 0);
		settings.name = true;
		posts.add(loot("Abyssal demon", 1_500_000), "Tester");
		posts.add(loot("Bloodveld", 1_500_000), "Tester");
		posts.send(NOW + MINUTE);
		assertEquals("**Tester**\nLoot from Abyssal demon: worth 1,500,000 gp, best Abyssal whip\n"
			+ "Loot from Bloodveld: worth 1,500,000 gp, best Abyssal whip", texts.get(1));

		answer(204, 0);
		posts.add(loot("Goblin", 100_000), "Tester");
		posts.add(loot("Goblin", 100_000), null);
		posts.send(NOW + 2 * MINUTE);
		assertEquals("**Tester**\nLoot from Goblin: worth 100,000 gp, best Abyssal whip\n\n"
			+ "Loot from Goblin: worth 100,000 gp, best Abyssal whip", texts.get(2));
	}

	@Test
	public void oneMessageAMinuteWithALimitedSize()
	{
		posts.add(loot("Goblin", 5), null);
		posts.send(NOW);
		answer(204, 0);
		for (int i = 0; i < 500; i++)
		{
			posts.add(loot("A monster with a name of forty letters " + (char) ('a' + i % 26) + i, 2_000_000_000L), null);
		}
		posts.send(NOW + MINUTE - 1);
		assertEquals(1, texts.size());
		posts.send(NOW + MINUTE);
		posts.send(NOW + 5 * MINUTE);
		assertEquals(2, texts.size());
		assertTrue(texts.get(1).length() <= 2_000);
		assertTrue(texts.get(1), texts.get(1).endsWith("more"));
		answer(204, 0);
		posts.send(NOW + 6 * MINUTE);
		assertEquals(2, texts.size());
	}

	@Test
	public void waitsWhenDiscordSaysSoAndDropsAfterOtherErrors()
	{
		posts.add(loot("Goblin", 5), null);
		posts.send(NOW);
		answer(429, DiscordSender.waitMillis("150.5"));
		posts.send(NOW + 150_499);
		assertEquals(1, texts.size());
		posts.send(NOW + 150_500);
		assertEquals(texts.get(0), texts.get(1));
		answer(500, 0);
		posts.send(NOW + 10 * MINUTE);
		assertEquals(2, texts.size());

		posts.add(loot("Goblin", 5), null);
		posts.send(NOW + 20 * MINUTE);
		answer(404, 0);
		posts.add(loot("Goblin", 5), null);
		posts.send(NOW + 30 * MINUTE);
		assertEquals(3, texts.size());
		assertEquals(1, refusals);
		settings.address = "https://discord.com/api/webhooks/123/new";
		posts.add(loot("Goblin", 5), null);
		posts.send(NOW + 40 * MINUTE);
		assertEquals(4, texts.size());
	}

	@Test
	public void anAddressChangedWhileSendingIsNotUsedUnchecked()
	{
		List<String> addresses = new ArrayList<>();
		int[] reads = {0};
		Settings changing = new Settings()
		{
			@Override
			public String discordWebhook()
			{
				return reads[0]++ < 2 ? ADDRESS : "https://example.com/other";
			}
		};
		DiscordPosts sender = new DiscordPosts(changing, (address, text, reply) -> addresses.add(address), () -> refusals++);
		sender.add(loot("Goblin", 5), null);
		sender.send(NOW);
		assertEquals(Collections.singletonList(ADDRESS), addresses);
	}
}
