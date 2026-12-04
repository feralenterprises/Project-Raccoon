# PF-K02 · v0.1.0 redistribution review

Reviewed December 3, 2026 Pacific against archive SHA-256 `26a0ab439c3b8a9e8ac3e09e88880046ac8f085af0f0026520b781fa6a92c880` and GitHub intake `6015d744c26a10df0f09999e6b15b0dcd84edc45`. Scope is publication review. Firemaking received detailed provenance review. The other packages received file-level inventory and dependency checks.

**Disposition:** Publish this project-authored review and its receipt. Keep all existing catalog bytes and private donor material in their authorized custody. The archive's mixed provenance leaves the 74-record Firemaking file uncleared for BSD distribution.

## Firemaking provenance

| Field group | Evidence | Disposition |
| --- | --- | --- |
| Pathfinder action identifiers, evidence gates, record shapes and program control semantics | The project defines the schema and makes its own planning and host-evidence decisions. The existing public validator and compatibility probe show this project-authored structure. | Project-owned tooling and synthetic assertions remain public. Any future standalone schema publication needs its own identified file and source record. |
| Discrete mechanics such as an item ID, a required level or an XP award | Individual factual values may be recorded independently. Here all 74 actions carry Wiki source references. Four representative row families identify provenance: normal burn and maple burn cite skill and item pages, campfire cites its method page, and Wintertodt completion cites the encounter and reward sources. The source pins confirm the cited article bytes. | Facts-only publication candidate in a subsequent approved pass. Record independent observation or an authorized source for each included fact and use a project-selected scope and ordering. The existing rows lack a separate independent source chain. |
| Source-aligned tables, rate and timing coverage, resource mappings, descriptive notes and conditions | The validator compares sixteen burn level and XP pairs with the Wiki's table. There are 70 records with notes. Per-action sources attach to the entire record, including notes and structured conditions, rather than tagging each field's source and transformation. The private source manifest has 44 direct Firemaking revision IDs, all after the fork and all marked `PENDING_RESEARCH_B`. | Hold the combined file. Normalizing reference tables into JSON leaves the source of their selection, coverage and any retained expression relevant. The review establishes adaptation exposure for the file, with individual prose and original authorship still unresolved. |
| Public reference metadata | A name, stable revision URL, revision ID, timestamp and digest identify a source. A factual pin supports checking a mechanically verified value. | A small source bibliography can accompany approved documentation. The existing full source and resource indexes stay with the private intake because they reconstruct its source relationships and cover all four skills. |

## Terms and attribution

- Weird Gloop's default for OSRS Wiki article revisions at or after October 1, 2018 is **CC BY-NC-SA 3.0**, subject to page-specific or inherited terms. Pre-fork revisions follow the publisher's separate BY-SA rule. The documented waiver of the commercial restriction applies to Jagex's use. All 44 pinned Firemaking page footers and the Wiki's MediaWiki `rightsinfo` report CC BY-NC-SA 3.0. Article-level permission can still vary for separately credited third-party material. [Weird Gloop licensing](https://meta.weirdgloop.org/w/Licensing) · [Wiki media policy](https://oldschool.runescape.wiki/w/RuneScape:Images_and_media_policy)
- A distribution relying on CC BY-NC-SA 3.0 needs compliant noncommercial use, retained copyright and license notices, attribution, a license copy or link in each distribution, and the required ShareAlike terms on covered adaptations. Identify the modification or structured conversion. The site accepts stable article links for author attribution where the required credit is preserved. For a future reviewed distribution, record each title and pinned revision, identify contributors or the credited page, preserve original notices or separately licensed material, and state the changes and the applicable license. The repository's BSD notice continues to cover project-owned code. A BSD notice alone cannot convey the rights for a covered Wiki adaptation. [Legal code §§3–4](https://creativecommons.org/licenses/by-nc-sa/3.0/legalcode) · [Weird Gloop attribution](https://meta.weirdgloop.org/w/Licensing#Using_wiki_content)
- U.S. compilation copyright can cover original selection, coordination or arrangement, while individual facts are outside that compilation protection. Where applicable, database rights warrant a separate assessment of extraction or reuse. The present review makes no determination about the existence or extent of rights in this source database. For a standalone facts-only candidate, retain field-level origin and compare its scope and arrangement against the referenced compilations before marking it ready. [U.S. Copyright Office Circular 14](https://www.copyright.gov/circs/circ14.pdf) · [UK government database-rights guidance](https://www.gov.uk/government/publications/knowledge-asset-management-kam-hub/kam-guide-intellectual-property-management)

## Original file dispositions

Exact original paths and digests are pinned by [the publication inventory](PUBLICATION.md) and [the recovered file manifest](RECOVERED-SHA256SUMS.txt). This review changes no original file status.

| File | Disposition | Reason |
| --- | --- | --- |
| `COMPATIBILITY.md` | Public at PF-K01 | Project-authored interface findings and test scope. |
| `COVERAGE.md` | Keep private | Source-backed mechanic summaries travel with the mixed-provenance intake. |
| `RECOVERY.md` | Keep private | Private donor and handback references. |
| `START-HERE.md` | Keep original private | Original links assume the private dataset. Public reproduction guidance is in README. |
| `SHA256SUMS.txt` | Keep original with archive | The public subset has its own exact-file manifest. |
| `catalog/firemaking.json` | Hold | 74 actions and 44 direct Wiki revision IDs. Mixed facts, project fields and source-associated coverage and notes. |
| `catalog/herblore.json` | Hold | 115 actions and 84 direct Wiki revision IDs. Detailed origin review remains open. |
| `catalog/construction.json` | Hold | 49 actions and 36 direct Wiki revision IDs. Detailed origin review remains open. |
| `catalog/thieving.json` | Hold | 13 actions and 14 direct Wiki revision IDs. Detailed origin review remains open. |
| `catalog/resources.json` | Hold | 284 resources share item and source indexes with the four intake files. An isolated independently sourced subset needs its own manifest. |
| `catalog/sources.json` | Hold | 192 private intake source records retain the pending review state. |
| `catalog/recovery.json` | Keep private | Full donor and private archive history. Public revision pins are already cited in the publication inventory. |
| `evidence/pf01-probe.json` | Public at PF-K01 | Project-authored outputs for synthetic compatibility assertions. |
| `evidence/validation.txt` | Public at PF-K01 | Project-authored aggregate check results. |
| `tools/probe_engine.py` | Public at PF-K01 | Project-owned compatibility tooling. It loads an authorized catalog and JAR locally. |
| `tools/validate.py` | Public at PF-K01 | Project-owned validation tooling. Online source verification checks hashes in memory. |

Source verification ran the existing validator with `--verify-source-bytes`, re-fetched all 192 pinned revisions and matched their hashes. The Firemaking footer check fetched each distinct action `sourceIds` permalink from the original source manifest and checked the license link under `footer-info-copyright`. Archived catalog invariants passed for 251 records and 284 resources. These checks establish source integrity and candidate-data behavior. The separate decisions on rights clearance, independent DS1 qualification and numeric contract approval remain open.
