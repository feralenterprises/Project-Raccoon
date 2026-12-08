# Asset and rendering audit · PERF-D10

| Chronicle publish condition | Median EDT wall | p95 | Cumulative EDT CPU (12) | Allocation/op | GC count change |
|---|---:|---:|---:|---:|---:|
| Authentic | 160.148 ms | 175.585 ms | 1,841 ms | 65,195 KiB | 13 |
| Portraits ablated | 10.664 ms | 15.514 ms | 124 ms | 2,738 KiB | 1 |
| Portraits and style images ablated | 4.603 ms | 8.435 ms | 59 ms | 725 KiB | 0 |
| Authentic repeat | 154.988 ms | 193.649 ms | 1,820 ms | 65,168 KiB | 13 |

On this fixture, the portrait path explains roughly 149 ms and 61 MiB per identical publication by differential measurement. Style media plus associated rebuild accounts for another ~6 ms and ~2 MiB. Ablation includes condition-dependent row/component work. Historical JFR traced `Image.getScaledInstance`/software scaling under row rebuild, and the tests do not split the remaining cost between constructor and layout. Preserve approved portraits, style marks, dimensions, accessibility and theme. Reuse a rendered derivative keyed by source identity and effective pixel size, and stop unnecessary row replacement upstream.

| Width | 1× paint median | 1.5× | 2× |
|---:|---:|---:|---:|
| 225 | 4.303 ms | 5.448 ms | 8.589 ms |
| 263 | 2.504 ms | 4.341 ms | 7.270 ms |
| 280 | 2.361 ms | 5.455 ms | 6.784 ms |
| 350 | 2.499 ms | 5.576 ms | 8.736 ms |

Eight software paints per cell of an already-mounted Chronicle, with the same test image height. Device scale is a graphics transform, not a native Windows monitor transition. Maximum 16.142 ms at 225/2×. These costs are separate from publication and omit desktop compositor/GPU, actual viewport clipping and focus.

| Pipeline | Fetch/decode, render and lifetime |
|---|---|
| Frozen assets, backgrounds, theme and dynamic art | Package and lane verification occur at startup. Shell art has a separate archive/cache and background decoder. Owner-approved images and fallback variants remain authoritative. Mount can request broad art preload. A decoded source image is distinct from scaled or composed derivatives. Window and viewport paint rates need native recording. |
| Boss portraits and combat style sprites | Chronicle row refresh scales images when building rows. Offscreen visual ablation isolates the dominant path above. |
| Raccoon artwork and sidebar | Shell art index and native-by-name sprite adapter feed navigation and room art. Test monitor transitions, focus and sidebar collapse with production art. |
| OSRS sprites and gear/item icons | Native SpriteManager and ItemManager supply client images asynchronously. Asset key separates annotated icons and exact quantities. Plain quantity pressure reproduced at the delegate boundary. Verify sprite archive/file identity and quantity variant semantics before changing keys. |
| Pathfinder and other maps | Graph/model constructs map nodes and markers; item icons come from the same native asset seam where allowed. Worker/model costs are in Wave 02. First mount and visible map clipping are separate from image cache behavior. |

[HostLifecycle.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/HostLifecycle.java#L383-L408) · [ArtCache.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/main/java/com/feralenterprises/raccoon/ui/r02/art/ArtCache.java#L29-L100) · [NativeAssets.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/NativeAssets.java#L25-L104) · [Paint receipt](raw/assets.txt) · [Wave 01 attribution](../discovery-wave-01/MEASURED-BASELINES.md)

Independent replay recorded 112–115 ms authentic and 26.107 ms portrait-ablated medians. Allocation still measured about 65,200 vs 2,738 KiB/op. The repeat paint maximum was 19.258 ms. This wider wall-time spread supports paired attribution and a structural scaling guard. [Repeat receipt](raw/repeat/assets.txt)
