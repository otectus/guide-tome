# Supported Mods & Safety

Guide Tome is designed to collect **persistent documentation** (manuals, lexicons, encyclopedias, and written guides) while leaving **functional gear, spell scrolls, skill books, collectibles, and consumables** untouched.

## Precedence order

Every item evaluated for automatic absorption passes through this pipeline in strict order:

1. **Extraction & virtual markers** — Items carrying `guidetome:extracted` or `guidetome:virtual` components (or legacy `custom_data` markers) are skipped immediately.
2. **Global hard exclusions** — Built-in safety items/namespaces plus user-configured `absorbExclusionItems` and `absorbExclusionMods`.
3. **Structural functional-item safety** — Un-overridable checks (`FunctionalItemDetector`) for damageable, live-enchanted, edible, Apothic Enchanting / Apotheosis tome, and Iron's Spells 'n Spellbooks items.
4. **Blocklist tag** — `#guidetome:absorb_blocklist` (overrides every adapter and positive tag).
5. **Explicit & mod adapters** (Priority `100`) — Patchouli, GuideME, Modonomicon, built-in mod adapters, config `extraBookItemIds`, datapack books (`data/<ns>/guidetome/books/*.json`), and IMC registrations.
6. **Positive guide tag** (Priority `50`) — `#guidetome:guide_books` (`guidetome:tagged`).
7. **Keyword catch-all** (Priority `0`) — `HeuristicBookAdapter` (when `absorbUnknownBooks = true`).

> **Important:** Steps 2, 3, and 4 run **before** any adapter or positive tag. Even if an item is tagged in `#guidetome:guide_books` or added to `extraBookItemIds`, structural safety, global exclusions, and `#guidetome:absorb_blocklist` still prevent absorption — including during deliberate crafting.

---

## Built-in mod integrations

All built-in integrations detect target mods at runtime and carry **zero hard compile dependencies**.

