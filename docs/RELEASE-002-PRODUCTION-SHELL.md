# RELEASE-002 — Production shell handoff

The standalone `production/` project builds a Java 11 RuneLite plugin with a normal descriptor and toolbar lifecycle. It registers the Home route by explicit factory and mounts route components lazily on the Swing EDT. Its Home view reports that panel integration is pending. Accepted core implementation still lives in the existing playtest.

```sh
./gradlew -p production clean check stageHubSource
./gradlew -p production verifyHubJar -PhubJar=/path/to/final-hub.jar
```

- Local artifact: `production/build/libs/project-raccoon.jar`.
- Clean standard-build source root: `production/build/hub-source`. It contains the production sources, root `runelite-plugin.properties` and BSD license, with the license also in the resource tree for inclusion in the JAR. This is a staging directory for a later reviewed public release commit. The current monorepo root remains the developer project. The Hub supplies its own Gradle build for `build=standard`.
- The local gate checks the entire compressed JAR against **10,000,000 bytes** and verifies its entries, Java 11 bytecode, entry point, and included license. Use `verifyHubJar` on the actual Hub-built artifact as well, since the Hub replaces custom build tasks in standard mode. The gate rejects foreign namespaces, listed development and excluded-feature paths, and embedded executables/archives. Maintain the production source allowlist and inspect the archive inventory as features are added.
- The shell uses RuneLite’s normal toolbar API and static registration. Developer reflection, native bootstrap, process launching, profile traversal, fixture data and direct desktop/browser calls are outside the production source set.

## Remaining release blockers

1. After P0 acceptance, port or wire in the approved shared navigation, account capture and core panels. Preserve their behavior, scope isolation and responsiveness. Dispose mounted panel subscriptions and workers through the production lifecycle. Add approved routes at `ProductionRoutes.create()` using their existing IDs. Bandit AI, GIM Hub and Studio stay out of 1.0.
2. Stage cleared runtime assets and data with their applicable notices. Feed packaged resources through classpath streams, use RuneLite’s `LinkBrowser` for retained source links, and review persistence through the approved plugin-owned storage API. Replace unsupported API use during migration of those actual code paths.
3. Verify the integrated JAR size and bytecode with the current Hub packager, complete signed-in normal-client smoke tests, and prepare the eventual public release source and Hub marker for review.

[RELEASE-001 preflight](RELEASE-001-PLUGIN-HUB-PREFLIGHT.md) · [RuneLite standard-build submission guidance](https://github.com/runelite/plugin-hub#build-type)

## Verification

- The isolated Gradle build and clean source staging passed with Temurin 11.0.33, Gradle 8.10, and seven compile artifacts verified against the repository’s RuneLite 1.13.8 lock.
- The local shell JAR measured 5,523 bytes. SHA-256 `7fa80cd237af94bd7a64cf1655a02190113a7828514ec8b9ef5dce829053710e`.
- The staged source compiled with RuneLite’s standard build template and the locked local compile classpath. Its 5,523-byte JAR passed the same size and content gate. This was an offline template build without the Hub’s submission scanner.
- A headless Swing smoke test passed for the production descriptor, registered and missing route IDs, and lazy one-time mounting. The gate rejected a 10,000,001-byte JAR, a developer class path and Java 17 class bytecode. No signed-in RuneLite client was launched.
