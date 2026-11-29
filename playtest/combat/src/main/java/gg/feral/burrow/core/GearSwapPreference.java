package gg.feral.burrow.core;

/** The two Outfitter ranking policies. Neither changes equipment legality or DPS formulas. */
public enum GearSwapPreference {
    BALANCED("Balanced"), AGGRESSIVE("Aggressive");
    private final String label;
    GearSwapPreference(String label){this.label=label;}
    @Override public String toString(){return label;}
}
