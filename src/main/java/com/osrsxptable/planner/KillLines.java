package com.osrsxptable.planner;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;

public final class KillLines
{
	static final int TIME_FIGHT = 1;
	static final int TIME_RAID = 2;
	static final int TIME_RAID_TIMER = 3;

	private static final String TIME = "([0-9]{1,3}(?::[0-9]{2}){1,2}(?:\\.[0-9]{1,2})?)";
	private static final String PB_TAIL = "(\\s*\\(new personal best\\))?(?:\\.?\\s*Personal best:\\s*" + TIME + ")?";

	private static final Pattern MARKUP = Pattern.compile("<[^<>]*>|@[a-zA-Z0-9_]+@");
	private static final Pattern COUNT_FOR = Pattern.compile(
		"^Your completion count for (?:the )?(.+?) is:?\\s*([0-9,]{1,13})\\.?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern COUNT = Pattern.compile(
		"^Your (?:subdued |completed )?(.+?) (?:(kill|completion|success|harvest|lap|total ticket) )?count is:?\\s*([0-9,]{1,13})\\.?$",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern RAID_TIMER = Pattern.compile(
		"(?:(?<!total )completion time:|The Fractured Archive: Total completion time:)\\s*" + TIME + PB_TAIL,
		Pattern.CASE_INSENSITIVE);
	private static final Pattern RAID = Pattern.compile(
		"^Congratulations - your raid is complete!.*?Duration:\\s*" + TIME + PB_TAIL, Pattern.CASE_INSENSITIVE);
	private static final Pattern FIGHT = Pattern.compile(
		"(?<!lap )(?<!wave )(?:(?:Fight |Challenge |Corrupted challenge )?duration:|Subdued in)\\s*" + TIME + PB_TAIL,
		Pattern.CASE_INSENSITIVE);
	private static final Pattern ROOM = Pattern.compile("^(?:Challenge complete:|Wave ')", Pattern.CASE_INSENSITIVE);

	private KillLines()
	{
	}

	@Value
	public static class KillCount
	{
		String boss;
		int count;
	}

	@Value
	public static class KillTime
	{
		double seconds;
		Double previousBest;
		boolean newBest;
		int rank;
	}

	static String clean(String message)
	{
		if (message == null || message.length() > 512)
		{
			return "";
		}
		String s = MARKUP.matcher(message.replace("<br>", " ")).replaceAll("");
		return s.replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
	}

	public static KillCount parseCount(String message)
	{
		String text = clean(message);
		if (!text.regionMatches(true, 0, "Your ", 0, 5))
		{
			return null;
		}
		Matcher m = COUNT_FOR.matcher(text);
		if (m.matches())
		{
			return count(m.group(1), m.group(2));
		}
		m = COUNT.matcher(text);
		if (!m.matches())
		{
			return null;
		}
		String kind = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
		if (kind.equals("lap") || kind.equals("harvest") || kind.equals("total ticket"))
		{
			return null;
		}
		return count(m.group(1), m.group(3));
	}

	private static KillCount count(String name, String digits)
	{
		String boss = name.trim();
		if (boss.toLowerCase(Locale.ROOT).startsWith("the "))
		{
			boss = boss.substring(4).trim();
		}
		if (boss.isEmpty())
		{
			return null;
		}
		try
		{
			return new KillCount(boss, Integer.parseInt(digits.replace(",", "")));
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}

	public static KillTime parseTime(String message)
	{
		String text = clean(message);
		if (text.isEmpty())
		{
			return null;
		}
		Matcher m = RAID_TIMER.matcher(text);
		if (m.find())
		{
			return time(m, TIME_RAID_TIMER);
		}
		if (ROOM.matcher(text).find())
		{
			return null;
		}
		m = RAID.matcher(text);
		if (m.find())
		{
			return time(m, TIME_RAID);
		}
		m = FIGHT.matcher(text);
		if (m.find())
		{
			return time(m, TIME_FIGHT);
		}
		return null;
	}

	private static KillTime time(Matcher m, int rank)
	{
		Double seconds = seconds(m.group(1));
		if (seconds == null || seconds <= 0)
		{
			return null;
		}
		boolean newBest = m.group(2) != null;
		return new KillTime(seconds, seconds(m.group(3)), newBest, rank);
	}

	static Double seconds(String time)
	{
		if (time == null)
		{
			return null;
		}
		try
		{
			String[] frac = time.split("\\.", 2);
			double total = 0;
			for (String part : frac[0].split(":"))
			{
				total = total * 60 + Integer.parseInt(part);
			}
			if (frac.length == 2)
			{
				total += Integer.parseInt(frac[1]) / Math.pow(10, frac[1].length());
			}
			return Math.round(total * 100) / 100.0;
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}
}
