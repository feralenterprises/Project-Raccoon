# DT2 living map, refresh r2 (engine `dev/pathfinder-goals-r2`)

This is the same DT2 fact sheet as v0.2.0, rendered from the engine after the owner's response of 2026-12-06. v0.2.0 is unchanged.

What's new compared with the v0.2.0 render:

- **Merged facts.** Every quest in the tree now has its own items to bring, recommendations, fights and rewards (Quest Helper, BSD-2). DT2's curated sheet is merged with them: 32 facts are deduplicated, 14 requirements are confirmed by both sources, and conflicts are kept.
- **Route comparisons** in the dock: what each route still needs, XP to train, coins and secondary benefits. Time is explicitly not estimated.
- **Progressive disclosure.** Alternative-only routes, items with many routes, and other quests' rewards open on demand. "Expand all" reaches 894/894 nodes.
- **Numbers are PROVISIONAL here.** This render has no transport to the numeric authority. The engine-backed path is verified separately (`research/pathfinder-goals/reconcile`, 7/7).

All accounts are synthetic. This is the design lane only: nothing is activated, merged or bundled.
