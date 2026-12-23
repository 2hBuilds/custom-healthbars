package com.customhealthbars;

import com.google.gson.Gson;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Lot D1 tests 3 to 12 (spec-java-v1 E.1): loading, the one refusal reason, the pictures. */
public class EngineThemeTest
{
	static final Gson GSON = new Gson();

	static EngineTheme load(String id)
	{
		return EngineTheme.load(id, Engine.RESOURCES, GSON);
	}

	static EngineTheme ok(String id)
	{
		final EngineTheme t = load(id);
		assertNull(t.why);
		return t;
	}

	@Test
	public void loadsTheThreeThemes()
	{
		final EngineTheme i = ok("inferno"), s = ok("starry"), g = ok("glass");
		assertEquals(8, i.layers.length);
		assertEquals(4, i.taps.length);
		assertEquals(354, i.w);
		assertEquals(73, i.h);
		assertEquals(316, i.fieldWidth);
		assertEquals(11, s.layers.length);
		assertEquals(3, s.taps.length);
		assertEquals(1, s.parts.length);
		assertEquals(334, s.w);
		assertEquals(11, s.fieldTop);
		assertEquals(30, s.fieldRows);
		assertEquals(19, g.layers.length);
		assertEquals(0, g.taps.length);
		assertEquals(320, g.fieldWidth);
		assertEquals(8, g.labelGap);
		assertEquals(11, g.markerRow);
		assertEquals(13, i.labelGap);
	}

	@Test
	public void brokenJsonIsRefusedWithItsReason()
	{
		assertTrue(load("bad-json").why, load("bad-json").why.startsWith("theme bad-json: : not valid JSON: "));
	}

	@Test
	public void unknownKeyIsRefusedWithItsPath()
	{
		assertEquals("theme bad-key: layers[1].sparkle: unknown key", load("bad-key").why);
	}

	@Test
	public void missingPictureIsRefused()
	{
		assertEquals("theme bad-pic: layers[0].src.still: no picture \"nothere.png\"", load("bad-pic").why);
	}

	@Test
	public void wrongPictureSizeIsRefused()
	{
		assertEquals("theme bad-size: layers[2].mask: picture \"live.png\" is 124x46 RGBA, must be 124x46 grey8", load("bad-size").why);
	}

	@Test
	public void droppedKindIsRefused()
	{
		assertEquals("theme bad-kind: layers[0].src: must be one of still, sheet, flat, rows, sprite, ribbon; is \"points\"",
			load("bad-kind").why);
	}

	@Test
	public void wrongFormatAndFolderAreRefused()
	{
		assertEquals("theme bad-format: format: format 2 is not supported (this engine reads format 1)", load("bad-format").why);
		final Engine.Opener moved = new Engine.Opener()
		{
			@Override
			public InputStream open(String path) throws java.io.IOException
			{
				return Engine.RESOURCES.open(path.replace("moved/", "demo-still/"));
			}

			@Override
			public BufferedImage image(String path) throws java.io.IOException
			{
				return Engine.RESOURCES.image(path.replace("moved/", "demo-still/"));
			}
		};
		assertEquals("theme moved: id: id \"demo-still\" does not match its folder \"moved\"",
			EngineTheme.load("moved", moved, GSON).why);
	}

	@Test
	public void aRefusedThemeLogsOnceAndDrawsAsGame()
	{
		Engine.use(GSON);
		final int before = Engine.warns;
		for (int k = 0; k < 3; k++)
		{
			assertNull(Engine.theme("bad-key"));
		}
		assertEquals(before + 1, Engine.warns);
		assertNotNull(Engine.theme("inferno"));
		assertEquals(before + 1, Engine.warns);
	}

	@Test
	public void grey4ReadsAs17TimesTheSample()
	{
		final EngineTheme.Pic fire = ok("inferno").layers[6].pic;
		assertEquals(354, fire.w);
		assertEquals(3600, fire.h);
		assertEquals(1, fire.ch);
		int nonZero = 0;
		for (short v : fire.v)
		{
			assertEquals(0, v % 17);
			assertTrue(v >= 0 && v <= 255);
			nonZero += v > 0 ? 1 : 0;
		}
		assertTrue(nonZero > 1000);
	}

	@Test
	public void rgbaIsPremultipliedP4() throws Exception
	{
		final BufferedImage im = Engine.RESOURCES.image("starry/full.png");
		final EngineTheme.Pic p = ok("starry").layers[1].pic;
		final int[][] at = {{0, 0}, {40, 20}, {200, 30}};
		for (int[] xy : at)
		{
			final int[] s = im.getRaster().getPixel(xy[0], xy[1], (int[]) null);
			final int i = (xy[1] * p.w + xy[0]) * 4;
			for (int k = 0; k < 3; k++)
			{
				assertEquals(EngineMath.rdiv(s[k] * s[3] * 16, 255), p.v[i + k]);
			}
			assertEquals(16 * s[3], p.v[i + 3]);
		}
	}
}
