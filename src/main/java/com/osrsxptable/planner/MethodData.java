package com.osrsxptable.planner;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * Loads the bundled training methods (methods.json) keyed by skill.
 */
public final class MethodData
{
	private static final Type TYPE = new TypeToken<Map<Skill, List<TrainingMethod>>>()
	{
	}.getType();

	private MethodData()
	{
	}

	public static Map<Skill, List<TrainingMethod>> load(Gson gson) throws IOException
	{
		try (InputStream in = MethodData.class.getResourceAsStream("methods.json"))
		{
			if (in == null)
			{
				throw new IOException("methods.json missing");
			}
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				Map<Skill, List<TrainingMethod>> parsed = gson.fromJson(reader, TYPE);
				return new EnumMap<>(parsed);
			}
		}
	}

	/** Every item id used by any method, so prices can be read in one pass. */
	public static Set<Integer> itemIds(Map<Skill, List<TrainingMethod>> methods)
	{
		Set<Integer> ids = new HashSet<>();
		for (List<TrainingMethod> list : methods.values())
		{
			for (TrainingMethod m : list)
			{
				m.getInputs().forEach(i -> ids.add(i.getId()));
				m.getOutputs().forEach(i -> ids.add(i.getId()));
			}
		}
		return ids;
	}
}
