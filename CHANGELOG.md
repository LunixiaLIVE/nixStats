# nixStats Changelog

A configurable statistics sidebar HUD.
Client-side only.

Format based on [Keep a Changelog](https://keepachangelog.com/); versioning per [SemVer](https://semver.org/).

## [1.4.4] - 2026-12-28

### Added
- Minecraft **26.4** support (Fabric + NeoForge).
- Split config window: stat picker (left), config panel (middle), live preview (right). Clicking a stat in the picker adds it to the list.
- Totals, summed from existing per-item stats (nothing new is counted or saved):
  - Mined, Used, Crafted, Broken, Picked Up, Dropped: an "Add ... (total)" button at the top of each Items category.
  - Distance: top row of General: Distances.
  - Killed By Mobs, Killed By Players, Non-Mob Deaths: top of Mobs: Killed By. The three add up to Deaths.
- K/D ratios on the Special page:
  - PVE K/D = Mob Kills / deaths to mobs.
  - PVP K/D = Player Kills / deaths to players.
  - Overall K/D = all kills / all Deaths.
  - Two decimals; with no deaths the value is the kill count.
- Combo rows: the **+** button on a row adds more blocks/items/mobs/General stats of the same category. The value is their sum; the icon cycles through the members once a second; the label reads "first member +N". Time stats can't be combined.
- Rename: the pencil button gives any row a custom name. Custom names show in every Names mode. An empty name goes back to the automatic one.
- Session mode:
  - A session starts on joining a world or server.
  - Session value = current value minus the value at session start. Works for single stats, totals, combos and K/D.
  - Per-row **H/T/S** button: follow the hotkey, always Total, always Session.
  - New keybinds (unbound by default): **Total / Session view**, **Reset session**.
  - The HUD title shows "(Session)" while the hotkey view is on Session.

### Changed
- The "+ Add Stat" button is gone; the picker pane replaces it.
- The config window scales to fit both width and height. The preview shrinks to fit the space it has.
- Picker page 1 is named **Special** and holds the Phantom Timer and the K/D ratios.
- Picker: the Crafted tab lists every item, search matches the shown name, and columns scale with the window.
- Draggable scrollbars in the config window.
- **Esc** in the config window works like **Cancel**.
- Singleplayer reads stats the same way as a server.
- Lowest Sync setting is 1 second.
- Controls category renamed to **nixStats Config**.
- The mod's website link now goes to the nixStats repo.

### Fixed
- The HUD stays on screen after a resize or scale change.
- Rows no longer spill past the frame's bottom border at some scales.
- Text with zero opacity no longer disappears in the config window.
- An unreadable `nixstats.json` is kept as `nixstats.json.<date_time>.bad` instead of being overwritten.
- Out-of-range config values are fixed on load.

### Notes
- Session mode doesn't apply to the phantom timer, Time Since Death / Rest, or advancements.
- A death is credited to a player or mob only if they hurt you shortly before you died. Other deaths (lava, falls, traps) count in Non-Mob Deaths and Overall K/D.

### Requirements
- **Java 25**, Minecraft 26.4.x. Client-side; Fabric also needs Fabric API. Minecraft 26.1 to 26.3 stay on nixStats 1.4.3.

## [1.4.3] - 2026-09-23

Minecraft 26.3 support, shipped as one jar for every 26.x release so far.

### Added
- Minecraft **26.3** support.

### Changed
- **One jar for Minecraft 26.1 through 26.3** (26.1, 26.1.1, 26.1.2, 26.2 and 26.3) on both Fabric and NeoForge, replacing the separate 26.1.x and 26.2.x jars. 26.3 renamed several things nixStats reads, so each of those now goes through a form that is the same on every 26.x release; you don't pick between jars any more.
- The jar is now named `_MC-26.1-3`, and the code lives on the `multi_26.1-3` branch (`multi_26.1` and `multi_26.2` are retired).
- The stat picker's item-name tooltip is now drawn by Minecraft's standard tooltip layer. Same text; it sits on top of everything else on screen.

### Fixed
- The keybind category in **Options > Controls** showed as the raw key `key.category.nixstats.config`; it now reads **NixStats Config**.

### Requirements
- **Java 25**, Minecraft 26.1 to 26.3. Client-side; Fabric also needs Fabric API for your Minecraft version.

## [1.4.2] - 2026-08-16

Three-state name display, per-column width controls, and abbreviated values.

### Added
- **Show Names / Show Abbrev / Show None**: the config screen's name button now cycles three states instead of two, and its caption always reads the mode in effect. **Show Names** draws the full label (*Stone Mined*), **Show Abbrev** keeps only the action (*Mined*), and **Show None** drops the label entirely so a row is just its icon and its number. Under Show None the same block listed under several categories is indistinguishable; that ambiguity is intended, and the icon plus the count is the point.
- **Per-column width controls**: the single `Pad` spinner became three, and the icon gap became adjustable: **IGap** (icon to label), **LPad** (label column) and **VPad** (value column), each `0` to `20`. Columns still auto-fit their content; these tune the breathing room around it.
- **ECol**: the width the middle column takes when *no* row populates it, `0` to `20`, default `0`. With every row shedding its name under Show None, the column now collapses completely and the icons sit against the numbers. As soon as one row keeps a label (a Phantom or advancement row), the column auto-fits that instead and ECol is ignored.

- **Abbreviate values**: a `Values: Full` / `Values: Short` toggle beside the name button shortens large counts to `1.5K` / `2.3M` / `1.1B`, and the value column narrows to match. Off by default. It only applies where the number shown *is* the raw count: distances, times, the phantom clock, advancement progress and tenths-formatted damage stats all keep the format Minecraft gave them. Counts truncate rather than round, so a counter never reads higher than it is: 999,999 shows as `999.9K`, not `1M`.

### Changed
- The sidebar's minimum width is now sized to its **title bar** rather than a flat 80px. The old floor was wider than a fully collapsed HUD, so an emptied label column made no visible difference. A HUD whose content computes narrower than 80px will now render narrower than it did before; the title can still never clip.
- The config screen's spinners are regrouped into a row of six sizing controls (Scale / Text / IGap / LPad / VPad / ECol) and a row of four (Sync / Warn / Crit / Opac). Same two rows as before; nothing moved vertically.

### Notes
- **Your existing config migrates automatically on first launch.** `colPad` seeds both `labelPad` and `valuePad`, so every HUD keeps exactly the width it had; `iconGap` takes the 3 that used to be hard-coded. 1.4.1's `hideStatNames` becomes `statNameMode`: `true` maps to `Show Abbrev`, `false` to `Show Names`. Both old keys are dropped from `nixstats.json` on the next save.
- Display only, as before: nothing about what is tracked, read, or saved changes.

### Requirements
- **Java 25**, Minecraft 26.2.x. Client-side; Fabric also needs Fabric API.

## [1.4.1] - 2026-08-15

A Names toggle that hides block/item/mob names to keep the HUD narrow.

### Added
- **Names toggle**: a `Names: On` / `Names: Off` button in the config screen hides the block/item/mob name on each HUD row, leaving only the action (*Mined*, *Used*, *Crafted*, *Broken*, *Picked Up*, *Dropped*, *Killed*, *Killed By*). The row's icon still identifies what is being counted, and the sidebar narrows to match. Stored as `hideStatNames` (default `false`) and reflected in the config screen's live preview.

### Notes
- Display only: nothing about what is tracked, read, or saved changes, and switching the toggle back restores the full names.
- Rows whose icon cannot identify them on its own always keep their full label: General stats (they share one generic icon), advancements, and the phantom timer. Those can still set the sidebar's width.

### Requirements
- **Java 25**, Minecraft 26.2.x. Client-side; Fabric also needs Fabric API.

## [1.3.1] - 2026-07-31

Advancement tracking, HUD show/hide, and opacity.

### Added
- **Advancement tracking**: a grand total across all namespaces, per-namespace totals (vanilla, a datapack, or a mod), and individual advancements with live `X/Y` criteria progress (✓ when complete). Browse them in a collapsible, searchable per-namespace tree; datapack and modded advancements are included automatically.
- **Show / Hide HUD** keybind: toggles the whole sidebar (unbound by default; persists across sessions).
- **HUD opacity** control (0% to 100%) in the config screen; text and icons stay fully opaque.
- Proper display names for the keybinds in Controls.

### Fixed
- Config-screen arrows (spinners, row reorder, remove) now render crisply on every Minecraft version (drawn as pixels instead of font glyphs).

### Requirements
- **Java 25**, Minecraft 26.2.x. Client-side; Fabric also needs Fabric API.

## [1.2.4] - 2026-07-28

Metadata and packaging polish. No gameplay changes.

### Added
- **Website link** in the mod list (Mod Menu / NeoForge mods screen) pointing to the mod-suite hub.

### Changed
- Renamed the combined output jar from `-universal` to `-multi` for consistent naming.
- Corrected a broken source-repository link in the mod metadata.

### Requirements
- **Java 25**, Minecraft 26.2.x. Client-side; Fabric also needs Fabric API.

## [1.2.3] - 2026-07-01

First multi-loader release for **Minecraft 26.x** (the 26.2.x line).

### Added
- **Fabric + NeoForge** support from a single **universal** jar (per-loader `-fabric` / `-neoforge` jars are also produced).
- Minecraft **26.2** compatibility.

### Changed
- **No Architectury API required**: nixStats is now fully standalone. Events are wired natively (Fabric API on Fabric, the NeoForge event bus on NeoForge).
- Version pinned to the **26.2.x** line; the jar will not load on a different minor version.
- The config screen now **scales to fit** any GUI scale (no need to lower your GUI scale).

### Removed
- The non-functional **Font (Default/Uniform)** toggle; it never changed the font. May return if/when the uniform-font API is confirmed.

### Dependencies
- **Fabric jar:** Minecraft 26.2.x, Fabric Loader >= 0.19.3, Fabric API 0.153.0+26.2
- **NeoForge jar:** Minecraft 26.2.x, NeoForge 26.2.0.7-beta  *(no Fabric API, no Architectury)*
