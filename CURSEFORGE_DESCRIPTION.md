# Guide Tome

### One tome. Every manual.

Tired of inventory chests stuffed with duplicate guide books? Losing your manuals to a lava pocket? Dragging eight lexicons between bases every time you move? **Guide Tome fixes that.**

Guide Tome gives every player a single, persistent book called the **Guide Tome**. The moment any guide book enters your inventory — pickup, craft, quest reward, command, anything — the tome quietly absorbs one copy. The physical book vanishes; a new entry appears in your tome's library. One item, forever.

Open the tome to browse every manual you've ever collected. Click an entry. The real book opens, native UI and all.

---

## Features

- **Absorbs persistent documentation — without ever eating functional gear.** Ground pickup, crafting output, smelting output, quest rewards, KubeJS grants, `/give` commands, container close — all paths covered. A structural safety layer refuses damageable items, live-enchanted items, edible items, Apothic Enchanting / Apotheosis tomes, and Iron's Spells 'n Spellbooks scrolls, spellbooks, and spell containers, so they stay physical no matter the config. A book is only removed once it's safely stored in your tome; duplicates and failed stores stay physical.
- **One item, forever.** Granted on your first world join, Epic rarity, stacks to 1, and fire-resistant. Your unlocked books persist across death, item loss, and the loss of the tome itself — and if an optional guidebook mod is temporarily removed, raw stack data is preserved instead of silently deleted.
- **Searchable library UI & in-game Config GUI.** Opening the tome shows a scrolling list of every book you've collected with real item icons, live count, search, **favorites** (right-click), **Copy**, **Extract**, and **Absorb: On / Off**. Common and client configs are also editable directly from **Mods → Guide Tome → Config**.
- **Take a book back out — or print a spare.** **Extract** returns one physical copy with all 1.21.1 data components and removes the entry. **Copy** prints a spare for one plain vanilla book (free in Creative) while keeping the entry. Both carry `guidetome:extracted`, so they stay put in lecterns, item frames, and shelves. Reabsorb by crafting with the Guide Tome or sneak-using the Tome with the book in your offhand.
- **Pause absorption when sorting loot.** Click **Absorb: On / Off** at the bottom of the tome to pause ambient absorption per player across death and relogging without blocking deliberate crafting.
- **Add vanilla & extracted books deliberately, by crafting.** Put the tome and one or more books in any 2×2 or 3×3 crafting grid to store vanilla written books, books and quills, enchanted books, knowledge books, or previously extracted manuals.
- **Wear it with Curios (optional).** Install [Curios](https://www.curseforge.com/minecraft/mc-mods/curios) and the tome gets its own `guide_tome` slot with a book icon and `ALWAYS_KEEP` death protection. Curios is optional; skip it and nothing changes.
- **Works with major 1.21.1 guidebook frameworks (zero hard dependencies):**
  - **Patchouli** — both generic `patchouli:guide_book` (`patchouli:book` component) and custom-item books (`BookRegistry`, including Immersive Brewing, Immersive Smithing, Immersive Jewelry, and more).
  - **GuideME** — component-aware support for AE2 and all GuideME-powered manuals (`guideme:guide_id`).
  - **Modonomicon** — component-aware support across Modonomicon books, colored variants, leaflets, and subclasses (`modonomicon:book_id`).
  - **Built-in integrations** — **Ars Nouveau** (*Worn Notebook*), **Minecraft Comes Alive**, **Immersive Engineering**, **Integrated Dynamics**, **EvilCraft**, runtime-gated **Tinkers' Construct**, plus a smart keyword catch-all.
- **Pack-author friendly.** Add books via `extraBookItemIds`, client-synced datapack definitions (`data/<namespace>/guidetome/books/*.json`), `#guidetome:guide_books` / `#guidetome:absorb_blocklist` item tags, public `GuideSystemAdapter` API, or IMC — and audit your entire pack up front with `/guidetome debug scan`.

---

## FAQ

**Q: Does this replace my existing books or destroy duplicates?**
A: It absorbs exactly **one** copy the first time a book key is unlocked, preserving all its item components. Duplicate copies and extra items in a stack remain physical, and **Extract** returns the exact original item at any time.

**Q: Does it work on dedicated servers?**
A: Yes. Guide Tome is server-authoritative with strict server/client bytecode isolation and protocol `6` verification at login. Install the same version on both sides.

**Q: Does it conflict with RPG Lore, Iron's Spells, Apothic Enchanting, or Magic NPCs?**
A: No. Apothic Enchanting tomes and Iron's Spells scrolls/spellbooks are structurally protected; `magicnpcs:school_tome`, `runicskills:leveling_book`, and RPG Lore's `lore_book` / `lore_codex` are hard-excluded by default so separate systems never conflict.

---

## Installation (NeoForge 1.21.1)

1. Install [NeoForge 21.1.150+](https://neoforged.net/) for Minecraft 1.21.1 (Java 21).
2. Download `guidetome-neoforge-1.21.1-1.0.4.jar` and place it in `mods/`.
3. Launch Minecraft. No other mods are required.

---

**License:** MIT. Free to use in modpacks, streams, videos, and derivative works.
