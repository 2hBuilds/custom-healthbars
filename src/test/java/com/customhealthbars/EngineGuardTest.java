package com.customhealthbars;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Lot D fixer, group A: the loader's range checks (each refuses a shipped theme changed in one value, with its one
 * reason), a theme that throws while drawing (refused, one WARN, nothing drawn), the auto route's radius cap, and the
 * two missing break-it tests (phase's long product, the repeat's ends held to half the field).
 */
public class EngineGuardTest
{
	private static final Gson GSON = new Gson();

	/** The reason the shipped theme id is refused for, after change edits its theme.json tree. */
	private static String why(String id, Consumer<JsonObject> change) throws IOException
	{
		final JsonObject o;
		try (InputStream in = Engine.RESOURCES.open(id + "/theme.json"))
		{
			o = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
		}
		change.accept(o);
		final byte[] text = GSON.toJson(o).getBytes(StandardCharsets.UTF_8);
		final Engine.Opener op = new Engine.Opener()
		{
			@Override
			public InputStream open(String path) throws IOException
			{
				return path.endsWith("/theme.json") ? new ByteArrayInputStream(text) : Engine.RESOURCES.open(path);
			}

			@Override
			public BufferedImage image(String path) throws IOException
			{
				return Engine.RESOURCES.image(path);
			}
		};
		return EngineTheme.load(id, op, GSON).why;
	}

	private static JsonObject layer(JsonObject o, int i)
	{
		return o.getAsJsonArray("layers").get(i).getAsJsonObject();
	}

	@Test
	public void unchangedThemesLoad() throws IOException
	{
		for (String id : new String[]{"inferno", "starry", "glass"})
		{
			assertNull(why(id, o ->
			{
			}));
		}
	}

	@Test
	public void sheetFrameWidthMustBeTheCanvas() throws IOException
	{
		assertEquals("theme inferno: layers[6].src.frame[0]: must be 354..354, is 353",
			why("inferno", o -> layer(o, 6).getAsJsonObject("src").getAsJsonArray("frame").set(0, GSON.toJsonTree(353))));
		assertEquals("theme inferno: layers[6].src.frame[0]: must be 354..354, is 0",
			why("inferno", o -> layer(o, 6).getAsJsonObject("src").getAsJsonArray("frame").set(0, GSON.toJsonTree(0))));
	}

	@Test
	public void ribbonDividersAndPeriodsMustBePositive() throws IOException
	{
		for (int k : new int[]{3, 4, 7, 8})
		{
			assertEquals("theme starry: layers[4].src.ribbon.bands[1][" + k + "]: must be 1..1073741824, is 0", why("starry", o ->
			{
				final JsonArray b = layer(o, 4).getAsJsonObject("src").getAsJsonObject("ribbon").getAsJsonArray("bands").get(1)
					.getAsJsonArray();
				b.set(k, GSON.toJsonTree(0));
			}));
		}
	}

	@Test
	public void shimmerPeriodMinMustBePositive() throws IOException
	{
		assertEquals("theme starry: layers[5].gain.shimmer.periodMin: must be 1..1048576, is 0",
			why("starry", o -> layer(o, 5).getAsJsonObject("gain").getAsJsonObject("shimmer").addProperty("periodMin", 0)));
	}

	@Test
	public void repeatEndsAndFadeAreRanged() throws IOException
	{
		assertEquals("theme glass: layers[0].width.ends: must be 0..160, is 161",
			why("glass", o -> layer(o, 0).getAsJsonObject("width").addProperty("ends", 161)));
		assertEquals("theme glass: layers[0].width.ends: must be 0..160, is -1",
			why("glass", o -> layer(o, 0).getAsJsonObject("width").addProperty("ends", -1)));
		assertEquals("theme glass: layers[0].width.fade: must be 0..1048576, is -1",
			why("glass", o -> layer(o, 0).getAsJsonObject("width").addProperty("fade", -1)));
	}

	@Test
	public void squashBaseLiesInTheLayersRows() throws IOException
	{
		for (int b : new int[]{0, 61})
		{
			assertEquals("theme inferno: layers[6].after.squash.base: must be 1..60, is " + b,
				why("inferno", o -> layer(o, 6).getAsJsonObject("after").getAsJsonObject("squash").addProperty("base", b)));
		}
	}

	@Test
	public void aTapUnderAnEdgeLayerIsRefused() throws IOException
	{
		assertEquals("theme inferno: glow[0].under: must not name an edge or sprite layer",
			why("inferno", o -> o.getAsJsonArray("glow").get(0).getAsJsonObject().addProperty("under", "burn")));
	}

	@Test
	public void autoBlurRadiusIsCappedAtEight()
	{
		final EngineTheme t = EngineAuto.derive(EngineThemeTest.ok("inferno"), 100, 200, false);
		boolean big = false;
		for (EngineTheme.Tap tp : t.taps)
		{
			for (int r : tp.radii)
			{
				assertTrue(r >= 1 && r <= 8);
				big |= r == 8;
			}
		}
		assertTrue(big);
	}

	@Test
	public void aThemeThrowingWhileDrawingIsRefusedOnce()
	{
		Engine.use(GSON);
		final EngineTheme t = EngineThemeTest.ok("inferno");
		t.id = "boom";
		t.layers = t.layers.clone();
		t.layers[6] = t.layers[6].copy();
		t.layers[6].fps = 0;
		final EngineFrame f = new EngineFrame(t, false);
		final int before = Engine.warns;
		assertNull(f.frame(1000, 200, 0, 0, false, 0xC80000, 100, false, EngineMath.NEVER, EngineMath.NEVER));
		assertNull(f.frame(1040, 200, 0, 0, false, 0xC80000, 100, false, EngineMath.NEVER, EngineMath.NEVER));
		assertNull(new EngineFrame(t, false).frame(0, 100, 0, 0, false, 0, 0, true, EngineMath.NEVER, EngineMath.NEVER));
		assertEquals(before + 1, Engine.warns);
		assertNull(Engine.theme("boom"));
		assertEquals(before + 1, Engine.warns);
		assertNotNull(Engine.theme("inferno"));
	}

	@Test
	public void aMonsterSizeIsDerivedOnce()
	{
		Engine.use(GSON);
		final EngineTheme base = Engine.theme("starry");
		final EngineTheme a = Engine.auto(base, 100, 7);
		assertTrue(a == Engine.auto(base, 100, 7));
		assertTrue(a != Engine.auto(base, 101, 7));
		assertTrue(a.layers != base.layers);
		assertEquals(102, a.w);
	}

	@Test
	public void phaseKeepsTheLongProduct()
	{
		assertEquals(65535, EngineMath.phase(99_999, 100_000));
		assertEquals(32768, EngineMath.phase(150_000, 100_000));
		assertEquals(49152, EngineMath.phase(98_304 + 5 * 131_072, 131_072));
	}

	@Test
	public void repeatEndsAreHeldToHalfTheField()
	{
		for (int d : new int[]{20, 30, 60})
		{
			final EngineMaps a = EngineMaps.make(1, false, 7, 4, true, 0, 1000, 40, 2, 30, d);
			final EngineMaps b = EngineMaps.make(1, false, 7, 4, true, 0, Math.min(14, d / 2), 40, 2, 30, d);
			assertArrayEquals(b.idx, a.idx);
			assertArrayEquals(b.wt, a.wt);
			assertArrayEquals(b.div, a.div);
		}
	}
}
