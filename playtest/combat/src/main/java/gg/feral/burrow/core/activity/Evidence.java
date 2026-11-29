package gg.feral.burrow.core.activity;

/** CA-BUILD-01: how strongly a Current Activity value is supported. Never upgrade a label on the way to the UI. */
public enum Evidence {
    /** Every contributing change was witnessed by TPT. */
    OBSERVED,
    /** A lower bound: at least one contributing change could not be verified or seen. */
    PARTIAL,
    /** Arithmetic projection from observed values (rates, time remaining). Not a measurement. */
    ESTIMATED,
    /** TPT has no trustworthy source right now. Render as a dash with the note, never as zero. */
    UNAVAILABLE,
    /** The value has no meaning here (for example time to next level at level 99). */
    NOT_APPLICABLE
}
