package com.osrsxptable.planner;

import java.util.Collections;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class TrainingMethod
{
	private String name;
	private int level;
	private boolean members;
	private Double xpPerAction;
	private double xpPerHour;
	private List<ItemAmount> inputs;
	private List<ItemAmount> outputs;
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
