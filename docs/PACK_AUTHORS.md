# Pack Authors

This guide covers every datapack, resource-pack, recipe, and audit tool available for customizing Guide Tome (`guidetome`) on **Minecraft 1.21.1 NeoForge**.

- **Pack formats:** Resource `pack_format: 34`, Data `neoforge:data_pack_format: 48`.
- **1.21.1 singular datapack folders:** Item tags live under `tags/item/` (including `data/curios/tags/item/`) and recipes live under `recipe/`.
- **Live reload:** Datapack book definitions, item tags, recipes, and `guidetome-common.toml` all apply live on `/reload` or config reload without requiring a restart.

> **Authoring custom guide pages:** Guide Tome does **not** define its own book-page JSON format; it consolidates manuals provided by other mods. To author custom in-game documentation, create a **Patchouli**, **GuideME**, or **Modonomicon** book — Guide Tome automatically detects and opens all three frameworks.

---

## Datapack book definitions

Define standalone modded books in a datapack at:

`data/<namespace>/guidetome/books/<name>.json`

Each file registers a priority-`100` `ItemBasedAdapter` on the server and **syncs automatically to clients** via `SyncBookDefsPacket` (up to `4096` definitions, `256`-character max name length). Because datapack books sync over the network, this is the preferred way to add standalone books on dedicated servers.

### Schema

| Field | Required | Type | Description |
|---|---|---|---|
| `item` | Yes | `"modid:item_path"` | Registry ID of the guide book item to absorb and replay via `UseSimulator` |
| `name` | No | String (max `256` chars) | Custom display title in the library list and unlock toast; omit or leave blank to use the item's localized name |
| `system` | No | `"modid:system_path"` | Custom adapter `systemId`; defaults to `guidetome:datapack/<namespace>/<file_path>` |

### Minimal example (`data/mypack/guidetome/books/occultism_dictionary.json`)

```json
{
  "item": "occultism:dictionary_of_spirits"
}
```

### Full example (`data/mypack/guidetome/books/farmers_cookbook.json`)

```json
{
  "item": "farmersdelight:cookbook",
  "name": "Chef's Cookbook",
  "system": "mypack:farmers_cookbook"
}
```

---

## Item tags

Two append-friendly item tags (`"replace": false`) control override behavior (note singular `tags/item/`):

- **`#guidetome:guide_books`** (`data/guidetome/tags/item/guide_books.json`) — Positive opt-in (priority `50`). Forces absorption for legitimate guides skipped by the heuristic catch-all (for example, a guide whose registry path contains `rune` or lacks a book keyword). **Cannot** override structural functional-item safety (`FunctionalItemDetector`), global exclusions, or `#guidetome:absorb_blocklist`.
- **`#guidetome:absorb_blocklist`** (`data/guidetome/tags/item/absorb_blocklist.json`) — Hard opt-out evaluated before all adapters (Patchouli, GuideME, Modonomicon, datapacks, config, `#guidetome:guide_books`, heuristic, and deliberate crafting).

### Example: allow a mis-named guide book

`data/guidetome/tags/item/guide_books.json`:

```json
{
  "replace": false,
  "values": [
    "examplemod:runic_compendium_scroll_guide"
  ]
}
```

### Example: block Enchanted Books from crafting absorption and protect a modded item

`data/guidetome/tags/item/absorb_blocklist.json`:

```json
{
  "replace": false,
  "values": [
    "minecraft:enchanted_book",
    "examplemod:functional_codex"
  ]
}
```

---

## Curios slot customization

When Curios (`9.x+1.21.1`) is installed, the wearable `guide_tome` slot is defined purely in data and assets so packs can retexture, reorder, or disable it.

### Slot definition (`data/guidetome/curios/slots/guide_tome.json`)

```json
{
  "order": 210,
  "size": 1,
  "icon": "guidetome:slot/empty_guide_tome_slot",
  "drop_rule": "ALWAYS_KEEP",
  "validators": ["curios:tag"]
}
```

### Player entity binding (`data/guidetome/curios/entities/player.json`)

```json
{
  "entities": ["minecraft:player"],
  "slots": ["guide_tome"]
}
```

### Slot item tag (`data/curios/tags/item/guide_tome.json`)

```json
{
  "replace": false,
  "values": ["guidetome:guide_tome"]
}
```

> **Slot notes:**
> - Set `"size": 0` in an overriding `data/guidetome/curios/slots/guide_tome.json` (or remove `"guide_tome"` from `player.json`) to hide the dedicated Curios slot in a pack.
> - Changing `"drop_rule"` in JSON alone will **not** make an equipped Guide Tome drop on death, because `GuideTomeCurio#getDropRule` also returns `ALWAYS_KEEP` on the item itself.
> - **Resource packs:** The slot icon texture lives at `assets/guidetome/textures/slot/empty_guide_tome_slot.png` (16×16). If retexturing the library window (`assets/guidetome/textures/gui/guide_tome.png`), keep the image dimensions strictly **256×256** (`TomeSprites` uses a 256×256 sprite sheet with symmetric nine-slice helpers).

---

## Disabling or overriding the crafting recipe

The tome-plus-books filing recipe lives at `data/guidetome/recipe/tome_absorb.json`:

```json
{
  "type": "guidetome:tome_absorb",
  "category": "misc"
}
```

You can disable it either by setting `absorption.absorbViaCrafting = false` in `config/guidetome-common.toml`, or by overriding `data/guidetome/recipe/tome_absorb.json` with a `neoforge:false` condition:

```json
{
  "type": "guidetome:tome_absorb",
  "category": "misc",
  "neoforge:conditions": [
    {
      "type": "neoforge:false"
    }
  ]
}
```

---

## Auditing your modpack

Before shipping a modpack, verify exactly what Guide Tome will and will not absorb:

1. Launch the pack and run `/guidetome debug scan`.
2. Open **`guidetome-scan.txt`** in the server/instance directory and inspect the **Would be absorbed** section mod by mod.
3. Add any functional gear, spell items, or progression tomes to `absorbExclusionItems` / `absorbExclusionMods` (in `config/guidetome-common.toml`) or `#guidetome:absorb_blocklist`.
4. Check **Heuristic rejected** in `guidetome-scan.txt` for legitimate manuals suppressed by a path substring (like `rune` or `skill`) and add them to `data/<ns>/guidetome/books/*.json` or `#guidetome:guide_books`.
5. Use `/guidetome debug identify` while holding a specific item to inspect its exact tags, patched data components, functional verdict, adapter match, and Patchouli open strategy.
6. Run `/reload` (for datapacks/tags) or save the config (for TOML edits) and re-run `/guidetome debug scan <namespace>` to confirm changes immediately.

---

## Temporarily removing optional mods & uninstalling Guide Tome

### Temporarily removing a guidebook mod

If an optional guidebook mod is temporarily removed from a pack, Guide Tome keeps the book entry and **preserves the raw serialized NBT of its retained stack** (`unparsedBookStacks`) across saves, clones, and restarts rather than silently deleting it. Reinstalling the guidebook mod allows the stack and its 1.21.1 data components to parse cleanly again on load.

### Removing Guide Tome from an existing world

- Before uninstalling, have players click **Extract** on any vanilla written books, books and quills, enchanted books, or unique manuals they want to keep as physical items.
- Once removed, NeoForge safely drops the unknown `guidetome:guide_tome` item and ignores the `guidetome:player_data` attachment without corrupting the world save.
