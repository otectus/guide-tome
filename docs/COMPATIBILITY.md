# Compatibility (Minecraft 1.21.1 NeoForge)

Guide Tome runs completely standalone with **zero required mod dependencies** and integrates safely with major 1.21.1 NeoForge guidebook frameworks, equipment slots, and modpacks.

## Verified guidebook & dependency compatibility matrix

| Mod / System | 1.21.1 NeoForge Availability | Integration Type | Verified Behavior & Notes |
|---|---|---|---|
| **Curios API** (`curios`) | Official (`9.x+1.21.1`, tested with `9.5.1` & `9.6.1`) | Data + guarded `CuriosApi.registerCurio` | Adds wearable `guide_tome` curio slot (`order: 210`, `size: 1`, `drop_rule: ALWAYS_KEEP`). Newly granted and respawned tomes prefer the empty curio slot; `R` keybind works while equipped. Without Curios, no Curios classes load and slot data is ignored. |
| **Patchouli** (`patchouli`) | Official (`1.21.1-93-NEOFORGE`) | Reflective (`PatchouliGuideAdapter`, `ordering="AFTER"`) | Reads the `patchouli:book` `DataComponentType` (with legacy `custom_data` fallback) for generic `patchouli:guide_book` stacks (`PATCHOULI_DIRECT`), and walks `BookRegistry` for custom book items (`NATIVE_ITEM_USE`, e.g., Immersive Brewing/Smithing/Jewelry, Ars Nouveau). Rebuilds on `OnDatapackSyncEvent`. Blank componentless `patchouli:guide_book` templates are left unabsorbed. |
| **GuideME & Applied Energistics 2** (`guideme`, `ae2`) | Official (`21.1.22`, AE2 `19.2.20`) | Component-aware (`GuideMeAdapter`, zero compile dep) | Reads `guideme:guide_id` on `guideme:guide` and recognizes AE2's dedicated `ae2:guide` under one deduplicated `BookKey` (`guidetome:guideme::ae2:guide`), opening `GuideScreen` natively (verified live with AE2 3D scenes). Blank componentless `guideme:guide` templates stay unabsorbed. |
| **Modonomicon & Occultism** (`modonomicon`, `occultism`) | Official (`1.124.1`, Occultism `1.228.0`) | Component-aware (`ModonomiconGuideAdapter`) + namespace blocklist | Reads `modonomicon:book_id` (plus default-instance fallback and `occultism:dictionary_of_spirits`), opening `BookParentNodeScreen` natively with progression gating intact. Blank templates and all 15 Occultism functional spirit books (`book_of_binding_*`, `book_of_calling_*`, `taboo_book`) stay unabsorbed. |
| **Ars Nouveau** (`ars_nouveau`) | Official (`5.13.x`, tested with `5.13.1.1400`) | Explicit adapter (`guidetome:ars_nouveau/worn_notebook`) + Patchouli + namespace blocklist | *Worn Notebook* (`ars_nouveau:worn_notebook`) is recognized and opened natively both with and without Patchouli. All Ars spell books, `caster_tome`, `annotated_codex`, and bookwyrm charms remain protected. |
| **Apothic Enchanting & Apotheosis** (`apothic_enchanting`, `apotheosis`) | Official (`1.6.4` / `8.9.0`) | Structural safety (`FunctionalItemDetector`) + Patchouli | All 12 `apothic_enchanting:*` enchanting/scrapping/extraction tomes, all 12 legacy `apotheosis:*` IDs, and all 8 Java class hierarchies (`dev.shadowsoffire.apothic_enchanting.objects.*` and `dev.shadowsoffire.apotheosis.ench.objects.*`) are hard-protected (`APOTHEOSIS_TOME`). Apotheosis's *Chronicle of Shadows* (Patchouli book) remains absorbable. |
| **Iron's Spells 'n Spellbooks** (`irons_spellbooks`) | Official (`1.21.1-3.16.4`) | Reflective structural probe (`IronsSpellbooksDetector`) | Protects `IScroll`, `SpellBook`, `ISpellbook`, and `ISpellContainer.isSpellContainer` (including third-party addons) before any adapter, tag, or crafting rule runs. |
| **Minecraft Comes Alive Reborn** (`mca`) | Official (`7.8.x+1.21.1`, tested with `7.8.6`) | `McaBookAdapter` namespace scan (`100`) | Registers all 13 MCA manuals, lore books, *Civil Registry*, and *Family Tree*; opens `ExtendedWrittenBookItem` directly into `ExtendedBookScreen` with full retained components (verified live on `mca:book_romance`) while preserving `UseSimulator` for other MCA items. |
| **Immersive Engineering** (`immersiveengineering`) | Official (`1.21.1` NeoForge) | Item-based adapter (`100`) | Registers `immersiveengineering:manual` (*Engineer's Manual*). |
| **Integrated Dynamics** (`integrateddynamics`) | Official (`1.21.1` NeoForge) | Item-based adapter (`100`) | Registers `integrateddynamics:on_the_dynamics_of_integration`. |
| **EvilCraft** (`evilcraft`) | Official (`1.21.1` NeoForge) | Item-based adapter (`100`) | Registers `evilcraft:origins_of_darkness`. |
| **Tinkers' Construct** (`tconstruct`) | Community / unofficial `1.21.1` builds only | Runtime-gated item adapters (`100`) | Registers the 6 standard manuals only if `tconstruct` is loaded and each item exists; safely skipped otherwise. |
| **Immersive Brewing / Smithing / Jewelry** | Official portfolio `1.21.1` NeoForge (`1.5.0`, `1.3.6`, `1.4.1`) | Patchouli `BookRegistry` (`NATIVE_ITEM_USE`) | Automatically indexed and recognized: `immersive_brewing:brewers_notebook`, `immersive_smithing:smithing_guide`, `immersive_jewelry:jewelers_handbook`. |
| **MCA Crime / MCA Activities** | Official portfolio `1.21.1` NeoForge | Keyword catch-all (`HeuristicBookAdapter`) | `mcacrime:field_guide` and `mcaactivities:activity_journal` remain absorbable via native `use()`. |
| **Magic NPCs** (`magicnpcs`) | Official portfolio `1.21.1` NeoForge (`1.0.0`) | Built-in hard exclusion + heuristic blocklist | `magicnpcs:school_tome` is hard-protected so it stays physical for teaching/inspecting NPCs. |
| **Runic Skills** (`runicskills`) | Official portfolio `1.21.1` NeoForge (`2.5.4`) | Built-in hard exclusion | `runicskills:leveling_book` is hard-protected so XP storage/withdrawal remains intact. |
| **RPG Lore** (`rpg_lore`) | Official portfolio `1.21.1` NeoForge (`2.2.2`) | Built-in hard exclusion + heuristic blocklist | `rpg_lore:lore_book` and `rpg_lore:lore_codex` are excluded by default so collected lore stays in RPG Lore's own Lore Codex (both Curios slots coexist cleanly without conflict). |
| **Better Animals Plus** | **No 1.21.1 NeoForge release** | Omitted on 1.21.1 | Platform difference from Forge 1.20.1; can still be added via datapack or `extraBookItemIds` if ported later. |

### Curios and death behavior

With Curios installed, the `guide_tome` slot uses `ALWAYS_KEEP` on both the datapack slot (`data/guidetome/curios/slots/guide_tome.json`) and the item's `ICurioItem#getDropRule` (4-arg 1.21.1 signature). Because Curios leaves the equipped tome in its slot on death, it never enters `LivingDropsEvent`, avoiding any conflict with `SoulboundHandler` (which handles tomes carried in regular inventory).

---

## Platform-specific differences (Forge 1.20.1 → NeoForge 1.21.1)

- **Data Components instead of ItemStack NBT:** Extraction and virtual markers use native `DataComponentType<Unit>` components (`guidetome:extracted`, `guidetome:virtual`), with backward-compatible recognition and cleanup for legacy `minecraft:custom_data` `"guidetome:extracted"` entries.
- **Data Attachments instead of Forge Capabilities:** Per-player libraries live in NeoForge's `guidetome:player_data` `AttachmentType<GuideTomeData>` with `.copyOnDeath()`.
- **Lossless absent-mod stack preservation:** When an optional guidebook mod is temporarily removed and its retained `ItemStack` cannot parse on world load, Guide Tome preserves the raw serialized NBT tag so re-saving does not destroy recoverable book data while the mod is absent.
- **Singular datapack folders:** Item tags live in `data/<ns>/tags/item/` (including `data/curios/tags/item/guide_tome.json`) and recipes live in `data/guidetome/recipe/`.
- **Built-in Config GUI:** NeoForge's `ConfigurationScreen` is registered automatically via `IConfigScreenFactory`, so players can edit both common and client configs from **Mods → Guide Tome → Config**.
- **GuideME & Modonomicon:** Added dedicated component-aware 1.21.1 adapters (`guideme:guide_id`, `modonomicon:book_id`); omitted Better Animals Plus (no 1.21.1 NeoForge release).

---

## Multiplayer and client/server synchronization

- **Custom payloads & protocol:** Registered via `RegisterPayloadHandlersEvent` under **protocol version `"6"`** (`guidetome:sync_data`, `unlock_book`, `open_book`, `toggle_favorite`, `sync_favorite`, `extract_book`, `copy_book`, `set_absorption_paused`, `sync_absorption_paused`, `sync_book_defs`). Mismatched peers are refused cleanly at login.
- **Server-authoritative storage:** All unlocks, favorites, pause state, extractions, copies, and crafting absorptions are validated and persisted server-side inside the `guidetome:player_data` attachment and synced over `RegistryFriendlyByteBuf` (`ItemStack.OPTIONAL_STREAM_CODEC` preserves all 1.21.1 components even during login before the client level exists).
- **Abuse & rate protection:** Network decoders enforce hard caps (`MAX_BOOKS = 16384`, `MAX_DEFS = 4096`, `MAX_NAME_LENGTH = 256`) before allocating collections, and server handlers enforce per-player token-bucket rate limits (`maxFavoriteTogglesPerSecond` for favorites, `10/sec` for pause toggles and book copying).
- **Client logout cleanup:** `ClientLifecycleHandler` clears `ClientDataCache` on `ClientPlayerNetworkEvent.LoggingOut`.
- **Dedicated-server isolation:** Zero `net/minecraft/client/` bytecode references exist outside `com.otectus.guidetome.client` (verified by `ServerSideIsolationTest` and live NeoForge dedicated-server runs).
- **What does and doesn't sync:**
  - **Synced automatically:** Unlocked book keys, retained `ItemStack`s with components, favorites, pause toggle, and datapack book definitions (`data/<namespace>/guidetome/books/*.json`).
  - **Not synced by NeoForge:** `config/guidetome-common.toml`. On a dedicated server, prefer datapack book definitions for custom single-item books so clients stay synced automatically.

---

## Developer API and IMC (`API_VERSION = 4`)

Other mods can integrate via a compile dependency or dependency-free Inter-Mod Comms (`FMLCommonSetupEvent` / `InterModEnqueueEvent`).

### Direct API

Register a `GuideSystemAdapter` with `GuideTomeAPI.registerAdapter(adapter)`:

- `systemId()` — unique `ResourceLocation` for your guide system.
- `priority()` — integer precedence (default `100`; `#guidetome:guide_books` is `50`; heuristic catch-all is `0`).
- `identify(ItemStack)` — return `Optional<BookKey>` if the stack belongs to your system.
- `open(BookKey, Player)` / `open(BookKey, Player, ItemStack)` — open the manual UI client-side.
- `openServer(BookKey, ServerPlayer)` / `openServer(BookKey, ServerPlayer, ItemStack)` — optional server-side open logic (defaults to replaying `use()` via `UseSimulator`; override to a no-op if client-only).
- `displayName(...)`, `displayIcon(...)`, and optional `supportsBulkEnumeration()` / `enumerateAll()`.

### Inter-Mod Comms (no compile dependency)

```java
// Register a full GuideSystemAdapter:
InterModComms.sendTo("guidetome", "register_adapter", () -> myAdapterInstance);

// Register a single openable book:
InterModComms.sendTo("guidetome", "register_book",
        () -> new ImcBook(new BookKey(systemId, bookId), new ItemStack(myBookItem)));

// Or register a message-only static entry:
InterModComms.sendTo("guidetome", "register_book",
        () -> new BookKey(systemId, bookId));
```
