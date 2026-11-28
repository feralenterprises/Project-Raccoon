# Raccoon skins (`raccoon-skin/1`)

A skin changes how Project Raccoon **looks** and nothing else. Destinations, their order, navigation, data, game logic and
account state are identical in every skin. Skins are **data only**: a `skin.json` manifest plus PNG files. They cannot
contain code. Two built-in skins demonstrate the system on the same panels:

| Skin | id | What it is |
|---|---|---|
| Classic Burrow | `classic-burrow` | The approved R02 look. The default and the final fallback for everything. |
| Ashen Burrow | `ashen-burrow` | Basalt, blackened iron, ash paper and ember light. `src/r02/resources/raccoon/r02/skins/ashen-burrow/skin.json` |

Players choose a skin under **Settings → Interface → Appearance → Skin**. The change is immediate and is remembered.

## Fallback

Every value a skin does not set comes from its `parent` (default `classic-burrow`), and finally from Classic Burrow.
A skin can therefore be as small as one colour. An unknown or removed skin id falls back to Classic Burrow.
A missing parent ends the chain at Classic Burrow. Art that is still loading is never replaced by a skin's filter result.

## The LEGO blocks

### 1. `ink`: recolour the approved colours

Every colour in the interface is written once as its approved R02 value and resolved through the active skin when it is
painted: shell, components, panel code and data-driven backgrounds. Alpha is never changed.

```json
"ink": {
  "map":   { "#c9a25a": "#e07a3a" },
  "rules": [
    { "when": { "hue": [62, 165] }, "keep": true },
    { "when": { "light": [0, 0.3] }, "hue": 18, "satScale": 0.42, "lightScale": 0.8 }
  ]
}
```

- `map` replaces exact approved colours (opaque `#rrggbb` or `rgb()`). It is checked first.
- `rules` apply in order. The first matching rule wins, and a colour no rule matches is unchanged.
- Conditions are `hue` in degrees (ranges may wrap, e.g. `[350, 14]`), and `sat` and `light`, each 0–1.
- Operations: `keep`, `hue`, `hueShift`, `sat`, `satScale`, `light`, `lightScale`, `lightMin`, `lightMax`.
- `environmentInk` uses the same form for boss and activity scene colours. Its default is unchanged.

### 2. `blocks`: restyle a component, property by property

Only the properties you list change. Values are CSS, checked when the skin loads:

- `background-image`, `background-size`, `background-position`, `background-repeat`, `background-color`.
  Backgrounds support linear and radial gradients and `asset:<art name>` textures.
- `border`, `box-shadow`, `border-radius` (a number), `color`, `text-shadow`.
- `decorations` (`inherit` | `none`).

| Block id | What it paints |
|---|---|
| `brackets` | Card corner brackets |
| `button-filter` | Filter chip |
| `button-filter-pressed` | Filter chip, on |
| `button-primary` | Primary call-to-action button |
| `button-text` | Text action |
| `card` | Section card |
| `card-rule` | Card top rule |
| `dot-live` | Footnote status dot: live |
| `dot-offline` | Footnote status dot: offline/demo |
| `ff-card` | Feral Files card |
| `field` | Text field |
| `footnote` | Status footnote bar |
| `head-parchment` | Feature section head (paper ribbon) |
| `head-parchment-sheen` | Feature head sheen |
| `head-timber` | Section head (plank) |
| `head-timber-sheen` | Section head sheen |
| `head-timber-wood` | Section head wood layer |
| `header` | Top header bar (title, Back, Settings) |
| `header-button` | Back / Settings button face (components) |
| `header-icon` | Back / Settings button face (shell) |
| `header-rule` | Header bottom rule |
| `meter-fill` | Progress fill |
| `meter-track` | Progress track |
| `r02-action` | Row action button |
| `r02-action-on` | Row action button, on |
| `rail` | Navigation rail background (38 px strip) |
| `rail-active` | Selected destination frame |
| `rail-hover` | Hovered destination frame |
| `rail-tick` | Selected destination tick mark |
| `select` | Drop-down |
| `tab` | Tab |
| `tab-selected` | Tab, selected |

