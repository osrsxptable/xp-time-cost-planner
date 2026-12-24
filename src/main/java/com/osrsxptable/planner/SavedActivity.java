package com.osrsxptable.planner;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;
import lombok.Getter;

public final class SavedActivity
{
	public interface Settings
	{
		String get(String account);

		void set(String account, String text);
	}

	private final Settings settings;
	private final IntFunction<String> itemNames;
	private final Map<String, ActivityLog> logs = new HashMap<>();
	private String account;
	@Getter
	private ActivityLog log;

	public SavedActivity(Settings settings, IntFunction<String> itemNames)
	{
		this.settings = settings;
		this.itemNames = itemNames;
	}

	boolean isOpen(String account)
	{
		return account != null && account.equals(this.account);
	}

	void open(String account)
	{
		save();
		this.account = account;
		log = logs.get(account);
		if (log == null)
		{
			log = new ActivityLog();
			logs.put(account, log);
			String text = settings.get(account);
			if (text != null)
			{
				log.load(text, itemNames);
			}
		}
	}

	void save()
	{
		if (log != null)
		{
			settings.set(account, log.save());
		}
	}
}
