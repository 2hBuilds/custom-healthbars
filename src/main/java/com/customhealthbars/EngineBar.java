package com.customhealthbars;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** The one engine's boss bar behind the old seam (spec-java-v1 C.2): an {@link EngineFrame} of a shipped theme. */
final class EngineBar implements PictureBar
{
	private final String picture;
	private final EngineTheme th;
	private final EngineFrame f;
	private int markRgb = -1;
	private BufferedImage mark, marker;

	private EngineBar(String picture, EngineTheme th)
	{
		this.picture = picture;
		this.th = th;
		f = new EngineFrame(th, Engine.stretch);
	}

	/** The bar of an old picture id ("dawn1" ...); null when the id is unknown or its theme is refused. */
	static EngineBar of(String picture)
	{
		final String id = Engine.themeOf(picture);
		final EngineTheme t = id == null ? null : Engine.theme(id);
		try
		{
			return t == null ? null : new EngineBar(picture, t);
		}
		catch (RuntimeException e)
		{
			Engine.refuse(id, e);
			return null;
		}
	}

	/** A bar whose theme threw names no picture: the overlay then asks PictureBar.of again, which gives null (Game). */
	@Override
	public String picture()
	{
		return f.dead ? "" : picture;
	}

	@Override
	public int width()
	{
		return f.wd;
	}

	@Override
	public int height()
	{
		return th.h;
	}

	@Override
	public int boxLeft()
	{
		return th.boxLeft;
	}

	@Override
	public int boxTop()
	{
		return th.boxTop;
	}

	@Override
	public int boxHeight()
	{
		return th.boxHeight;
	}

	@Override
	public int fieldLeft()
	{
		return th.fieldLeft;
	}

	@Override
	public int fieldWidth()
	{
		return th.fieldWidth;
	}

	@Override
	public int fitWidth(int boxW)
	{
		return th.fitWidth(boxW);
	}

	@Override
	public int rise()
	{
		return th.rise;
	}

	@Override
	public int lineTop()
	{
		return th.lineTop;
	}

	@Override
	public int lineRows()
	{
		return th.lineRows;
	}

	@Override
	public int markerRow()
	{
		return th.markerRow;
	}

	/** Above the frame (box top, the 5-row marker, labelGap) when there is room, else under the frame's last row. */
	@Override
	public int labelTop(int boxY)
	{
		final int room = th.boxTop + 5 + th.labelGap;
		return boxY >= room ? boxY - room : boxY - th.boxTop + th.h;
	}

	@Override
	public int nameX()
	{
		return th.nameX;
	}

	@Override
	public int numberEnd()
	{
		return th.numberEnd;
	}

	/** The theme gives the lettering's centre row; its top is half its 12 px above it. */
	@Override
	public int textY()
	{
		return th.textY - 6;
	}

	@Override
	public boolean moves()
	{
		return f.moves;
	}

	@Override
	public int fadeMs()
	{
		return th.fadeMs;
	}

	@Override
	public void widthFor(int d)
	{
		try
		{
			f.width(d);
		}
		catch (RuntimeException e)
		{
			f.fail(e);
		}
	}

	@Override
	public BufferedImage frame(int health, int chip, int unsure, boolean kill, int damage, int light)
	{
		return f.frame(0, health, chip, unsure, kill, damage, light, true, EngineMath.NEVER, EngineMath.NEVER);
	}

	@Override
	public BufferedImage moving(long t, int health, int chip, int unsure, boolean kill, int damage, int light, long chipT0)
	{
		return f.frame(t, health, chip, unsure, kill, damage, light, false, chipT0, EngineMath.NEVER);
	}

	@Override
	public void landed(long tHit, int h0, int h1, boolean killBefore, int chipBefore, int unsureBefore, int damage)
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
	public long stamp()
	{
		return f.composes;
	}

	@Override
	public void draw(Graphics2D g, int x, int y, float alpha)
	{
		PictureBar.drawAt(g, f.dead ? null : f.g.image, x, y, alpha);
	}

	@Override
	public void marks(int rgb)
	{
		if (rgb != markRgb || mark == null)
		{
			markRgb = rgb;
			final BufferedImage[] m = BarArt.markImages(rgb, th.lineRows);
			mark = m[0];
			marker = m[1];
		}
	}

	@Override
	public BufferedImage mark()
	{
		return mark;
	}

	@Override
	public BufferedImage marker()
	{
		return marker;
	}
}
