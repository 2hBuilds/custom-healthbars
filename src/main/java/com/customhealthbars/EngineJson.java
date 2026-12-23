package com.customhealthbars;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The theme.json tree reads (spec-java-v1 B.2): a compact key spec per object (the twin's defaults), the key-set
 * check and the ONE reason a theme is refused, in the form {@code theme <id>: <path>: <problem>}.
 */
final class EngineJson
{
	/** The first problem found: the loader stops on it. */
	static final class Refused extends RuntimeException
	{
		Refused(String why)
		{
			super(why, null, false, false);
		}
	}

	private final String id;

	EngineJson(String id)
	{
		this.id = id;
	}

	Refused no(String path, String problem)
	{
		return new Refused("theme " + id + ": " + path + ": " + problem);
	}

	static String at(String path, String key)
	{
		return path.isEmpty() ? key : path + "." + key;
	}

	/**
	 * The int keys of a spec "key" (required) | "key=default" | "key:a|b|c" (an enum or a bool, the first value the
	 * default; its index is the value), in order; a key of o that is neither in the spec nor in extra is refused.
	 */
	int[] read(JsonObject o, String path, String spec, String... extra)
	{
		final String[] keys = spec.isEmpty() ? new String[0] : spec.split(" ");
		final List<String> names = new ArrayList<>(Arrays.asList(extra));
		final int[] out = new int[keys.length];
		for (int k = 0; k < keys.length; k++)
		{
			final String[] kv = keys[k].split("[=:]");
			names.add(kv[0]);
			final JsonElement e = o.get(kv[0]);
			final String p = at(path, kv[0]);
			if (keys[k].contains(":"))
			{
				final List<String> vals = Arrays.asList(kv[1].split("\\|"));
				final String v = e == null ? vals.get(0) : e.isJsonPrimitive() ? e.getAsString() : e.toString();
				out[k] = vals.indexOf(v);
				if (out[k] < 0 || e != null && !e.isJsonPrimitive())
				{
					throw no(p, "must be one of " + String.join(", ", vals) + "; is \"" + v + "\"");
				}
			}
			else if (e == null && kv.length == 1)
			{
				throw no(p, "missing");
			}
			else
			{
				out[k] = e == null ? Integer.parseInt(kv[1]) : num(e, p);
			}
		}
		for (String k : o.keySet())
		{
			if (!names.contains(k))
			{
				throw no(at(path, k), "unknown key");
			}
		}
		return out;
	}

	JsonObject obj(JsonObject o, String key, String path, boolean req)
	{
		final JsonElement e = o.get(key);
		if (e == null && req)
		{
			throw no(at(path, key), "missing");
		}
		return e == null ? new JsonObject() : obj(e, at(path, key));
	}

	JsonObject obj(JsonElement e, String path)
	{
		if (!e.isJsonObject())
		{
			throw no(path, "must be one of object; is \"" + e + "\"");
		}
		return e.getAsJsonObject();
	}

	JsonArray list(JsonObject o, String key, String path, int most)
	{
		final JsonElement e = o.get(key);
		if (e != null && !e.isJsonArray())
		{
			throw no(at(path, key), "must be one of list; is \"" + e + "\"");
		}
		final JsonArray a = e == null ? new JsonArray() : e.getAsJsonArray();
		range(a.size(), at(path, key), 0, most);
		return a;
	}

	int num(JsonElement e, String path)
	{
		if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber() || e.getAsString().matches(".*[.eE].*"))
		{
			throw no(path, "must be an integer");
		}
		return e.getAsInt();
	}

	int range(int v, String path, int lo, int hi)
	{
		if (v < lo || v > hi)
		{
			throw no(path, "must be " + lo + ".." + hi + ", is " + v);
		}
		return v;
	}

	/** A required int list. */
	int[] req(JsonObject o, String key, String path, int min, int max)
	{
		if (!o.has(key))
		{
			throw no(at(path, key), "missing");
		}
		return ints(o, key, path, null, min, max);
	}

	/** An int list of min..max entries; absent: def. */
	int[] ints(JsonObject o, String key, String path, int[] def, int min, int max)
	{
		final JsonElement e = o.get(key);
		final String p = at(path, key);
		if (e == null)
		{
			return def;
		}
		if (!e.isJsonArray())
		{
			throw no(p, "must be an integer");
		}
		final JsonArray a = e.getAsJsonArray();
		range(a.size(), p, min, max);
		final int[] out = new int[a.size()];
		for (int k = 0; k < out.length; k++)
		{
			out[k] = num(a.get(k), p + "[" + k + "]");
		}
		return out;
	}

	/** A string; absent: def (null: missing). */
	String s(JsonObject o, String key, String path, String def)
	{
		final JsonElement e = o.get(key);
		if (e == null && def == null)
		{
			throw no(at(path, key), "missing");
		}
		if (e != null && (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()))
		{
			throw no(at(path, key), "must be one of string; is \"" + e + "\"");
		}
		return e == null ? def : e.getAsString();
	}

	/** A colour RRGGBB or RRGGBBAA (straight) as P4 premultiplied. */
	int[] col(JsonObject o, String key, String path, String def)
	{
		final String v = s(o, key, path, def);
		if (!v.matches("[0-9a-fA-F]{6}([0-9a-fA-F]{2})?"))
		{
			throw no(at(path, key), "must be a colour RRGGBB or RRGGBBAA, is \"" + v + "\"");
		}
		final int a = v.length() == 8 ? Integer.parseInt(v.substring(6), 16) : 255;
		final int[] p = new int[4];
		for (int k = 0; k < 3; k++)
		{
			p[k] = EngineMath.rdiv(Integer.parseInt(v.substring(2 * k, 2 * k + 2), 16) * a * 16, 255);
		}
		p[3] = a * 16;
		return p;
	}
}
