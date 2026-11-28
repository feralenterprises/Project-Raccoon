package pf;

import java.util.List;

/** The same expectation is used against the original red path and the engine green path. */
public final class MembershipGuard {
    private MembershipGuard() {}

    public static void verify(List<String> selectedActions) {
        if (selectedActions.contains("opt:plank-members-spawn"))
            throw new AssertionError("MEM-UNKNOWN-PREFERRED: unverified membership selected the member-only plank method");
    }
}
