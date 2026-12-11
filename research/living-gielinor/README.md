# Operation Living Gielinor

The research branch adds an opt-in Zulrah study to Current Activity in the native R02 playtest host. Start from the branch and follow the ordinary [playtest instructions](../../playtest/OWNER-INSTRUCTIONS.md). Use REVIEW and keep the account signed out. Set `JAVA_TOOL_OPTIONS=-Draccoon.livingGielinor=true` for the launch process. Open **Raccoon R02 playtest → Current Activity**. In a profile with sidebar width controls, use 265 px total and icon-rail navigation to match the target geometry. The switch is for this experiment. Normal hosts select the ordinary account-backed panel when the property is absent.

The renderer reads a small, fixed set of assets through RuneLite 1.13.8, snapshots the mesh on the client thread, and rasterizes on a worker. It composes an original scene in a 224 × 247 logical buffer and repaints the stage at about 15 Hz while showing. The demonstration values are fixtures. The model may fall back to its bind pose when its idle sequence is unavailable, and the text shows when the mesh is unavailable.

## Reproducing the lab evidence

`StudyEvidence.java` is a development-only Swing harness. It uses the same stage, assets adapter contract and R02 shell. It supplies two sprite images and a posed mesh decoded with the pinned RuneLite cache tooling. A display server is required for the Swing window, hierarchy and keyboard checks. The owner-facing route uses RuneLite's installed cache instead.

Build the host with Temurin 11.0.33 and Gradle 8.10. Compile the harness with the host JAR, RuneLite `cache` classes at `8397ec7131ec029bef30ab8ae835b3eb3ebffd9a`, Guava, SLF4J, and Apache Commons Compress with Commons IO. The host JAR and cache tooling are separate classpath entries. The cache dependency is used by the harness only.

Fetch the following cache groups from the [OpenRS2 archive](https://archive.openrs2.org/api), scope `runescape`, cache ID `2796`. The group paths are relative to `https://archive.openrs2.org/caches/runescape/2796/archives/`. Store the inputs outside Git.

| Local input | Group path | SHA-256 |
| --- | --- | --- |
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
ffmpeg -framerate 15 -i "$OUTPUT/frames/frame-%03d.png" \
  -vf 'scale=530:1080:flags=neighbor' -c:v libx264 -pix_fmt yuv420p "$OUTPUT/Living-Gielinor-Zulrah.mp4"
```

The PNG export includes actual logical sidebar widths and fractional paint-transform samples. The two processes exercise actual device transforms of 1× and 2× on X11. The animation clip is assembled from successive live Swing renders. The software compositor, instrumentation and rendering remain entirely local. Jagex owns the game-derived assets. Keep the raw inputs and experimental layer exports out of shipped packages.
