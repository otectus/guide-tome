# Guide Tome

[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-brightgreen)]()
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1.150%2B-orange)]()
[![Java](https://img.shields.io/badge/Java-21-blue)]()
[![License](https://img.shields.io/badge/License-MIT-lightgrey)]()

**One tome. Every manual.**

Guide Tome is a Minecraft NeoForge 1.21.1 mod that gives each player a single, persistent book called the **Guide Tome**. When a guide book enters your inventory — by pickup, crafting, quest reward, or command — the tome silently absorbs it. The physical book disappears; a new entry is added to your tome's library. Open the tome any time to browse every manual you've ever collected and launch the original book's UI with one click.

No more dragging eight identical lexicons between ender chests. No more losing your manual to a lava pocket. One item, forever.

---

## Documentation

Full player and modpack documentation lives in [`docs/`](docs/README.md):

- [Documentation Hub](docs/README.md) — complete index for players, server owners, and pack makers
- [Getting Started](docs/GETTING_STARTED.md) — requirements, controls, Curios slot basics, and first 10 minutes
- [Library & Absorption](docs/LIBRARY_AND_ABSORPTION.md) — auto-absorption, crafting recipe, copying, extracting, and reabsorbing
- [Supported Mods & Safety](docs/SUPPORTED_MODS_AND_SAFETY.md) — built-in integrations, Patchouli/GuideME/Modonomicon/vanilla books, and functional-item protection
- [Commands](docs/COMMANDS.md) · [Configuration](docs/CONFIGURATION.md) · [Compatibility](docs/COMPATIBILITY.md) · [Pack Authors](docs/PACK_AUTHORS.md) · [FAQ](docs/FAQ.md)

---

## Features

- **Automatic absorption — never loses a book you don't already have.** Guide books are consumed from your inventory when they arrive — no interaction required. Works with ground pickup (honoring pickup delay and target ownership), container-close (quest rewards, chests), direct inventory grants (KubeJS, `/give`), crafting output, smelting output, and a low-frequency staggered safety sweep (configurable). Crafted and smelted outputs are checked at the end of the server tick in their live inventory, offhand, or carried-cursor location. Exactly one item is removed only after a new entry is confirmed stored; failed stores and duplicates stay physical.
  **Absorption is deduplicating and always conserves extras.** The first copy stored for a book key is retained (with its full 1.21.1 item data components) for opening and extraction. Later copies remain physical, and only one item is consumed from the original stack when the key is first added. `absorbWholeStack` is deprecated and ignored.
- **Add books deliberately, by crafting.** Put the Guide Tome and one or more books together in any crafting grid — the 2×2 inventory grid or a 3×3 table — and the output is the tome with those books filed into your library. Because it is an explicit act rather than an ambient sweep, this accepts books you previously **extracted**, and is the only way to store **vanilla** books (`book`, `writable_book`, `written_book`, `enchanted_book`, and `knowledge_book` are never absorbed automatically). Each distinct book gets its own entry via a canonical component digest, written books open in the vanilla reader, and Extract returns the exact retained item. Previewing never writes library data; duplicates, failed stores, or mid-craft policy changes leave the book safely in its original grid slot without duplication or loss.
- **Wearable with Curios (optional).** With Curios installed (`9.x+1.21.1`), the tome gets its own `guide_tome` slot with a matching book icon. It stays in the slot through death regardless of `keepInventory`, and newly granted or respawned tomes go straight there when the slot is free. Curios is entirely optional — without it nothing changes.
- **Virtual storage with lossless absent-mod preservation.** Unlocked books live in a per-player server-side NeoForge data attachment (`guidetome:player_data`, `copyOnDeath()`), persisted to disk and synced over `RegistryFriendlyByteBuf` custom payloads. Corrupt entries are skipped on load, and if an optional guidebook mod is temporarily uninstalled, its raw serialized stack NBT is preserved until the mod returns instead of being silently deleted on save.
- **Searchable library UI & in-game config screen.** The tome opens to a textured 300×214 scrolling list with real item icons, live count, search filter, favorites (right-click), **Copy**, **Extract**, and **Absorb: On / Off**. Common and client configs are also editable directly from NeoForge's **Mods → Guide Tome → Config** screen.
- **Physical extraction & copying.** Click **Extract** to return one physical book with all retained components and remove the entry, or **Copy** to print a spare for `bookCopyCost` plain vanilla books (free in Creative) while keeping the entry. Both stamp the `guidetome:extracted` data component so automatic sweeps never re-absorb them. Reabsorb extracted copies by crafting with the Guide Tome or sneak-using the Tome with the book in your offhand, or clear the marker in-place with `/guidetome unmark`.
- **Pause absorption when you need to.** The **Absorb: On / Off** button pauses ambient absorption per player across death and relogging without blocking deliberate crafting or `/guidetome unlock`.
- **Component-aware 1.21.1 guidebook frameworks (zero hard dependencies):**
  - **Patchouli** — reads the `patchouli:book` data component on generic `patchouli:guide_book` stacks (`PATCHOULI_DIRECT`, with legacy `custom_data` fallback) and walks `BookRegistry` for custom-item books (`NATIVE_ITEM_USE`, covering Immersive Brewing, Immersive Smithing, Immersive Jewelry, and more).
  - **GuideME** — reads the `guideme:guide_id` component on `guideme:guide` so AE2 and every GuideME-powered manual get distinct entries, icons, titles, and native client opening.
  - **Modonomicon** — reads the `modonomicon:book_id` component across Modonomicon items, colored variants, leaflets, and third-party `ModonomiconItem` subclasses.
  - **Built-in mod integrations** — **Ars Nouveau** (`worn_notebook`, works both with and without Patchouli), **Minecraft Comes Alive**, **Immersive Engineering** (`manual`), **Integrated Dynamics** (`on_the_dynamics_of_integration`), **EvilCraft** (`origins_of_darkness`), runtime-gated **Tinkers' Construct**, plus the configurable keyword catch-all.
- **Config- and datapack-driven long tail.** Add standalone book items via `extraBookItemIds` in `config/guidetome-common.toml`, or define books in a datapack at `data/<namespace>/guidetome/books/*.json` (automatically synced to clients on dedicated servers).
- **Public API & IMC (`API_VERSION = 4`).** Third-party mods can register `GuideSystemAdapter` instances directly via `GuideTomeAPI.registerAdapter(...)` or dependency-free via `InterModComms`.
- **Pack audit commands.** `/guidetome debug scan` classifies every registered item through the live absorption pipeline and writes `guidetome-scan.txt`; `/guidetome debug identify` explains the exact component, tag, functional-safety, and adapter verdict for any held item.

---

## What the Tome absorbs — and protects

Guide Tome collects **persistent documentation** (manuals, lexicons, encyclopedias, handbooks) and refuses functional gear, spell items, consumables, and separate lore-collection systems:

- **Un-overridable structural safety (`FunctionalItemDetector`):** damageable items, live-enchanted items (`DataComponents.ENCHANTMENTS`, while allowing vanilla `enchanted_book` `STORED_ENCHANTMENTS` via deliberate crafting), edible items (`DataComponents.FOOD`), all 12 **Apothic Enchanting** (`apothic_enchanting:*`) + 12 legacy **Apotheosis** (`apotheosis:*`) tomes and their 8 class hierarchies, and (when **Iron's Spells 'n Spellbooks** is installed) `IScroll`, `SpellBook`, `ISpellbook`, and `ISpellContainer.isSpellContainer`.
- **Built-in hard exclusions:** `guidetome:guide_tome`, `magicnpcs:school_tome`, `runicskills:leveling_book`, **RPG Lore** (`rpg_lore:lore_book`, `rpg_lore:lore_codex` — kept distinct from guidebooks), and audited functional books from large modpacks.
- **Blank template protection:** componentless `patchouli:guide_book`, `guideme:guide`, and `modonomicon:*` template items do not fall through to the keyword catch-all.

---

## Installation

### For players

1. Install [NeoForge 21.1.150+](https://neoforged.net/) for Minecraft 1.21.1 (requires **Java 21**).
2. Download `guidetome-neoforge-1.21.1-1.0.4.jar` from the [Releases page](https://github.com/otectus/guide-tome/releases) or [CurseForge](https://www.curseforge.com/minecraft/mc-mods/guide-tome).
3. Drop the JAR into your `mods/` folder.
4. Launch Minecraft. A Guide Tome appears in your Curios `guide_tome` slot (if installed) or inventory on first world join.

**On a server, install the same version on both sides.** Guide Tome negotiates network protocol `6` at login and refuses mismatched versions cleanly.

### For modpack authors

Key 1.21.1 paths (note **singular** datapack folders):

| Path | Purpose |
|---|---|
| `config/guidetome-common.toml` | Server-authoritative absorption rules, integrations, copy/extract policy, performance, debug logging |
| `config/guidetome-client.toml` | Client display preferences (`showUnlockToast`) |
| `data/<ns>/guidetome/books/*.json` | Datapack-defined single-item guidebooks (synced to clients automatically) |
| `data/guidetome/tags/item/guide_books.json` | Positive opt-in tag (`#guidetome:guide_books`, priority `50`) |
| `data/guidetome/tags/item/absorb_blocklist.json` | Hard opt-out tag (`#guidetome:absorb_blocklist`, overrides all adapters) |
| `data/guidetome/recipe/tome_absorb.json` | Tome-plus-books crafting recipe (`guidetome:tome_absorb`) |
| `data/guidetome/curios/slots/guide_tome.json` | Curios slot definition (`order: 210`, `size: 1`, `drop_rule: ALWAYS_KEEP`) |
| `data/guidetome/curios/entities/player.json` | Attaches the Curios slot to `minecraft:player` |
| `data/curios/tags/item/guide_tome.json` | Curios slot item tag |

See [Pack Authors](docs/PACK_AUTHORS.md), [Configuration](docs/CONFIGURATION.md), and [Compatibility](docs/COMPATIBILITY.md) for schemas, examples, and the full compatibility matrix.

---

## Building from source

```bash
git clone https://github.com/otectus/guide-tome.git
cd guide-tome
git checkout neoforge-1.21.1
./gradlew test runGameTestServer jar
```

The release JAR is placed in `build/libs/guidetome-neoforge-1.21.1-1.0.4.jar`. Pass `-PwithoutCurios` to run tests or dev runs strictly standalone without Curios on the runtime classpath.

Builds are reproducible: archives use fixed file ordering with timestamps disabled, and `Implementation-Timestamp` is written only when `SOURCE_DATE_EPOCH` is set.

---

## License & Credits

MIT — see [`LICENSE`](./LICENSE).

- **Otectus** — author, code, design.
- **vazkii** — Patchouli; **Applied Energistics / GuideME**; **Kli Kli** — Modonomicon; **TheIllusiveC4** — Curios.
- The NeoForge, ModDevGradle, and Parchment communities.
