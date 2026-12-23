package com.customhealthbars;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import net.runelite.client.ui.FontManager;

/**
 * "Test bars": a sample boss bar where the game puts its own, and three sample monster bars under it, playing a
 * fight of {@value #ROUND_MS} ms over and over: idle, damage on its way (the XP drop), the hit lands, a kill shot,
 * the end. Client thread only; the time is the frame's. The boss bar is drawn by its own {@link BossBarOverlay}, the
 * monster bars by {@link BarOverlay}'s own steps, so both move and look as in a fight, with every setting read each
 * frame. Under each lies a sample of the game's own bar. Nothing of the tracker or of a real monster is touched.
 *
 * <p>Choice: the middle monster's hit is partly unsure, so that colour shows too.
 * <p>Choice: with a theme on "Your bar's theme" a fourth sample bar, marked "You", stands under them.
 */
final class BarDemo
{
	static final long ROUND_MS = 10_000L;
	static final long COMING_AT = 2000L;
	static final long HIT_AT = 3500L;
	static final long KILL_AT = 5500L;
	static final long END_AT = 8000L;
	/** The boss bar leaves the screen, as the game's does after a kill. */
	static final long GONE_AT = 9000L;
	/** The five states, in the order they are played. */
	static final int IDLE = 0;
	static final int COMING = 1;
	static final int LANDED = 2;
	static final int KILL = 3;
	static final int END = 4;
	static final String NAME = "Test boss";

	/** Health and sure damage in hundredths of the max, by state. */
	private static final int[] HP = {72, 72, 42, 42, 0};
	private static final int[] SURE = {0, 30, 0, 42, 0};
	private static final int UNSURE_LOW = 10;
	private static final int UNSURE_HIGH = 32;
	private static final int BOSS_PART = 25;
	private static final int BOSS_MAX = 100 * BOSS_PART;
	private static final int BAR_WIDTH = 30;
	private static final int MONSTERS_BELOW = 90;
	private static final int MONSTER_GAP = 30;
	/** The player's sample health by state, and how far left of its bar the word "You" is centred. */
	private static final int[] YOU_HP = {80, 80, 55, 55, 40};
	private static final int YOU_WORD = 30;
	private static final Color GAME_HEALTH = new Color(0x00C800);
	private static final Color GAME_EMPTY = new Color(0xC80000);
	/** No frame to take the game's own lettering from. */
	private static final int[] NO_PIXELS = new int[0];

	private final BossBarOverlay boss;
	private final BossHud hud = new BossHud();
	private final DamageTracker.State[] monsters = new DamageTracker.State[3];
	/** The sample monsters' bars, made anew each round so that each round starts fresh. */
	final BarSpot[] spots = new BarSpot[3];
	private final DamageTracker.State you = new DamageTracker.State(0L, -1, 100, 0, new HealPeriods());
	/** The player's sample bar, made anew each round. */
	BarSpot youSpot;
	private boolean running;
	private long start;
	private long round;
	/** The state the values are for; -1 before the first. */
	int state = -1;

	/** @param boss the overlay that draws the sample boss bar; this class's own, never shared */
	BarDemo(BossBarOverlay boss)
	{
		this.boss = boss;
		hud.name = NAME;
		final HealPeriods none = new HealPeriods();
		for (int k = 0; k < monsters.length; k++)
		{
			monsters[k] = new DamageTracker.State(0L, -1, 100, 0, none);
		}
	}

	/** Whether the game has a boss bar on screen. */
	boolean realBar()
	{
		return boss.realBar();
	}

	/** The next frame drawn starts a round. */
	void stop()
	{
		running = false;
	}

	/** The state played {@code t} ms into a round. */
	static int stateAt(long t)
	{
		return t < COMING_AT ? IDLE : t < HIT_AT ? COMING : t < KILL_AT ? LANDED : t < END_AT ? KILL : END;
	}

	/**
	 * The game's boss box {x, y, width} where none was seen, from recordings of the game: the fixed layout's 160,29
	 * and 200 wide; resizable, y 25, centred 126 left of the canvas' middle, 200 wide at a canvas of 765 and 330 at
	 * 1298 to 1321. Between 766 and 1297 nothing was measured: 200 below a canvas width of 900, else 330.
	 */
	static int[] place(boolean resized, int canvasWidth)
	{
		if (!resized)
		{
			return new int[]{160, 29, 200};
		}
		final int w = canvasWidth < 900 ? 200 : 330;
		return new int[]{Math.round((canvasWidth - 252 - w) / 2f), 25, w};
	}

