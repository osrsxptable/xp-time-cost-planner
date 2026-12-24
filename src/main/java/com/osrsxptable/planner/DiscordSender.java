package com.osrsxptable.planner;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

@Slf4j
public class DiscordSender implements DiscordPosts.Transport
{
	private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

	private final OkHttpClient okHttpClient;
	private final Gson gson;

	@Inject
	DiscordSender(OkHttpClient okHttpClient, Gson gson)
	{
		this.okHttpClient = okHttpClient.newBuilder().followRedirects(false).build();
		this.gson = gson;
	}

	@Override
	public void post(String address, String text, DiscordPosts.Reply reply)
	{
		Request request = new Request.Builder()
			.url(address)
			.post(RequestBody.create(JSON, body(gson, text)))
			.build();
		okHttpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Discord could not be reached");
				reply.done(0, 0);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				int code = response.code();
				long wait = waitMillis(response.header("Retry-After"));
				response.close();
				log.debug("Discord answered {}", code);
				reply.done(code, wait);
			}
		});
	}

	static String body(Gson gson, String text)
	{
		JsonObject mentions = new JsonObject();
		mentions.add("parse", new JsonArray());
		JsonObject body = new JsonObject();
		body.addProperty("content", text);
		body.add("allowed_mentions", mentions);
		return gson.toJson(body);
	}

	static long waitMillis(String seconds)
	{
		try
		{
			return seconds == null ? 0 : (long) Math.ceil(Double.parseDouble(seconds) * 1_000);
		}
		catch (NumberFormatException e)
		{
			return 0;
		}
	}
}
