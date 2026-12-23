package com.customhealthbars;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * {@link NavIcon}, in memory: the size, the coin laid on top exactly as {@link CoinGlyph} draws it, the picture the
 * user picked (nothing of it under the coin), and the coin-less choice.
 */
public class NavIconTest
{
	private static BufferedImage coinAlone()
	{
		final BufferedImage img = new BufferedImage(NavIcon.SIZE, NavIcon.SIZE, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = img.createGraphics();
		try
		{
			CoinGlyph.paint(g);
		}
		finally
		{
			g.dispose();
		}
		return img;
	}

	@Test
	public void bothIconsAreSixteenBySixteenArgb()
	{
		for (CustomHealthbarsConfig.SidebarIcon choice : CustomHealthbarsConfig.SidebarIcon.values())
		{
			final BufferedImage icon = NavIcon.create(choice);
			assertEquals(16, icon.getWidth());
			assertEquals(16, icon.getHeight());
			assertEquals(BufferedImage.TYPE_INT_ARGB, icon.getType());
		}
	}

	@Test
	public void theCoinIsTheTopLayerAndWhole()
	{
		final BufferedImage icon = NavIcon.create(CustomHealthbarsConfig.SidebarIcon.WITH_COIN);
		final BufferedImage coin = coinAlone();
		int coinPixels = 0;
		for (int y = 0; y < NavIcon.SIZE; y++)
		{
			for (int x = 0; x < NavIcon.SIZE; x++)
			{
				if ((coin.getRGB(x, y) >>> 24) == 255)
				{
					coinPixels++;
					assertEquals("coin pixel " + x + "," + y, coin.getRGB(x, y), icon.getRGB(x, y));
				}
			}
		}
		assertTrue("the coin drew something", coinPixels > 0);
		final BufferedImage over = NavIcon.create(CustomHealthbarsConfig.SidebarIcon.NO_COIN);
		final Graphics2D g = over.createGraphics();
		try
		{
			CoinGlyph.paint(g);
		}
		finally
		{
			g.dispose();
		}
		for (int y = 0; y < NavIcon.SIZE; y++)
		{
			for (int x = 0; x < NavIcon.SIZE; x++)
			{
				assertEquals("pixel " + x + "," + y, over.getRGB(x, y), icon.getRGB(x, y));
			}
		}
	}

	/** The user's pick (2026-12-23, number 21): a small heart beside the coin, over a bar of red health, an amber hit and an empty end. */
	@Test
	public void thePictureIsAHeartOverABar()
	{
		final BufferedImage icon = NavIcon.create(CustomHealthbarsConfig.SidebarIcon.NO_COIN);
		assertEquals("the heart's point", 0xFFE0303A, icon.getRGB(12, 7));
		assertEquals("its light", 0xFFFF9A94, icon.getRGB(10, 2));
		assertEquals("a gap under it", 0, icon.getRGB(12, 8) >>> 24);
		assertEquals("the notch", 0, icon.getRGB(12, 1) >>> 24);
		for (int x = 0; x < NavIcon.SIZE; x++)
		{
			final int want = x == 0 || x == 15 ? 0xFF08080C : x < 9 ? 0xFFE0303A : x < 12 ? 0xFFFFA020 : 0xFF4A4252;
			assertEquals("bar column " + x, want, icon.getRGB(x, 13));
			assertEquals("the frame", 0xFF08080C, icon.getRGB(x, 9));
			assertEquals("the frame", 0xFF08080C, icon.getRGB(x, 15));
		}
	}

	@Test
	public void theCoinlessIconHasNoCoinAndTheSamePicture()
	{
		final BufferedImage with = NavIcon.create(CustomHealthbarsConfig.SidebarIcon.WITH_COIN);
		final BufferedImage without = NavIcon.create(CustomHealthbarsConfig.SidebarIcon.NO_COIN);
		final BufferedImage coin = coinAlone();
		assertEquals("no coin in its corner", 0, without.getRGB(4, 4) >>> 24);
		for (int y = 0; y < 8; y++)
		{
			for (int x = 0; x < NavIcon.SIZE; x++)
			{
				assertTrue("the coin covers the heart at " + x + "," + y, (without.getRGB(x, y) >>> 24) == 0 || (coin.getRGB(x, y) >>> 24) < 128);
			}
		}
		boolean differs = false;
		for (int y = 0; y < NavIcon.SIZE; y++)
		{
			for (int x = 0; x < NavIcon.SIZE; x++)
			{
				if ((coin.getRGB(x, y) >>> 24) == 0)
				{
					assertEquals("pixel " + x + "," + y, with.getRGB(x, y), without.getRGB(x, y));
				}
				differs |= with.getRGB(x, y) != without.getRGB(x, y);
			}
		}
		assertTrue("the two icons differ", differs);
	}
}