	/**
	 * Draws one frame.
	 *
	 * @param box   the game's boss box {x, y, width}
	 * @param viewX the game view's left column, for "Full art"
	 * @param now   the frame's time in milliseconds
	 */
	void draw(Graphics2D g, BarOverlay bars, int[] box, int viewX, int viewWidth, long now, boolean still)
	{
		if (!running)
		{
			running = true;
			start = now;
			round = -1;
		}
		final long played = now - start;
		final long t = played % ROUND_MS;
		if (played / ROUND_MS != round)
		{
			round = played / ROUND_MS;
			state = -1;
			for (int k = 0; k < spots.length; k++)
			{
				spots[k] = new BarSpot(null, monsters[k]);
			}
			youSpot = new BarSpot(null, you);
		}
		if (stateAt(t) != state)
		{
			play(stateAt(t));
		}
		if (t < GONE_AT)
		{
			boss(g, box, viewX, viewWidth, now, still);
		}
		monsters(g, bars, box, now, still);
	}

	/** The values of a state, made once when it begins. */
	private void play(int next)
	{
		state = next;
		final boolean kill = next == KILL;
		for (int k = 0; k < monsters.length; k++)
		{
			final boolean unsure = k == 1 && next == COMING;
			monsters[k].bar = BarValues.of(100, HP[next], unsure ? UNSURE_LOW : SURE[next],
				unsure ? UNSURE_HIGH : SURE[next], 0, kill);
		}
		you.bar = BarValues.of(100, YOU_HP[next], 0, 0, 0, false);
		final int sure = SURE[next] * BOSS_PART;
		hud.tracked = BarValues.of(BOSS_MAX, HP[next] * BOSS_PART, sure, sure, 0, kill);
	}

	private void boss(Graphics2D g, int[] box, int viewX, int viewWidth, long now, boolean still)
	{
		hud.viewX = viewX;
		hud.viewW = viewWidth;
		hud.boxX = box[0];
		hud.boxY = box[1];
		hud.boxW = box[2];
		hud.boxH = BarSkin.TOP_BOX;
		hud.innerX = box[0] + 5;
		hud.innerY = box[1] + 20;
		hud.innerW = box[2] - 10;
		hud.innerH = BarSkin.TOP_STRIP;
		hud.hp = hud.tracked.hp;
		hud.max = BOSS_MAX;
		// another id each round: the overlay starts its motion afresh
		hud.npcId = -2 - (int) (round & 1);
		gameBar(g, hud.innerX, hud.innerY, hud.innerW, hud.innerH, hud.hp, BOSS_MAX);
		boss.show(g, NO_PIXELS, 0, 0, hud, now, still);
		if (boss.look().plain)
		{
			// the Game theme keeps the game's own name and numbers: the sample writes them
			final int middle = box[0] + box[2] / 2;
			centred(g, NAME, FontManager.getRunescapeBoldFont(), middle, box[1] + 3);
			centred(g, hud.hp + " / " + BOSS_MAX, FontManager.getRunescapeSmallFont(), middle, hud.innerY + 2);
		}
	}

	private static void centred(Graphics2D g, String text, Font font, int middle, int y)
	{
		BarPaint.lettering(g, text, font, middle - g.getFontMetrics(font).stringWidth(text) / 2, y, Color.WHITE,
			Color.BLACK, false, 1f);
	}

	private void monsters(Graphics2D g, BarOverlay bars, int[] box, long now, boolean still)
	{
		bars.choose();
		final int x = box[0] + (box[2] - BAR_WIDTH) / 2;
		for (int k = 0; k < spots.length; k++)
		{
			final BarSpot spot = spots[k];
			final int y = box[1] + MONSTERS_BELOW + MONSTER_GAP * k;
			final int hp = spot.state.bar.hp;
			// the game's health ratio: -1 once the monster is gone
			final int ratio = state == END ? -1 : BAR_WIDTH * hp / 100;
			if (ratio >= 0)
			{
				gameBar(g, x, y, BAR_WIDTH, BarFind.HEIGHT, hp, 100);
			}
			spot.draw = bars.awake(spot, BAR_WIDTH, ratio, now, still);
			spot.x = x;
			spot.y = y;
			bars.paint(g, spot);
		}
		if (bars.you.themed())
		{
			you(g, bars.you.painter, x, box[1] + MONSTERS_BELOW + MONSTER_GAP * spots.length, now, still);
		}
	}

	/** The player's own sample bar at {@code x, y}: the game shows it all round. */
	private void you(Graphics2D g, BarOverlay painter, int x, int y, long now, boolean still)
	{
		painter.choose();
		final int ratio = BAR_WIDTH * you.bar.hp / 100;
		gameBar(g, x, y, BAR_WIDTH, BarFind.HEIGHT, you.bar.hp, 100);
		youSpot.draw = painter.awake(youSpot, BAR_WIDTH, ratio, now, still);
		youSpot.x = x;
		youSpot.y = y;
		painter.paint(g, youSpot);
		centred(g, "You", FontManager.getRunescapeSmallFont(), x - YOU_WORD, y - 4);
	}

	private static void gameBar(Graphics2D g, int x, int y, int w, int h, int hp, int max)
	{
		g.setColor(GAME_EMPTY);
		g.fillRect(x, y, w, h);
		g.setColor(GAME_HEALTH);
		g.fillRect(x, y, w * hp / max, h);
	}
}
