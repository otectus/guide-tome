# Supported Mods & Safety

Guide Tome is designed to collect **persistent documentation** (manuals, lexicons, encyclopedias, and written guides) while leaving **functional gear, spell scrolls, skill books, and consumables** untouched.

## Precedence order

Every item evaluated for automatic absorption passes through this pipeline in strict order:

1. **Extraction & virtual markers** — Items carrying `guidetome:extracted` or `guidetome:virtual` are skipped immediately.
2. **Known Apotheosis tome IDs** — All 12 built-in Apotheosis tome IDs are classified as `FUNCTIONAL_ITEM` ahead of `GLOBAL_ITEM` so legacy retained tomes can be recovered via `/guidetome recover` rather than treated as purge-only exclusions.
3. **Global hard exclusions** — Built-in safety items/namespaces plus user-configured `absorbExclusionItems` (`GLOBAL_ITEM`) and `absorbExclusionMods` (`GLOBAL_NAMESPACE`).
4. **Structural functional-item safety** — Un-overridable checks (`FunctionalItemDetector`) for Apotheosis tome class hierarchies, damageable items, live-enchanted items, edible items, and Iron's Spells 'n Spellbooks items.
5. **Blocklist tag** — `#guidetome:absorb_blocklist` (overrides every adapter and positive tag).
6. **Explicit & mod adapters** (Priority `100`) — Patchouli, built-in mod adapters, config `extraBookItemIds`, datapack books (`data/<ns>/guidetome/books/*.json`), and IMC registrations (ties break by first-registration order).
7. **Positive guide tag** (Priority `50`) — `#guidetome:guide_books` (`guidetome:tagged`; skips `BlockItem`s).
8. **Keyword catch-all** (Priority `0`) — `HeuristicBookAdapter` (`guidetome:heuristic`, when `absorbUnknownBooks = true`).

> **Important:** Steps 2–5 run **before** any adapter or positive tag. Even if an item is tagged in `#guidetome:guide_books` or added to `extraBookItemIds`, structural safety, global exclusions, and `#guidetome:absorb_blocklist` still prevent absorption — including during deliberate crafting.

---

## Built-in mod integrations

All built-in integrations detect target mods at runtime and carry **zero hard compile dependencies**.

