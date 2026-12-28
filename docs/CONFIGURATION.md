# Configuration

Guide Tome uses two Forge config files — **no per-world `serverconfig` file is created**. Both files load cleanly with sensible defaults out of the box.

| File | Location | Scope | When changes take effect |
|---|---|---|---|
| Common | `config/guidetome-common.toml` | Server-authoritative absorption rules, integrations, copy/extract policy, performance, first-join grant, and debug logging | **Live on reload** (atomic rebuild on the server thread for policy and config-derived adapters) |
| Client | `config/guidetome-client.toml` | Per-player client UI preferences (`showUnlockToast`) | **Immediately** on load/reload |

> **Multiplayer & `defaultconfigs/` note:** Because Guide Tome uses `COMMON` rather than `SERVER` config, Forge stores it in `config/guidetome-common.toml` and **does not sync it from server to client**. For single-item additions that must also appear/open cleanly on dedicated servers without distributing config files to players, prefer [Datapack Book Definitions](PACK_AUTHORS.md#datapack-book-definitions). If a modpack overrides `config/guidetome-common.toml` defaults (such as custom `extraBookItemIds` or `bookKeywords`), ship the same `config/guidetome-common.toml` to both client and server (or place shared pack defaults in your modpack's `config/` folder; `defaultconfigs/` only applies to Forge `SERVER` specs in `serverconfig/`).

---

## Common config (`config/guidetome-common.toml`)

### `[absorption]`

| Key | Type & Range | Default | Effect |
|---|---|---|---|
| `absorbOnPickup` | Boolean | `true` | Immediately absorb supported guide books picked up from the ground. Setting `false` stops ground-pickup interception only; the periodic inventory sweep and container-close sweep are controlled per-player via **Absorb: On / Off**. |
| `absorbOnCraft` | Boolean | `true` | Queue an end-of-tick live scan after crafting or smelting outputs are produced. |
| `absorbWholeStack` | Boolean | `false` | **Deprecated and ignored.** Guide Tome always consumes exactly `1` item when a new book key is added, and leaves duplicates and failed stores physical. |
| `absorbViaCrafting` | Boolean | `true` | Enables the `guidetome:tome_absorb` recipe (Guide Tome + book(s) in any 2×2 or 3×3 crafting grid). Accepts previously extracted books. |
| `craftingAcceptsVanillaBooks` | Boolean | `true` | Allows the crafting recipe to accept `minecraft:book`, `minecraft:writable_book`, `minecraft:written_book`, `minecraft:enchanted_book`, and `minecraft:knowledge_book`. Vanilla books are never absorbed automatically. |

### `[integrations]`

| Key | Type & Range | Default | Effect |
|---|---|---|---|
| `extraBookItemIds` | List of `"modid:item_path"` | `[]` | Registers each listed item as a single-item `ItemBasedAdapter` at priority `100` (e.g. `["immersiveengineering:manual", "occultism:dictionary_of_spirits"]`). Malformed or unregistered IDs are logged and skipped. Rebuilt live on reload. |
| `absorbUnknownBooks` | Boolean | `true` | Enables the keyword catch-all (`HeuristicBookAdapter`, priority `0`). Set `false` to absorb only explicitly supported, tagged, datapack, configured, or IMC-registered books. Rebuilt live on reload. |
| `bookKeywords` | List of Strings | 15 defaults (`book`, `manual`, `guide`, `guidebook`, `lexicon`, `tome`, `dictionary`, `codex`, `almanac`, `journal`, `encyclopedia`, `compendium`, `handbook`, `grimoire`, `primer`) | Case-insensitive substrings matched against an item's registry path by the keyword catch-all. **Not** merged with defaults on reload, so removing a keyword narrows the catch-all as intended. |
| `bookBlocklist` | List of `"modid:item_path"` | 13 defaults (5 vanilla books, `magicnpcs:school_tome`, and 7 blank Patchouli/Modonomicon template items) | **Heuristic-only:** item IDs skipped by the keyword catch-all. **Unioned** with built-in defaults on every load/reload. Does not block explicit adapters or `#guidetome:guide_books`; use `absorbExclusionItems` for a hard cross-adapter block. |
| `bookBlocklistMods` | List of Mod IDs | `["irons_spellbooks", "ars_nouveau", "scriptor", "rpg_lore", "occultism"]` | **Heuristic-only:** namespaces skipped by the keyword catch-all. **Unioned** with built-in defaults on every load/reload. Explicit/Patchouli/Modonomicon/IMC/datapack/`#guidetome:guide_books` adapters still apply (so Ars Nouveau's *Worn Notebook* and Occultism's *Dictionary of Spirits* still work). |
| `absorbExclusionItems` | List of `"modid:item_path"` | 41 built-in safety entries (`guidetome:guide_tome`, 12 `apotheosis` tomes, `magicnpcs:school_tome`, `rpg_lore:lore_book`, `rpg_lore:lore_codex`, plus 25 functional modded books) | **Global hard exclusions:** item IDs never absorbed by any adapter, tag, datapack, or crafting recipe. Matches base item ID. **Unioned** with built-in safety defaults on every load/reload. |
| `absorbExclusionMods` | List of Mod IDs | `["scriptor", "goetyawaken", "wrd"]` | **Global hard exclusions:** entire namespaces never absorbed by any adapter, tag, datapack, or crafting recipe. **Unioned** with built-in safety defaults on every load/reload. |

> **Removing old entries after a config edit:** Reloading `absorbExclusionItems` or `absorbExclusionMods` updates future absorption checks immediately, but does not delete books already stored under an older config. Run `/guidetome recover` (to return retained items) or `/guidetome purge` (to delete entries). See [Commands](COMMANDS.md).

### `[ui]`

| Key | Type & Range | Default | Effect |
|---|---|---|---|
| `showUnlockToast` | Boolean | `true` | **Deprecated.** Moved to `guidetome-client.toml`. While this legacy key exists, unlock toasts appear only when **both** this and `client.showUnlockToast` are `true`. |
| `allowBookExtraction` | Boolean | `true` | Allows players to extract unlocked books back into physical items (removing the library entry). When `false`, the Extract icon still appears on rows and clicking it returns a server chat notice. |
| `allowBookCopying` | Boolean | `true` | Allows players to print physical copies of copy-eligible entries while keeping the library entry. When `false`, the Copy icon still appears on rows and clicking it returns a server chat notice. |
| `bookCopyCost` | Integer (`0`–`64`) | `1` | Plain, untagged `minecraft:book` items consumed from the player's main inventory (`inv.items`, not offhand) per copy (`0` makes copying free; Creative players always pay `0`). |

### `[performance]`

| Key | Type & Range | Default | Effect |
|---|---|---|---|
| `sweepIntervalTicks` | Integer (`1`–`1200`) | `20` | How often (in server ticks) the inventory fallback sweep runs per player (`20` = once per second; `1` = every tick). Players are staggered across the interval using `Math.floorMod(tick - entityId, interval) == 0`. |
| `maxFavoriteTogglesPerSecond` | Integer (`0`–`200`) | `20` | Server-side token-bucket cap on favorite toggles per player per second. Requests above the cap are rejected and synced back to the true state. `0` disables the limit. |

### `[items]`

| Key | Type & Range | Default | Effect |
|---|---|---|---|
| `grantTomeOnFirstJoin` | Boolean | `true` | Grants each player one Guide Tome on their first world login. Disable on packs that distribute the tome via starter kits or quest rewards. |

### `[debug]`

| Key | Type & Range | Default | Effect |
|---|---|---|---|
| `verboseLogging` | Boolean | `false` | Emits structured absorption decision logs (`channel`, `item`, `policy`, `reason`, `adapter`, `result`), adapter resolution diagnostics, and heuristic skip reasons. |

---

## Client config (`config/guidetome-client.toml`)

### `[ui]`

| Key | Type & Range | Default | Effect |
|---|---|---|---|
| `showUnlockToast` | Boolean | `true` | Shows the *"Added to Guide Tome"* toast notification when a new book is added to your library. (If the deprecated `showUnlockToast` in your local `guidetome-common.toml` is `false`, that also suppresses the toast.) |
