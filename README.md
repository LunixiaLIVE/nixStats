# 📊 nixStats

A stats sidebar for your HUD. Pick any Minecraft statistic/advancement and keep it on screen while you play.

Client-side. Works in singleplayer and on any server.

**Download:** [Modrinth](https://modrinth.com/project/nixstats) | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/nixstats-multi)

## ✨ Features

- 🌙 **Phantom timer**: a countdown for when you need to sleep to prevent phantoms from spawning.
- 📊 **Any stat**: blocks mined, items used, etc., including modded/datapack ones.
- 🏆 **Advancements**: a grand total, a total per mod/datapack, or one advancement with its progress.
- ➕ **Totals and sums**: all blocks mined, total distance, deaths by cause, or your own group of stats added together.
- ⚔️ **K/D ratios**: PVE, PVP and overall.
- ⏱️ **Session mode**: shows what you gained since you joined, per row or with a hotkey.
- ✏️ **Rename** any row.
- 📍 **Move** the HUD anywhere on screen.

## ⌨️ How to use

- Open the config with `/nixstats`, or set a key in Options > Controls > nixStats Config.
- Click a stat in the picker to add it; the preview updates as you go.
- Row buttons: up/down to move, pencil to rename, **+** to add stats to a sum, **H/T/S** for session mode, **x** to remove.
- Click **Save**.
- Add as many rows as your screen can handle!

Keybinds (all unbound by default, set them in Options > Controls > nixStats Config):

| Keybind | What it does |
|:--|:--|
| Open nixStats Config | Opens the config screen |
| Show / Hide nixStats HUD | Turns the sidebar on or off |
| Total / Session view | Switches rows set to **H** between total and session values |
| Reset session | Starts a new session from the current values |

Settings are saved to `config/nixstats.json`.

## 📦 Requirements

- Minecraft 26.4.x, Fabric or NeoForge (one jar).
- Fabric API on Fabric.
- For Minecraft 26.1 to 26.3, use nixStats 1.4.3.

## 🌿 Branches

This `main` branch is docs only. The code for each Minecraft version is on its own branch, with its own `CHANGELOG.md`.

| Branch | Minecraft | Latest | Changelog |
|:--|:--|:--|:--|
| [`multi_26.4`](https://github.com/LunixiaLIVE/nixStats/tree/multi_26.4) | 26.4, 26.4.1 | 1.4.4 | [CHANGELOG](https://github.com/LunixiaLIVE/nixStats/blob/multi_26.4/CHANGELOG.md) |
| [`multi_26.1-3`](https://github.com/LunixiaLIVE/nixStats/tree/multi_26.1-3) | 26.1 to 26.3 | 1.4.3 | [CHANGELOG](https://github.com/LunixiaLIVE/nixStats/blob/multi_26.1-3/CHANGELOG.md) |
| [`multi_1.21.11`](https://github.com/LunixiaLIVE/nixStats/tree/multi_1.21.11) | 1.21.11 | 1.2.4 (archived) | [CHANGELOG](https://github.com/LunixiaLIVE/nixStats/blob/multi_1.21.11/CHANGELOG.md) |
| [`multi_1.21.9`](https://github.com/LunixiaLIVE/nixStats/tree/multi_1.21.9) | 1.21.9 to 1.21.10 | 1.2.4 (archived) | [CHANGELOG](https://github.com/LunixiaLIVE/nixStats/blob/multi_1.21.9/CHANGELOG.md) |
| [`multi_26.2`](https://github.com/LunixiaLIVE/nixStats/tree/multi_26.2) | 26.2.x | 1.4.2 (archived) | [CHANGELOG](https://github.com/LunixiaLIVE/nixStats/blob/multi_26.2/CHANGELOG.md) |
| [`multi_26.1`](https://github.com/LunixiaLIVE/nixStats/tree/multi_26.1) | 26.1 to 26.1.2 | 1.4.2 (archived) | [CHANGELOG](https://github.com/LunixiaLIVE/nixStats/blob/multi_26.1/CHANGELOG.md) |

### 🛠️ Building from source

Needs Java 25.

```bash
git clone -b multi_26.4 https://github.com/LunixiaLIVE/nixStats.git
cd nixStats
sh gradlew build    # Windows: gradlew.bat build
```

The jar is in `build/libs/` and runs on both Fabric and NeoForge.

## 🔗 Links

- [Lunixia's Minecraft QOL Mods](https://github.com/LunixiaLIVE/Lunixia-Minecraft-QOL-Mods): the hub for all my mods
- [Discord](https://discord.gg/J9QnJWDFB3)
- [Issues](https://github.com/LunixiaLIVE/nixStats/issues)

## 📄 License

MIT. See [LICENSE](https://github.com/LunixiaLIVE/nixStats/blob/multi_26.4/LICENSE).
