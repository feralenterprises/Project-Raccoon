# RELEASE-003 — TPT Plugin Hub integration

Owner authorized Plugin Hub work after the v1.0.0 source release. Baseline: 657df1e8021f20b5870cc8bdbead4216d00c585e, integrated CI [49046570951](https://github.com/feralenterprises/Project-Raccoon/actions/runs/49046570951) (5/5). Preserve the source release tag and main. Existing fork: https://github.com/feralenterprises/plugin-hub.

## Submission status: BLOCKED — not yet submitted

The root build makes the UI framework, not an installable TPT plugin. The production project carried forward from #16 is a shell, not a replacement for the 12-panel native build. Do not create a Hub marker pointing at the source release or this incomplete shell.

### Static catalog checkpoint

`StaticLaneRegistration.bundled` loads the native route factories through classpath streams. The local staging tool
verifies the pinned Lane Inputs archive and copies a defined set of catalog files and fields into a fresh directory.
Saved records, account observations, bank quantities, Bounties demo rows, the frozen HTML, test fixtures and sprite
dumps are outside the staged set. The production asset review still needs to establish redistribution rights and
notices for the retained facts, text and original art. Review staging output locally before any release-resource
commit. The output currently contains data only. Where art is absent, the bundled panel path uses existing fallbacks,
including RuneLite item images when supplied by the host.

```sh
python3 production/tools/stage-catalogs.py /path/to/lane-inputs.zip production/build/catalog-review
jar --create --file production/build/catalog-review.jar -C production/build/catalog-review .
./gradlew bundledCatalogSmoke -PcatalogJar="$PWD/production/build/catalog-review.jar"
```

The smoke test opens all 15 registered routes, including utility destinations, in headless Swing. The test starts
with a synthetic account key and empty account evidence. It qualifies catalog loading and panel mounting independently
of the dev archive, and leaves signed-in observations and production startup to the integrated release tests.

### Acceptance gates

- [ ] Normal RuneLite plugin lifecycle: integrate the existing native observation and account-scoped engines with explicit registrations, no reflective discovery, developer mode, launcher, private profile or simulated-account dependency.
- [ ] Preserve the 12 current rail panels and Settings, including PVP-001 and owner-approved Best in Bank changes. Keep read-only/manual controls; review PvP and bank APIs against current Hub rules.
- [ ] Inventory and clear all required runtime resources, including private review/lane/art inputs. Use classpath resources, native cache sprites, and retain donor notices. Do not publish private owner data or test packages.
- [ ] Review external links and local persistence for approved RuneLite APIs. No account leakage across logout, switch or restart.
- [ ] Stage a public standard-layout source root with root runelite-plugin.properties, BSD license, normal entry point, support README and cleared resources. Use the Hub packager and measure the entire integrated JAR under 10,000,000 bytes; record SHA-256 and exact source commit.
- [ ] Verify the staged production build in normal signed-in RuneLite; independently review source and Hub compliance.
- [ ] Create `plugins/trash-panda-tracker` in the existing Hub fork with the actual public production source URL and full verified commit SHA. Open one upstream pull request to runelite/plugin-hub and follow its checks/reviewer feedback.

References: [official Hub guide](https://github.com/runelite/plugin-hub#submitting-a-plugin), [preflight](RELEASE-001-PLUGIN-HUB-PREFLIGHT.md), [shell handoff](RELEASE-002-PRODUCTION-SHELL.md).

The source release CI proves the development candidate, not production packaging or Hub approval. Missing evidence stays open. No main or playtest changes in this integration branch.
