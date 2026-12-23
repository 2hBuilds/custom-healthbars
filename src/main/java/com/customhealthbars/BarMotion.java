package com.customhealthbars;

/**
 * One monster's bar in time: the chip's shine, the trail of damage that landed, the flash of the player's own hit, the
 * kill shot's beat and the bar's fade-out, each a function of milliseconds from one clock that only goes forward. The
 * overlay shows it the monster's values every frame ({@link #see}); what changed since the last look becomes the
 * events. A new motion starts hidden. Allocates nothing.
 *
 * <p>Choice: "no time yet" is a time long ago, so every reading of it is already over.
 */
final class BarMotion
{
	static final long CHIP_IN_MS = 120;
	static final float CHIP_SHINE = 0.5f;
	static final long TRAIL_HOLD_MS = 350;
	static final long TRAIL_DRAIN_MS = 300;
	static final long FLASH_MS = 250;
	static final float FLASH_PEAK = 0.6f;
	static final long BEAT_MS = 1000;
	static final float SHINE_PEAK = 0.25f;
	static final long BAR_OUT_MS = 250;
	static final float STILL_BEAT = 0.5f;

	/** How long after a landing a small bar draws a hit's fade. */
	static final long HIT_FADE_MS = 300;

	private static final long LONG_AGO = Long.MIN_VALUE / 4;

	private long chipAt = LONG_AGO;
	/** The trail's hitpoints at the last landing. */
	private float trail;
	private long trailAt = LONG_AGO;
	private long flashAt = LONG_AGO;
	private boolean killing;
	private long killAt = LONG_AGO;
	private boolean shown;
	private long hiddenAt = LONG_AGO;
	/** The values of the last look; null before the first. */
	private BarValues seen;

	/** The art time of a clock time: quantised to 40 ms (25 pictures a second), negative times too. */
	static long art(long ms)
	{
		return ms - Math.floorMod(ms, 40L);
	}

	/** {@code 1 - (1 - x)^3}, with {@code x} clamped to 0..1: fast at first. */
	static float outCubic(float x)
	{
		final float c = Math.max(0f, Math.min(1f, x));
		final float r = 1f - c;
		return 1f - r * r * r;
	}

	/**
	 * Shows the motion the monster's values now; returns whether the bar has something to say: damage on its way, a
	 * kill shot or a held kill, a trail still showing, or the game's bar to cover ({@code cover}: the game shows its
	 * bar and the look must cover it).
	 */
	boolean see(BarValues v, boolean cover, long now)
	{
		final boolean chip = v.sure + v.unsure > 0;
		if (seen == null)
		{
			if (chip)
			{
				chipAt = now;
			}
		}
		else
		{
			if (chip && seen.sure + seen.unsure == 0)
			{
				chipAt = now;
			}
			if (v.hp < seen.hp)
			{
				trail = trailLeft(now) + (seen.hp - v.hp);
				trailAt = now;
				if (seen.sure > 0)
				{
					flashAt = now;
				}
			}
		}
		if (v.kill && !killing)
		{
			killAt = now;
		}
		killing = v.kill;
		seen = v;
		final boolean active = v.sure > 0 || v.unsure > 0 || v.kill || v.hold || cover || trailLeft(now) > 0;
		if (active)
		{
			shown = true;
		}
		else if (shown)
		{
			shown = false;
			hiddenAt = now;
		}
		return active;
	}

	/** When the damage on its way last appeared ({@code LONG_AGO} for never): the stained glass's crack reveal. */
	long chipAt()
	{
		return chipAt;
	}

	/** When the HP last dropped ({@code LONG_AGO} for never): the stained glass's hit fade. */
	long landedAt()
	{
		return trailAt;
	}

	/** The white shine over the chip, strongest the moment the chip appears. */
	float chipShine(long now)
	{
		final float t = (now - chipAt) / (float) CHIP_IN_MS;
		if (t < 0 || t >= 1)
		{
			return 0f;
		}
		return CHIP_SHINE * (1f - t) * (1f - t);
	}

	/** The trail's hitpoints: all of it for the hold, then draining, fast at first. */
	float trailLeft(long now)
	{
		final long t = now - trailAt;
		if (t <= TRAIL_HOLD_MS)
		{
			return trail;
		}
		return trail * (1f - outCubic((t - TRAIL_HOLD_MS) / (float) TRAIL_DRAIN_MS));
	}

	/** The white flash over the trail after the player's own hit. */
	float flash(long now)
	{
		final float t = (now - flashAt) / (float) FLASH_MS;
		if (t < 0 || t >= 1)
		{
			return 0f;
		}
		return FLASH_PEAK * (1f - t) * (1f - t);
	}

	/** The kill shot's beat, 0 to 1, 1 the moment it begins; -1 with no kill shot. */
	float beat(long now)
	{
		if (!killing)
		{
			return -1f;
		}
		return (float) (0.5 + 0.5 * Math.cos(2 * Math.PI * (now - killAt) / BEAT_MS));
	}

	/** The bar's own alpha: 1 while shown, then a fade-out. */
	float barAlpha(long now)
	{
		if (shown)
		{
			return 1f;
		}
		return 1f - outCubic((now - hiddenAt) / (float) BAR_OUT_MS);
	}

	/**
	 * Fills one frame of the bar. Still (reduce motion): no trail, shine or flash, a standing beat for a kill shot,
	 * and the bar shown exactly while the values have something to say or the game's bar is to be covered.
	 */
	void fill(BarFrame f, BarValues v, boolean cover, int width, long now, boolean still)
	{
		f.health = BarPixels.health(v, width);
		f.chip = BarPixels.chip(v, width);
		f.unsure = BarPixels.unsure(v, width);
		f.kill = v.kill;
		if (still)
		{
			f.trail = 0;
			f.shine = 0f;
			f.flash = 0f;
			f.beat = v.kill ? STILL_BEAT : -1f;
			f.alpha = v.sure > 0 || v.unsure > 0 || v.kill || v.hold || cover ? 1f : 0f;
			return;
		}
		f.trail = BarPixels.trail(v, trailLeft(now), width);
		f.shine = chipShine(now);
		f.flash = flash(now);
		f.beat = beat(now);
		f.alpha = barAlpha(now);
	}
}