| Mod / System | System ID(s) | What is supported |
|---|---|---|
| **Patchouli** | `guidetome:patchouli` | Generic `patchouli:guide_book` stacks (`PATCHOULI_DIRECT`) and custom book items registered in Patchouli's `BookRegistry` (such as Botania's *Lexica Botania* or Ars Nouveau's *Worn Notebook*), opened via `NATIVE_ITEM_USE` so advancements and sounds fire normally |
| **Tinkers' Construct** (`tconstruct`) | `guidetome:tinkers/<book>` | All 6 books: *Materials and You*, *Puny Smelting*, *Mighty Smelting*, *Fantastic Foundry*, *Encyclopedia of Tinkering*, and *Tinkers' Gadgetry* |
| **Minecraft Comes Alive** (`mca`) | `guidetome:mca/<item>` | Automatically discovers `mca` items whose path contains `book`, `family_tree`, `dictionary`, or `registry` |
| **Better Animals Plus** (`betteranimalsplus`) | `guidetome:betteranimalsplus/animal_dictionary` | `betteranimalsplus:animal_dictionary` |
| **Immersive Engineering** (`immersiveengineering`) | `guidetome:immersiveengineering/manual` | `immersiveengineering:manual` (*Engineer's Manual*) |
| **Integrated Dynamics** (`integrateddynamics`) | `guidetome:integrateddynamics/on_the_dynamics_of_integration` | `integrateddynamics:on_the_dynamics_of_integration` (*On the Dynamics of Integration*) |
| **EvilCraft** (`evilcraft`) | `guidetome:evilcraft/origins_of_darkness` | `evilcraft:origins_of_darkness` (*Origins of Darkness*) |
| **Modonomicon** (`modonomicon`) | `guidetome:modonomicon` | NBT-aware adapter keyed on `"modonomicon:book_id"` (plus default-instance fallback and `occultism:dictionary_of_spirits`); blank untagged templates are ignored |
| **Vanilla Books** | `guidetome:vanilla` | **Crafting-only** (never auto-absorbed; `identify()` always returns empty so it only handles display/opening/extraction for crafted vanilla books): `book`, `writable_book`, `written_book`, `enchanted_book`, and `knowledge_book` |

---

## Keyword catch-all (`HeuristicBookAdapter`)

When `absorbUnknownBooks` is `true` (the default), items not claimed by an explicit adapter or `#guidetome:guide_books` are checked by the keyword catch-all.

### Default documentation keywords

An item is matched if its registry path contains any of these case-insensitive substrings (`bookKeywords`):

`book`, `manual`, `guide`, `guidebook`, `lexicon`, `tome`, `dictionary`, `codex`, `almanac`, `journal`, `encyclopedia`, `compendium`, `handbook`, `grimoire`, `primer`

*(Note: `knowledge` is intentionally excluded from default keywords to avoid false positives on consumable progression scrolls and knowledge fragments.)*

### What the catch-all skips automatically

Even before checking keywords, `HeuristicBookAdapter` ignores:

- Any `BlockItem` (bookshelves, lecterns, decorative blocks)
- Items in the `guidetome` namespace
- Items in `#guidetome:absorb_blocklist`
- Items in `bookBlocklist` (built-in defaults: the 5 vanilla books, `magicnpcs:school_tome`, and 7 blank Patchouli/Modonomicon template items) or `bookBlocklistMods` (built-in defaults: `irons_spellbooks`, `ars_nouveau`, `scriptor`, `rpg_lore`, `occultism`)
- Damageable items or live-enchanted items
- Items carrying meaningful NBT (any NBT key other than `Damage`, `RepairCost`, `HideFlags`, `display`, or `guidetome:virtual`)
- Items whose registry path contains any **functional marker substring**:
  `spell`, `scroll`, `caster`, `focus`, `rune`, `wand`, `skill`, `level`, `experience`, `xp`, `summon`, `ability`, `upgrade`, `necromancer`

> **Rescuing a false negative:** The functional path substring list is advisory for the catch-all only. If a legitimate guide book contains a word like `rune` or `spell` in its ID and has no functional traits, add it to `#guidetome:guide_books`, `extraBookItemIds`, or a datapack book definition (`data/<ns>/guidetome/books/*.json`).

---

## Unbreakable structural safety layer

`FunctionalItemDetector` inspects items statically (never calling `use()`) before adapters run and **cannot be bypassed** by tags, config entries, or crafting:

- **Damageable items** (`stack.isDamageableItem()`)
- **Live-enchanted items** (`stack.isEnchanted()`; note that vanilla `enchanted_book` uses `StoredEnchantments`, not live `Enchantments`)
- **Edible items** (`stack.getItem().isEdible()`)
- **Apotheosis tomes:** All 12 known Apotheosis enchanting/scrapping/extraction tome IDs (`boots_tome`, `bow_tome`, `chestplate_tome`, `helmet_tome`, `leggings_tome`, `fishing_tome`, `other_tome`, `pickaxe_tome`, `weapon_tome`, `scrap_tome`, `improved_scrap_tome`, `extraction_tome`) **and** all 4 Apotheosis tome Java class hierarchies (`TomeItem`, `ScrappingTomeItem`, `ImprovedScrappingTomeItem`, `ExtractionTomeItem`), automatically protecting addon subclasses under other mod IDs
- **Iron's Spells 'n Spellbooks:** When `irons_spellbooks` is installed, a reflective probe rejects any `IScroll`, any `SpellBook` or `ISpellbook` implementation, and any item where `ISpellContainer.isSpellContainer(stack)` is true — protecting all Iron's Spells addons automatically

## Built-in global hard exclusions

On every load and reload, `AbsorptionPolicy` merges your configured `absorbExclusionItems` and `absorbExclusionMods` with these built-in safety protections so upgrading an older config file never leaves functional items unprotected:

- **Built-in excluded namespaces (`DEFAULT_ABSORB_EXCLUSION_MODS`):** `scriptor`, `goetyawaken`, `wrd`
- **Built-in excluded items (`DEFAULT_ABSORB_EXCLUSION_ITEMS`):**
  - `guidetome:guide_tome` (prevents self-absorption)
  - All 12 known `apotheosis:*` enchanting, scrapping, and extraction tomes
  - `epicfight:skillbook`
  - `runicskills:leveling_book`
  - `legendary_additions:experience_book`
  - `alexscaves:cave_codex`
  - `art_of_forging:esoteric_codex`
  - `aylelrpgdrops:mark_grimoire`, `aylelrpgdrops:recall_grimoire`
  - `customnpcs:nbt_book`
  - `dungeons_and_combat:combat_style_manual`
  - `uniqueaccessories:ninjutsu_manual`
  - `cthulhufishing:cthulhu_grimoire`
  - `threateningly_mobs:skeleton_book`
  - `celestisynth:celestial_spell_book`
  - `dacxirons:divine_manuscript_spell_book`
  - `sgjourney:archeologist_notebook`
  - `jsg:notebook`, `jsg:page_notebook_empty`, `jsg:page_notebook_filled`
  - `valoria:summon_book`, `valoria:crystal_summon_book`, `valoria:necromancer_grimoire`
  - `goety:infernal_tome`, `goety:grimoire_of_goodwill`, `goety:grimoire_of_grounding`, `goety:grimoire_of_grudges`
  - `magicnpcs:school_tome`
  - `rpg_lore:lore_book`, `rpg_lore:lore_codex`
