package com.customhealthbars;

import com.google.gson.Gson;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.client.util.ImageUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The one engine's switch and theme cache (spec-java-v1 C.1, C.4): read once at startUp from the dev setting, the
 * injected Gson, every theme loaded once a session (a refused one too, with its one reason, logged once at WARN).
 */
final class Engine
{
	private static final Logger log = LoggerFactory.getLogger(Engine.class);
	private static final String ROOT = "/com/customhealthbars/engine/";

	/** Where a theme's files come from: the class resources (shipped) or a folder (the golden test). */
	interface Opener
	{
		InputStream open(String path) throws IOException;

		BufferedImage image(String path) throws IOException;
	}

	static final Opener RESOURCES = new Opener()
	{
		@Override
		public InputStream open(String path)
		{
			return Engine.class.getResourceAsStream(ROOT + path);
		}

		@Override
		public BufferedImage image(String path)
		{
			return ImageUtil.loadImageResource(Engine.class, ROOT + path);
		}
	};

	private static Gson gson;
	/** The Wide bars setting (spec 20.5): Repeat in lot D (lot E adds the setting). */
	static volatile boolean stretch;
	private static final Map<String, EngineTheme> THEMES = new HashMap<>();
	private static final Set<String> LOGGED = new HashSet<>();
	private static final Map<String, EngineTheme> AUTO = new HashMap<>();
	/** The WARN lines written (the tests' counter). */
	static int warns;

	private Engine()
	{
	}

	/** The client's Gson; a refusal from before is forgotten, so the theme is loaded (and said) again. */
	static synchronized void use(Gson g)
	{
		gson = g;
		THEMES.values().removeIf(t -> t.why != null);
		LOGGED.clear();
	}

	/** The shipped theme of an id, loaded once; null (logged once) when refused. */
	static synchronized EngineTheme theme(String id)
	{
		EngineTheme t = THEMES.get(id);
		if (t == null)
		{
			t = EngineTheme.load(id, RESOURCES, gson);
			THEMES.put(id, t);
		}
		if (t.why != null)
		{
			if (LOGGED.add(t.why))
			{
				warns++;
				log.warn("engine: {} (the bar draws as Game)", t.why);
			}
			return null;
		}
		return t;
	}

	/**
	 * A theme that threw while drawing (spec C.4): refused from now on (its bars draw as Game), the ONE WARN line with
	 * its id and the reason only.
	 */
	static synchronized void refuse(String id, RuntimeException e)
	{
		final EngineTheme t = THEMES.get(id);
		if (t == null || t.why == null)
		{
			final EngineTheme s = new EngineTheme();
			s.why = "theme " + id + ": draw: " + e;
			THEMES.put(id, s);
			theme(id);
		}
	}

	/**
	 * The derived monster theme of (theme, w, ih, Wide setting) (spec C.3), made once and checked to build a frame; it
	 * does not depend on the damage colour. At most 32 kept, then all dropped (as BarSkins).
	 */
	static synchronized EngineTheme auto(EngineTheme base, int w, int ih)
	{
		final String k = base.id + " " + w + " " + ih + " " + stretch;
		if (!AUTO.containsKey(k))
		{
			if (AUTO.size() >= 32)
			{
				AUTO.clear();
			}
			final EngineTheme t = EngineAuto.derive(base, w, ih, stretch);
			new EngineFrame(t, stretch);
			AUTO.put(k, t);
		}
		return AUTO.get(k);
	}

	/** Lot D3 M3: one boss bar's glow store (M2) for a width and Light: its samples (deflated: z), bytes held, last use. */
	static final class Store
	{
		final int d, light;
		byte[][] v;
		boolean z;
		long bytes, used;

		Store(int d, int light, int n)
		{
			this.d = d;
			this.light = light;
			v = new byte[n][];
		}
	}

	/** All stores together hold at most cap bytes, one store at most half (M3); the tests may lower it. */
	static long cap = 16 << 20, held;
	private static long clock;
	static final List<Store> STORES = new ArrayList<>();

	/** Counts b more bytes for s (0: a use), freeing the least recently used other stores first; false: s keeps nothing. */
	static synchronized boolean hold(Store s, long b)
	{
		s.used = ++clock;
		if (s.v == null || s.bytes + b > cap / 2)
		{
			return false;
		}
		while (held + b > cap)
		{
			Store o = null;
			for (Store x : STORES)
			{
				o = x != s && (o == null || x.used < o.used) ? x : o;
			}
			if (o == null)
			{
				return false;
			}
			free(o);
		}
		if (b > 0 && s.bytes == 0)
		{
			STORES.add(s);
		}
		s.bytes += b;
		held += b;
		return true;
	}

	/** Frees a store (a width, Light or theme change, or the least recently used one when the cap is reached). */
	static synchronized void free(Store s)
	{
		if (s != null && STORES.remove(s))
		{
			held -= s.bytes;
		}
		if (s != null)
		{
			s.bytes = 0;
			s.v = null;
		}
	}

	/** The engine theme of an old picture id ("dawn1" -> glass ...), or null. */
	static String themeOf(String picture)
	{
		return "dawn1".equals(picture) ? "glass" : "starry1".equals(picture) ? "starry" : "inferno1".equals(picture) ? "inferno" : null;
	}
}
