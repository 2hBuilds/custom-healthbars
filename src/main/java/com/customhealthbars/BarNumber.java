package com.customhealthbars;

/** What number, if any, Custom Healthbars writes beside its health bar (the "Number" setting). */
public enum BarNumber
{
	OFF("Off"),
	HP("HP"),
	HP_AND_MAX("HP and max"),
	PERCENT("Percent"),
	HP_AND_PERCENT("HP and percent");

	private final String label;

	BarNumber(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
