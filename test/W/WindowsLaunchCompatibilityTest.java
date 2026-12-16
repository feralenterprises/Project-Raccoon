import java.nio.file.Files;
import java.nio.file.Path;

/** Protect the one-click Windows entry from dropping the existing STABILITY-002 JVM options. */
public final class WindowsLaunchCompatibilityTest {
    public static void main(String[] args) throws Exception {
        Path launcher = Path.of("playtest", "Start-OwnerPlaytest.ps1");
        String script = Files.readString(launcher);
        check(script.contains("$compat = @('-Dsun.java2d.d3d=false', '-Dsun.java2d.opengl=false')"),
            "the Windows Java2D compatibility options must be defined together");
        check(script.contains("& $java @compat -ea '-Djava.awt.headless=true' -cp $cp $entry --check"),
            "preflight must exercise the compatibility options");
        check(script.contains("& $java @compat -ea -Xmx1024m -Xss2m -XX:CompileThreshold=1500 -cp $cp $entry"),
            "live startup must use the same compatibility options");
        check(!script.contains("-Dsun.java2d.d3d=true") && !script.contains("-Dsun.java2d.opengl=true"),
            "conflicting Java2D hardware acceleration options");
        System.out.println("WindowsLaunchCompatibilityTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
