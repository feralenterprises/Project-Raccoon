# TPT Plugin Hub test launcher (development only)

Runs the plugin in a real RuneLite client the way the Plugin Hub loads it (developer mode, `-ea`).
Not part of the plugin; the Plugin Hub never builds this folder.

To use: copy the repository root's `src/main` into a folder next to these files (as `src/main`),
add the Gradle wrapper, then run `run-hub-test.cmd` (Windows, Java 11). `START-TPT-HUB-TEST.cmd`
unpacks a `tpt-hub-test.zip` of that folder first and then runs it.
