package com.osrsxptable.planner;

public class SlayerPace
{
	private int target;
	private int boss;
	private int left;
	private long lastKillAt = -1;
	private long activeMillis;
	private int countedKills;

	public boolean onTask(int target, int boss, int left, long now)
	{
		if (target == this.target && boss == this.boss && left == this.left)
		{
			return false;
		}
		boolean sameTask = target > 0 && target == this.target && boss == this.boss && left > 0 && left < this.left;
		if (sameTask)
		{
			long gap = now - lastKillAt;
			if (lastKillAt >= 0 && gap > 0 && gap <= SessionRate.BREAK_MS)
			{
				activeMillis += gap;
				countedKills += this.left - left;
			}
			lastKillAt = now;
		}
		else
		{
			lastKillAt = -1;
			activeMillis = 0;
			countedKills = 0;
		}
		this.target = target;
		this.boss = boss;
		this.left = left;
		return true;
	}

	public int getLeft()
	{
		return target > 0 ? Math.max(0, left) : 0;
	}

	public double hoursLeft()
	{
		if (activeMillis < SessionRate.MIN_ACTIVE_MS || countedKills <= 0)
		{
			return Double.NaN;
		}
		return getLeft() * (double) activeMillis / countedKills / 3_600_000.0;
	}
}
