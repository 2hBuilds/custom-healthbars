package com.customhealthbars;

import java.awt.image.BufferedImage;

/**
 * The one engine's monster picture behind the old seam (spec-java-v1 C.3): the derived theme of (w, h, Wide setting)
 * made once here and shared by the monsters of the skin; each monster gets its own {@link EngineFrame}.
 */
final class EngineSmall implements SmallArt
{
	private final EngineTheme t;
	private final int damage;

	private EngineSmall(EngineTheme t, int damage)
	{
		this.t = t;
		this.damage = damage;
	}

	/** The picture of an old id at inner w x h for a damage colour; null when its theme is refused. */
	static EngineSmall of(String picture, int w, int h, int damage)
	{
		final EngineTheme base = Engine.theme(Engine.themeOf(picture));
		try
		{
			return base == null ? null : new EngineSmall(Engine.auto(base, w, h), damage);
		}
		catch (RuntimeException e)
		{
			Engine.refuse(base.id, e);
			return null;
		}
	}

	@Override
	public int width()
	{
		return t.w;
	}

	@Override
	public int height()
	{
		return t.h;
	}

	@Override
	public SmallBar bar()
	{
		return new Painter();
	}

	/** One monster's painter: its own state, buffers and kept image. */
	private final class Painter implements SmallBar
	{
		private final EngineFrame f = new EngineFrame(t, Engine.stretch);

		@Override
		public SmallArt art()
		{
			return EngineSmall.this;
		}

		@Override
		public BufferedImage frame(long now, int health, int chip, int unsure, boolean kill, int light, long chipT0, boolean still)
		{
			return f.frame(now, health, chip, unsure, kill, damage, light, still, chipT0, EngineMath.NEVER);
		}

		@Override
		public void landed(long tHit, int h0, int h1, boolean killBefore, int chipBefore, int unsureBefore)
		{
			f.landed(tHit, h0, h1, killBefore, chipBefore, unsureBefore);
		}

		@Override
		public void forget()
		{
			f.forget();
		}

		@Override
		public int[] pixels()
		{
			return f.pixels();
		}

		@Override
		public int composes()
		{
			return f.composes;
		}
	}
}
