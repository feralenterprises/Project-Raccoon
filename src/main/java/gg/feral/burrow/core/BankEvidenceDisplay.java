package gg.feral.burrow.core;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Stable, timezone-unambiguous player-readable timestamp for saved scan evidence. */
public final class BankEvidenceDisplay {
    private static final DateTimeFormatter SCAN_TIME=DateTimeFormatter
        .ofPattern("uuuu-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);
    private BankEvidenceDisplay() {}
    public static String scanTime(long observedAtMillis) {
        return observedAtMillis>0?SCAN_TIME.format(Instant.ofEpochMilli(observedAtMillis)):"time unknown";
    }
}
