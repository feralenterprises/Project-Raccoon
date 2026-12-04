# Dragon Slayer I facts · v0.1.0

PF-K05 records nine isolated factual fields for independent review. Seven are stated in upstream Quest Helper code and two are inferred from successive repair requirements. These are research data. No native observations or executable action contract are included.

| Fields | Source and evidence |
| --- | --- |
| Quest-point start gate and completion awards | The general requirement and reward methods give the threshold, QP award and exact Strength and Defence XP. XP uses whole XP, as expressed by this source. [Gate](https://github.com/Zoinkwiz/quest-helper/blob/077d2357b4bdecf3ac7960d8ae8f02e277e4954f/src/main/java/com/questhelper/helpers/quests/dragonslayer/DragonSlayer.java#L586-L590) · [Awards](https://github.com/Zoinkwiz/quest-helper/blob/077d2357b4bdecf3ac7960d8ae8f02e277e4954f/src/main/java/com/questhelper/helpers/quests/dragonslayer/DragonSlayer.java#L514-L525) |
| Purchase price and tool | The coin quantity is attached to the purchase step. The repair step uses a hammer family explicitly marked as reusable. Exact supported hammer variants are outside this record. [Items and price](https://github.com/Zoinkwiz/quest-helper/blob/077d2357b4bdecf3ac7960d8ae8f02e277e4954f/src/main/java/com/questhelper/helpers/quests/dragonslayer/DragonSlayer.java#L223-L230) · [Purchase and repair steps](https://github.com/Zoinkwiz/quest-helper/blob/077d2357b4bdecf3ac7960d8ae8f02e277e4954f/src/main/java/com/questhelper/helpers/quests/dragonslayer/DragonSlayer.java#L426-L439) |
| Per-patch materials | The successive repair requirements specify three, two and one planks, and ninety, sixty and thirty steel nails. The single-plank tier uses the item constructor default of one. Equal differences support one plank and thirty steel nails per patch as code-derived quantities. Actual server debits remain unobserved. [Repair tiers](https://github.com/Zoinkwiz/quest-helper/blob/077d2357b4bdecf3ac7960d8ae8f02e277e4954f/src/main/java/com/questhelper/helpers/quests/dragonslayer/DragonSlayer.java#L223-L229) · [Quantity default](https://github.com/Zoinkwiz/quest-helper/blob/077d2357b4bdecf3ac7960d8ae8f02e277e4954f/src/main/java/com/questhelper/requirements/item/ItemRequirement.java#L183-L186) |

## Remaining evidence gaps

- The helper groups repair supplies with the purchase step as preparation. This leaves the server's purchase-before-repair order and inventory enforcement unresolved.
- Free-world sawmill availability, its conditional access, fees and receipt effects need their own evidence.
- The repair tiers establish advisory quantities. Reliable observation of partial hull progress, when materials debit, and persistence across retries or session changes remain open.
- Sailing and wall access after a failed fight, and the effects of returning to Crandor, remain unresolved. No dependency between those states is encoded here.

## Provenance and verification

[facts.json](facts.json) pins the upstream commit, both code blobs, the license blob and exact line anchors for each field. The evidence is separate from the held Pathfinder donor catalog. The project-authored field selection and structure contain no Quest Helper code, walkthrough copy, artwork, source tables or catalog extract.

**Source notice:** Quest Helper, copyright 2020 Zoinkwiz. Its item requirement file also credits Trevor, copyright 2019. BSD 2-Clause terms and the upstream disclaimer are available at the pinned license and source headers. Preserve these notices and references if redistributing the facts file. [Quest Helper license and disclaimer](https://github.com/Zoinkwiz/quest-helper/blob/077d2357b4bdecf3ac7960d8ae8f02e277e4954f/LICENSE)

The source check verified three exact Git blob pins, nine fields and 15 evidence anchors. It checked integer units and the successive material differences. Four negative cases rejected an inflated plank quantity, a non-reusable tool, a missing evidence link and a false live-observation claim. The [PF-K04 provenance review](../../RIGHTS-REVIEW.md) still governs the held catalog. Runtime work and qualification remain gated.
