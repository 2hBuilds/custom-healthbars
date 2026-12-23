package com.customhealthbars;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The skins built so far, each once per (theme by value, chip colour, game bar width and height, size). Looked up
 * without a boxed key: the overlay keeps each monster's skin on its {@link BarSpot} and asks here only when one of the
 * five changed. Bounded: when {@link #MOST} skins are held, building one more forgets them all first.
 */
final class BarSkins
{
	private static final Logger log = LoggerFactory.getLogger(BarSkins.class);
	private static final int MOST = 48;

	private final List<BarSkin> built = new ArrayList<>();
	/** The (picture, reason) pairs a picture was not drawn for on monsters already logged, and how many lines. */
	private final Set<String> loggedWhy = new HashSet<>();
	int whyLogs;

	BarSkin get(BarTheme theme, int chipRgb, int width, int height, BarSize size)
	{
		for (int i = 0; i < built.size(); i++)
		{
			final BarSkin skin = built.get(i);
			if (skin.isFor(theme, chipRgb, width, height, size))
			{
				return skin;
			}
		}
		if (built.size() >= MOST)
		{
			built.clear();
		}
		final long start = System.nanoTime();
		final BarSkin skin = BarSkin.build(theme, chipRgb, width, height, size, true);
		built.add(skin);
		log.debug("bar skin: {} {} w{} in {} us", theme.name, size, width, (System.nanoTime() - start) / 1000L);
		if (theme.picture != null && skin.small == null)
		{
			// one line per picture and reason for the life of this cache (clear() keeps what was logged)
			final int iw = width + 2 * size.growX;
			final int ih = height + 2 * size.growY;
			final int why = SmallArt.why(theme.picture, iw, ih);
			if (loggedWhy.add(theme.picture + why))
			{
				whyLogs++;
				log.debug("bar picture: not drawn on monsters: {}", SmallArt.whyText(why, theme.picture, iw, ih));
			}
		}
		return skin;
	}

	void clear()
	{
		built.clear();
	}
}