| Mod / System | System ID(s) | What is supported |
|---|---|---|
| **Patchouli** | `guidetome:patchouli` | Generic `patchouli:guide_book` stacks (`patchouli:book` component, `PATCHOULI_DIRECT`, with legacy `custom_data` fallback) and custom book items registered in `BookRegistry` (`NATIVE_ITEM_USE`, e.g., Immersive Brewing/Smithing/Jewelry, Ars Nouveau) |
| **GuideME** (`guideme`) | `guidetome:guideme` | Component-keyed `guideme:guide` stacks carrying `guideme:guide_id` (AE2, ExtendedAE, Modern Industrialization, and other GuideME manuals) |
| **Modonomicon** (`modonomicon`) | `guidetome:modonomicon` | Component-keyed Modonomicon items (`modonomicon`, colored variants, `leaflet`, and third-party `ModonomiconItem` subclasses) carrying `modonomicon:book_id` |
| **Ars Nouveau** (`ars_nouveau`) | `guidetome:ars_nouveau/worn_notebook` | `ars_nouveau:worn_notebook` (*Worn Notebook*), working even when Patchouli is absent |
| **Minecraft Comes Alive** (`mca`) | `guidetome:mca/<item>` | Automatically discovers `mca` items whose path contains `book`, `family_tree`, `dictionary`, or `registry` |
| **Immersive Engineering** (`immersiveengineering`) | `guidetome:immersiveengineering/manual` | `immersiveengineering:manual` (*Engineer's Manual*) |
| **Integrated Dynamics** (`integrateddynamics`) | `guidetome:integrateddynamics/on_the_dynamics_of_integration` | `integrateddynamics:on_the_dynamics_of_integration` |
| **EvilCraft** (`evilcraft`) | `guidetome:evilcraft/origins_of_darkness` | `evilcraft:origins_of_darkness` |
| **Tinkers' Construct** (`tconstruct`) | `guidetome:tinkers/<book>` | Runtime-gated support for all 6 standard books when a 1.21.1 build is present |
| **Vanilla Books** | `guidetome:vanilla` | **Crafting-only** (never auto-absorbed): `book`, `writable_book`, `written_book`, `enchanted_book`, and `knowledge_book` |

---

## Keyword catch-all (`HeuristicBookAdapter`)

When `absorbUnknownBooks` is `true` (the default), items not claimed by an explicit adapter or `#guidetome:guide_books` are checked by the keyword catch-all.

### Default documentation keywords

`book`, `manual`, `guide`, `guidebook`, `lexicon`, `tome`, `dictionary`, `codex`, `almanac`, `journal`, `encyclopedia`, `compendium`, `handbook`, `grimoire`, `primer`

*(Note: `knowledge` is intentionally excluded from default keywords.)*

### What the catch-all skips automatically

- Any `BlockItem` (bookshelves, lecterns, decorative blocks)
- Items in the `guidetome` namespace
- Items in `#guidetome:absorb_blocklist`
- Items in `bookBlocklist` (built-in defaults: the 5 vanilla books, `magicnpcs:school_tome`, and blank component-keyed templates `patchouli:guide_book`, `guideme:guide`, `modonomicon:modonomicon*`, `modonomicon:leaflet`)
- Items in `bookBlocklistMods` (built-in defaults: `irons_spellbooks`, `ars_nouveau`, `scriptor`, `rpg_lore`, `occultism`)
- Damageable items or live-enchanted items
- Items carrying non-cosmetic patched data components or non-benign keys inside `minecraft:custom_data` (cosmetic components such as `custom_name`, `item_name`, `lore`, `damage`, `repair_cost`, tooltip hide flags, and Guide Tome's own bookkeeping markers do not suppress matches)
- Items whose registry path contains any **functional marker substring**:
  `spell`, `scroll`, `caster`, `focus`, `rune`, `wand`, `skill`, `level`, `experience`, `xp`, `summon`, `ability`, `upgrade`, `necromancer`

> **Rescuing a false negative:** The functional path substring list is advisory for the catch-all only. If a legitimate guide book contains a word like `rune` or `spell` in its ID and has no functional traits, add it to `#guidetome:guide_books`, `extraBookItemIds`, or a datapack book definition (`data/<ns>/guidetome/books/*.json`).

---

## Unbreakable structural safety layer

`FunctionalItemDetector` inspects items statically (never calling `use()`) before adapters run and **cannot be bypassed** by tags, config entries, or crafting:

- **Damageable items** (`stack.isDamageableItem()`)
- **Live-enchanted items** (`stack.isEnchanted()`, checking `DataComponents.ENCHANTMENTS` — vanilla `enchanted_book` uses `DataComponents.STORED_ENCHANTMENTS` so deliberate crafting still works)
- **Edible items** (`stack.has(DataComponents.FOOD)`)
- **Apothic Enchanting & Apotheosis tomes:** All 12 `apothic_enchanting:*` and 12 legacy `apotheosis:*` enchanting/scrapping/extraction tome IDs (`boots_tome`, `bow_tome`, `chestplate_tome`, `helmet_tome`, `leggings_tome`, `fishing_tome`, `other_tome`, `pickaxe_tome`, `weapon_tome`, `scrap_tome`, `improved_scrap_tome`, `extraction_tome`) **and** all 8 Java class hierarchies (`dev.shadowsoffire.apothic_enchanting.objects.*` and `dev.shadowsoffire.apotheosis.ench.objects.*`), protecting addon subclasses automatically
- **Iron's Spells 'n Spellbooks:** Reflective probe rejecting `IScroll`, `SpellBook`, `ISpellbook`, and `ISpellContainer.isSpellContainer(stack)` across Iron's Spells and all its addons

## Built-in global hard exclusions

On every load and reload, `AbsorptionPolicy` unions your configured `absorbExclusionItems` and `absorbExclusionMods` with these built-in safety protections:

- **Built-in excluded namespaces (`DEFAULT_ABSORB_EXCLUSION_MODS`):** `scriptor`, `goetyawaken`, `wrd`
- **Built-in excluded items (`DEFAULT_ABSORB_EXCLUSION_ITEMS`, 53 total):**
  - `guidetome:guide_tome` (prevents self-absorption)
  - All 12 `apothic_enchanting:*` and 12 `apotheosis:*` enchanting, scrapping, and extraction tomes
  - `magicnpcs:school_tome` (Magic NPCs entity-interaction tool)
  - `rpg_lore:lore_book`, `rpg_lore:lore_codex` (RPG Lore's separate lore collection system)
  - `runicskills:leveling_book` (Runic Skills XP bank)
  - `epicfight:skillbook`, `legendary_additions:experience_book`, `alexscaves:cave_codex`, `art_of_forging:esoteric_codex`, `aylelrpgdrops:mark_grimoire`, `aylelrpgdrops:recall_grimoire`, `customnpcs:nbt_book`, `dungeons_and_combat:combat_style_manual`, `uniqueaccessories:ninjutsu_manual`, `cthulhufishing:cthulhu_grimoire`, `threateningly_mobs:skeleton_book`, `celestisynth:celestial_spell_book`, `dacxirons:divine_manuscript_spell_book`, `sgjourney:archeologist_notebook`, `jsg:notebook`, `jsg:page_notebook_empty`, `jsg:page_notebook_filled`, `valoria:summon_book`, `valoria:crystal_summon_book`, `valoria:necromancer_grimoire`, `goety:infernal_tome`, `goety:grimoire_of_goodwill`, `goety:grimoire_of_grounding`, `goety:grimoire_of_grudges`
