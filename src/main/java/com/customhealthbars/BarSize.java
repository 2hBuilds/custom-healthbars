package com.customhealthbars;

/** How much larger than the game's own bar Custom Healthbars' is, on every side beyond its edge (the "Size" setting). */
public enum BarSize
{
	GAME("Game size", 0, 0),
	MEDIUM("Medium", 3, 1),
	LARGE("Large", 8, 2);

	private final String label;
	/** Pixels added left and right. */
	final int growX;
	/** Pixels added above and below. */
	final int growY;

	BarSize(String label, int growX, int growY)
	{
		this.label = label;
		this.growX = growX;
		this.growY = growY;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