### 3. `art`: replace or treat individual art

Keys are an art name, or a pattern with `*`. An exact name beats a pattern. Each entry takes one of these forms:

- `{"file": "art/x.png"}` uses your own PNG.
- `{"from": "<other art name>"}` reuses another approved image.
- Either form can add `"filter": {...}`. Filter fields: `hueRotate`, `saturate`, `brightness`, `contrast`, `tint`, `tintAmount`, `opacity`.

The approved art names the plugin ships are listed below. The full list, with sources, is in
`docs/ASSET-PROVENANCE.json` and `src/r02/resources/raccoon/r02/art/art-index.json`.

| Category | Count | Examples |
|---|---|---|
| custom-art | 54 | `PR-002_armored_knight`, `PR-003_woodland_ranger`, `PR-004_arcane_mage`, `PR-005_blacksmith`, `PR-006_sailor`, `PR-007_farmer` … |
| environment-art | 30 | `arena-arch`, `arena-ash-earth`, `arena-bare-rock`, `arena-bare-rubble`, `arena-bear-cave`, `arena-bear-rock` … |
| scene-art | 1 | `m-entrance` |

**Navigation icon slots.** The slots are `nav-home`, `nav-pathfinder`, `nav-outfit`, `nav-activity`, `nav-files`,
`nav-bank`, `nav-quests`, `nav-chronicle`, `nav-bounties`, `nav-friends`, `nav-capture` and `nav-xpstash`.
- **Form:** `{"file": "art/<name>.png"}`, at most 64×64 and drawn at 30×30.
- **What a skin changes:** only the artwork. Destination ids, their order, labels, tooltips and what a button does are fixed.
- **Built-in skins:** Classic Burrow and Ashen Burrow supply none, so the 12 approved icons stay.
- **Missing slots:** any slot a skin leaves out shows the approved icon.

**Protected, never replaceable or filterable:**
- authentic OSRS sprites (`sprite-*`)
- item, pet and skill images (`item-*`, `scene-*`, `dagannoth-*`, `skill-*`)
- boss and bounty portraits (`portrait-*`, `bounty-*`)
- the approved navigation art itself (`rail-*`)

These cannot be substituted with something misleading. Use the `nav-*` slots for navigation artwork.

### 4. `backdrops`: the page behind each destination

Keys are route ids (`activity, bank, bounties, capture, chronicle, files, friends, home, outfit, pathfinder, profile, quests, settings, tools, xpstash`) or `*` for all of them. `mode` is `replace` (the default) or `overlay`,
which paints over the approved background. The value is a background layer stack, as for blocks.

## Package rules (enforced when loading)

**Files**
- Allowed: `skin.json`, PNGs under `art/`, and `README`, `LICENSE` or `NOTICE` text.
- Any other file refuses the whole package: class, jar, script, HTML, SVG, font, executable or link.

**Limits**
- The whole package: at most 2,000,000 bytes and 80 files.
- Each PNG: at most 512 KiB and 1024×1024 px. Dimensions are checked from the header before decoding.

**Paths**
- No `..`, absolute paths, backslashes or colons.

**Manifest**
- Unknown manifest keys, unknown block ids, unknown navigation slots and bad CSS are refused, with a message naming the field.
- `id` must be 2–40 characters of `a-z`, `0-9` or `-`. Built-in ids are reserved.

**Where packages go:** community skins are found as folders or ZIPs in the plugin profile's `raccoon-skins` folder.
A refused package is never shown and does not affect any other skin.

## Versioning

`schema` is `raccoon-skin/1`. A future schema version will be added alongside it, never silently reinterpreted.
A skin's own `version` is free text for its author.

## Template

`docs/skin-template/` holds a complete minimal skin: one colour, one block, one art treatment, one navigation icon and
a backdrop overlay. Copy the folder, change `id` and `name`, and zip it, or drop the folder into `raccoon-skins`.
