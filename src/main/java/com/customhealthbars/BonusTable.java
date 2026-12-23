package com.customhealthbars;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Each monster's bonus XP step k by NPC id, from the OSRS Wiki's monster data (CC BY-NC-SA 3.0), bundled as
 * {@code xp_bonus.txt} ("id k" lines, built by the private {@code docs/data/make_bonus_table.py}). An id missing from it
 * is learnt from the player's own hits instead.
 */
final class BonusTable
{
	static final String RESOURCE = "/com/customhealthbars/xp_bonus.txt";

	private BonusTable()
	{
	}

	/** Reads "id k" lines; comments (#) and anything it cannot read are skipped. */
	static Map<Integer, Integer> parse(String text)
	{
		final Map<Integer, Integer> table = new HashMap<>();
		if (text == null)
		{
			return table;
		}
		for (String line : text.split("\n"))
		{
			final String trimmed = line.trim();
			if (trimmed.isEmpty() || trimmed.startsWith("#"))
			{
				continue;
			}
			final String[] parts = trimmed.split("\\s+");
			if (parts.length != 2)
			{
				continue;
			}
			try
			{
				final int k = Integer.parseInt(parts[1]);
				if (k >= 0)
				{
					table.put(Integer.parseInt(parts[0]), k);
				}
			}
			catch (NumberFormatException e)
			{
				// a damaged line is skipped; that id is learnt instead
			}
		}
		return table;
	}

	/** The bundled table, or an empty one if it cannot be read. */
	static Map<Integer, Integer> load()
	{
		try (InputStream in = BonusTable.class.getResourceAsStream(RESOURCE))
		{
			if (in == null)
			{
				return Collections.emptyMap();
			}
			final StringBuilder text = new StringBuilder();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
			{
				String line;
				while ((line = reader.readLine()) != null)
				{
					text.append(line).append('\n');
				}
			}
			return parse(text.toString());
		}
		catch (IOException e)
		{
			return Collections.emptyMap();
		}
	}
}
