# Compatibility

Guide Tome is built to run safely alongside large Forge 1.20.1 modpacks without requiring any third-party mod at startup or compile time.

## Optional mod integrations

| Mod | Version | Integration type | Behavior |
|---|---|---|---|
| **Curios** | `[5.9.1,)` (`5.9.1+1.20.1`) | Data + guarded `CuriosApi.registerCurio` | Adds a dedicated `guide_tome` curio slot (`order: 210`, `size: 1`, `drop_rule: ALWAYS_KEEP`). Newly granted or respawned tomes prefer the empty curio slot before inventory; pressing `R` (`Open Guide Tome`) works while equipped. Without Curios, no Curios classes load and the slot data files are ignored. |
| **Patchouli** | `[1.20.1,)` | Reflective (`PatchouliGuideAdapter`, `ordering="AFTER"`) | Recognizes both generic `patchouli:guide_book` stacks (`PATCHOULI_DIRECT`) and custom book items from `BookRegistry` (`NATIVE_ITEM_USE`). Revalidates the custom-item map on datapack sync (`OnDatapackSyncEvent`). |
| **Iron's Spells 'n Spellbooks** | `1.20.1` (`irons_spellbooks`) | Reflective probe (`IronsSpellbooksDetector`) | Protects `IScroll`, `SpellBook`, and `ISpellContainer.isSpellContainer` items (including third-party Iron's Spells addons) before any adapter or tag runs. |
| **Apotheosis** | `1.20.1` (`apotheosis`) | ID set + class hierarchy name check | Protects all 12 Apotheosis enchanting/scrapping/extraction tomes and subclasses of `TomeItem`, `ScrappingTomeItem`, `ImprovedScrappingTomeItem`, and `ExtractionTomeItem` (including addons). |
| **Tinkers' Construct** | `1.20.1` (`tconstruct`) | Item-based adapters (`100`) | Registers all 6 Tinkers' manuals automatically. |
| **Minecraft Comes Alive** | `1.20.1` (`mca`) | Namespace scan (`100`) | Registers MCA books (`book`, `family_tree`, `dictionary`, `registry`). |
| **Modonomicon** | `1.20.1` (`modonomicon`) | Namespace scan (`100`) | Registers Modonomicon book items (`book`, `modonomicon`). |
| **Better Animals Plus**, **Immersive Engineering**, **Integrated Dynamics**, **EvilCraft** | `1.20.1` | Item-based adapters (`100`) | Explicitly registers `animal_dictionary`, `manual`, `on_the_dynamics_of_integration`, and `origins_of_darkness`. |

### Curios and death behavior

With Curios installed, the `guide_tome` slot uses `ALWAYS_KEEP` on both the datapack slot (`data/guidetome/curios/slots/guide_tome.json`) and the item's `ICurioItem#getDropRule`. Because Curios leaves the equipped tome in its slot on death, it never enters `LivingDropsEvent`, avoiding any conflict with `SoulboundHandler` (which handles tomes carried in your regular inventory).

---

## Multiplayer and client/server synchronization

- **Network channel & protocol:** `guidetome:main`, **protocol version `6`** (unchanged across `0.9.0`–`1.0.3`). Both client and server must match protocol `6`; mismatched peers (such as `0.8.x` or older) are refused cleanly at login.
- **Server-authoritative storage:** All unlocks, favorites, pause state, extractions, copies, and crafting absorptions are validated and persisted on the server inside the `IGuideTomeData` player capability, then synced to the owning client.
- **Abuse & rate protection:** Server packet handlers bound datapack sync counts (`4096` definitions max, `256`-char name max) and enforce per-player token-bucket rate limits (`maxFavoriteTogglesPerSecond` for favorites, `10/sec` for pause toggles and book copying).
- **Client logout cleanup:** `ClientLifecycleHandler` clears `ClientDataCache` on `ClientPlayerNetworkEvent.LoggingOut`, preventing one world or server's library from briefly appearing when switching worlds.
- **Dedicated-server isolation (`1.0.3`):** `UseSimulator` checks `Player#isLocalPlayer()` instead of referencing client-only player classes, leaving zero `net/minecraft/client/` bytecode outside `com.otectus.guidetome.client` (verified by `ServerSideIsolationTest`).
- **What does and doesn't sync:**
  - **Synced automatically:** Unlocked book keys, retained `ItemStack`s, favorites, pause toggle, and datapack book definitions (`data/<namespace>/guidetome/books/*.json`).
  - **Not synced by Forge:** `config/guidetome-common.toml` (`extraBookItemIds`, `bookKeywords`, `bookBlocklist*`). On a dedicated server, if you define extra books via config rather than datapack, keep client and server configs aligned (or use datapack definitions instead — see [Pack Authors](PACK_AUTHORS.md#datapack-book-definitions)).

---

## Developer API and IMC (`API_VERSION = 4`)

Other mods can integrate with Guide Tome either via a compile dependency or dependency-free Inter-Mod Comms (`FMLCommonSetupEvent` / `InterModEnqueueEvent`).

### Direct API

Register a `GuideSystemAdapter` with `GuideTomeAPI.registerAdapter(adapter)`:

- `systemId()` — unique `ResourceLocation` for your guide system.
- `priority()` — integer precedence (default `100`; `#guidetome:guide_books` is `50`; heuristic catch-all is `0`).
- `identify(ItemStack)` — return `Optional<BookKey>` if the stack belongs to your system.
- `open(BookKey, Player)` / `open(BookKey, Player, ItemStack)` — open the manual UI client-side.
- `openServer(BookKey, ServerPlayer)` / `openServer(BookKey, ServerPlayer, ItemStack)` — optional server-side open logic (defaults to replaying `use()` via `UseSimulator`; override to a no-op if client-only).
- `displayName(...)`, `displayIcon(...)`, and optional `supportsBulkEnumeration()` / `enumerateAll()`.

Query player library state via `GuideTomeAPI.isBookUnlocked(player, key)`, `getUnlockedBooks(player)`, `unlockBook(...)`, `lockBook(...)`, and `isAbsorptionPaused(player)`.

### Inter-Mod Comms (no compile dependency)

Send IMC messages targeting `"guidetome"`:

```java
// Register a full GuideSystemAdapter:
InterModComms.sendTo("guidetome", "register_adapter", () -> myAdapterInstance);

// Register a single openable book (uses openWith as both the GUI icon and UseSimulator opener):
InterModComms.sendTo("guidetome", "register_book",
        () -> new ImcBook(new BookKey(systemId, bookId), new ItemStack(myBookItem)));

// Or register a message-only static entry with a plain BookKey:
InterModComms.sendTo("guidetome", "register_book",
        () -> new BookKey(systemId, bookId));
```
