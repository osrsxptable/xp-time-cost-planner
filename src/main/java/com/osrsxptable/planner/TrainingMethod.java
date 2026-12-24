package com.osrsxptable.planner;

import java.util.Collections;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One way to train a skill, as read from the bundled methods.json.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class TrainingMethod
{
	private String name;
	private int level;
	private boolean members;
	/** XP for one action, or null when the method has no clear single action (most combat). */
	private Double xpPerAction;
	private double xpPerHour;
	private List<ItemAmount> inputs;
	private List<ItemAmount> outputs;
	/** The method uses up ammunition, runes or charges that are not listed as inputs. */
	private boolean costNotListed;

	public List<ItemAmount> getInputs()
	{
		return inputs == null ? Collections.emptyList() : inputs;
	}

	public List<ItemAmount> getOutputs()
	{
		return outputs == null ? Collections.emptyList() : outputs;
	}

	public boolean hasItems()
	{
		return !getInputs().isEmpty() || !getOutputs().isEmpty();
	}

	@Override
	public String toString()
	{
		return name + " (" + level + ")";
	}

	@Getter
	@NoArgsConstructor
	@AllArgsConstructor
	public static class ItemAmount
	{
		private int id;
		private double qty;
	}
}
