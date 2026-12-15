# Play Trash Panda Tracker on Windows

Close all RuneLite and developer client windows. Jagex Launcher can stay open.
In GitHub Desktop select test/r02-windows-playtest, fetch and pull, then use Show in Explorer.
Double-click PLAY-RACCOON.cmd normally. The first run may download a private Temurin 11 JDK
and RuneLite dependencies to RaccoonPlaytest in your user folder. Each launch compiles the
current source into a new temporary directory and verifies the plugin before starting RuneLite.

Use the usual RuneLite Jagex Accounts sidebar if sign-in is needed. This is the regular
RuneLite user profile. The launcher never reads or replaces your credentials, plugins,
or player files. Changes made in RuneLite and during gameplay persist normally.
If you already see another copy of Trash Panda Tracker, stop before playing and report it.
Close RuneLite normally before pulling a new build. If a check fails, copy the first error
without any account details. Never discard local changes to resolve a pull conflict.

For diagnostics, PLAY-RACCOON.cmd --check runs build and registration checks only.
