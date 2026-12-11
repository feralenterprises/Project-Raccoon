# Operation Living Gielinor

The Phase II research host replaces Current Activity with an opt-in Zulrah study. Start from the research branch and follow the [playtest instructions](../../playtest/OWNER-INSTRUCTIONS.md). Append `--living-gielinor` to the launcher command. The launcher explicitly passes the research property and keeps its usual environment isolation. Use REVIEW for inspection on the login screen. In **Current Activity**, choose one of the three treatments and toggle scenery motion independently of the shell. The launch opens at 265 logical pixels with an icon rail. This route always shows demo data. The switch is off for ordinary launches.

The renderer takes detached model data on the client thread and rasterizes in a worker. The serpentine portrait frames the dominant connected body and head so the disconnected rear tail does not appear to float. The scenery uses original Java2D depth layers, the actual cache water sprite and an untextured projection of the Zulrah-area pillar. R02 rail destinations use native sprite groups and retain their original accessible names. The stage uses a visible-only, throttled subscription to the existing `AmbientClock`, with a separate static toggle and support for the shell's reduced-motion state.

## Reproducing the lab evidence

`StudyEvidence.java` is a development-only Swing harness. It uses the same stage, assets adapter contract and R02 shell. It supplies two sprite images and a posed mesh decoded with the pinned RuneLite cache tooling. A display server is required for the Swing window, hierarchy and keyboard checks. The owner-facing route uses RuneLite's installed cache instead.

Build the host with Temurin 11.0.33 and Gradle 8.10. Compile the harness with the host JAR, RuneLite `cache` classes at `8397ec7131ec029bef30ab8ae835b3eb3ebffd9a`, Guava, SLF4J, and Apache Commons Compress with Commons IO. The host JAR and cache tooling are separate classpath entries. The cache dependency is used by the harness only.

Fetch the following cache groups from the [OpenRS2 archive](https://archive.openrs2.org/api), scope `runescape`, cache ID `2796`. The group paths are relative to `https://archive.openrs2.org/caches/runescape/2796/archives/`. Store the inputs outside Git. Add the `pillar.dat` group and put these sprite groups under `phase2-sprites/<id>.dat` from archive 8:
`355, 3039, 778, 774, 776, 900, 835, 216, 1096, 782, 1196`.

| Local input | Group path | SHA-256 |
| --- | --- | --- |
| pillar.dat | 7/groups/5013.dat | 88ae17c8ff027aa640dbabd7fe701ec123a54ccec9d950c70e029a63deba98de |
| zulrah.dat | 7/groups/14408.dat | 3b4598db2481a37d7a0479835d81ececc94a88082bd0e7046a4b0342f51e6b31 |
| hitpoints.dat | 8/groups/203.dat | e48984492fc738431f0be5fdba6d4d639430d77bdb17b883c463363225f21011 |
| water.dat | 8/groups/470.dat | f33cc2888d770e26015f8d37837f2d61d3e64588222a43ac0c8a0a7a241f4448 |
| npcs.dat | 2/groups/9.dat | 54e2afe32c81ba90a8603875bd118f0f7567954b75bb66764f1349784c9f61b7 |
| sequences.dat | 2/groups/12.dat | e6ad3fd16f0fd8250e2bbb829fb3c44c8d786ea67d35665735095e26256fbc87 |
| configs-index.dat | 255/groups/2.dat | e60bc58e0824bcba3fa217eeb7c25dafbb5e6470ab7a3708a0b151a1c6cc90b4 |
| frames-index.dat | 255/groups/0.dat | 814dbd88f3292da14318716a28150285754fc03b959c31cd4fd63cbda2d84815 |
| idle-frames.dat | 0/groups/5698.dat | 325c71d2d045d5689e44cda554071eba04c4093445e467a6a29c0c8f1bcccd20 |
| idle-skeleton.dat | 1/groups/184.dat | 310c641b651c2491803126fb5a24e4d565cfd152a26ed9ccb4aaa81bf61a73b4 |

Run on a local display or Xvfb, with an evidence output folder outside the source tree. `LAB_CP` holds the compiled harness, host JAR and development dependencies.

```sh
java -Xmx256m -Dsun.java2d.xrender=false -Dsun.java2d.uiScale=1 -cp "$LAB_CP" \
  com.feralenterprises.raccoon.playtest.r02.panel.activity.living.StudyEvidence \
  "$CACHE_GROUPS" "$OUTPUT" 1 export
java -Xmx256m -Dsun.java2d.xrender=false -Dsun.java2d.uiScale=2 -cp "$LAB_CP" \
  com.feralenterprises.raccoon.playtest.r02.panel.activity.living.StudyEvidence \
  "$CACHE_GROUPS" "$OUTPUT" 2
for treatment in living chronicle authentic; do
  ffmpeg -framerate 15 -i "$OUTPUT/$treatment-frames/frame-%03d.png" \
    -vf 'scale=530:1080:flags=neighbor' -c:v libx264 -pix_fmt yuv420p "$OUTPUT/$treatment.mp4"
done
```

Each PNG is 265 logical pixels wide, including the 38 px rail. The X11 harness also exercises a true 2× device scale with the second command. The recordings come from successive Swing renders. For a matched Phase I lab comparison, use the harness and host JAR from the original Phase I tree and the same Java and display parameters. Jagex owns the game-derived assets. Keep raw groups and trial exports out of shipped packages.
