# Library & Absorption

This page covers how the **Guide Tome** item behaves, how automatic and crafting absorption work, and how to use every control in the library interface on **Minecraft 1.21.1 NeoForge**.

## The Guide Tome item

| Property | Value |
|---|---|
| **Registry ID** | `guidetome:guide_tome` |
| **Stack size** | `1` |
| **Rarity** | `EPIC` |
| **Fire / lava resistance** | Fire-resistant (`fireResistant()`) |
| **Creative tabs** | **Guide Tome** (`guidetome:main`) and **Tools & Utilities** |
| **Crafting recipe (to obtain)** | None — granted once on first world join (or via `/guidetome give`) |

Your unlocked books, favorites, and pause toggle are stored in a **per-player server data attachment** (`guidetome:player_data`, configured with `copyOnDeath()`), not inside the physical item. Even if you lose or destroy your tome, your library stays intact.

### Keeping the tome on death

- **With Curios installed:** When worn in the `guide_tome` Curios slot, the tome has the `ALWAYS_KEEP` drop rule (declared on both the slot and `GuideTomeCurio#getDropRule`). It remains in the slot across death regardless of the `keepInventory` gamerule or Curios' own `keepCurios` setting.
- **In your inventory (with or without Curios):** On death, `SoulboundHandler` intercepts any `guidetome:guide_tome` stacks in your death drops, stashes the count in your player attachment, and `CapabilityEvents#onPlayerClone` restores them to the respawned player (Curios slot first if empty, then inventory, then dropped at your feet).

---

## Using the library screen

Opening the Guide Tome displays a centered 300×214 vanilla-style textured panel with:

- **Search bar:** Focused automatically on open. Filters entries case-insensitively by display name and preserves your search query and scroll position if you resize the game window.
- **Book list (6 visible rows at a time):**
  - Shows each book's real item icon (including enchantment glint and component-driven custom models) and its actual title (including `WrittenBookContent` titles and GuideME/Modonomicon/Patchouli titles).
  - **Favorites** are sorted alphabetically at the top with a filled star; remaining books follow alphabetically. Hovering any row reveals a faint star outline as a reminder that right-click toggles favorite status.
  - **Left-click a row** to open the original manual's native UI. Custom Patchouli books (such as Immersive Brewing's *Brewer's Notebook* or Botania's *Lexica Botania*) replay their own right-click on both client and server, so first-use advancements and sounds trigger normally.
  - **Right-click a row** to favorite or unpin the book.
  - **Copy icon** (left icon on each row): Prints a spare physical copy while keeping the entry in your library. Keeps the screen open so you can click multiple times when stocking a library.
  - **Extract icon** (right icon on each row): Returns the retained physical book and removes the entry from your library, closing the screen immediately to avoid stale clicks.
- **Unlocked counter:** Displays `%s book(s) unlocked` above the bottom button row.
- **Absorb: On / Off button:** Toggles per-player automatic absorption on or off. Persists across death, dimension changes, and relogging.
- **Done button (or `Esc`):** Closes the screen without pausing singleplayer.

---

## How automatic absorption works

Guide Tome captures documentation through multiple server-side channels so books from almost any source enter your library without inventory clutter:

| Channel | When it triggers | Respects `Absorb: Off`? |
|---|---|---|
| **Ground pickup** | Picking up an eligible item entity (`ItemEntityPickupEvent.Pre`, respecting pickup delay and target UUID, when `absorbOnPickup = true`) | Yes |
| **Crafting & smelting** | End of the server tick after crafting or smelting (`absorbOnCraft = true`), inspecting your inventory, offhand, and carried cursor | Yes |
| **Container close** | Closing any chest, reward screen, or other container | Yes |
| **Login sweep** | One tick after logging into a world | Yes |
| **Periodic safety sweep** | Every `sweepIntervalTicks` (default `20` ticks / 1 second), staggered across players | Yes |

### Deduplication, stack conservation, and component fidelity

- **One item consumed, only on first unlock:** Guide Tome only removes **1 item** from a stack when storing a book key that was not already in your library (`ADDED`).
- **Duplicates and failures stay physical:** If you already own that book key (`ALREADY_HAD`) or if storage fails (`FAILED`), Guide Tome leaves the physical item(s) untouched.
- **Retained 1.21.1 data components:** For each unlocked entry, Guide Tome stores a 1-item copy of the original `ItemStack` with all its 1.21.1 data components (`WrittenBookContent`, `WritableBookContent`, `ItemEnchantments`, `patchouli:book`, `guideme:guide_id`, `modonomicon:book_id`, `custom_data`, etc.).
- **Absent-mod preservation:** If an optional guidebook mod is temporarily removed, raw serialized stack NBT is preserved until the mod returns instead of being silently discarded on world save.

---

## Deliberate crafting absorption (`guidetome:tome_absorb`)

You can deliberately file books into the tome using either your **2×2 inventory crafting grid** or a **3×3 crafting table** (controlled by `absorbViaCrafting`, enabled by default).

```text
+---------------+---------------+
|  Guide Tome   |   Book #1     |   ===>   Guide Tome
+---------------+---------------+          (books added to your library)
|   (Book #2)   |   (empty)     |
+---------------+---------------+
```

### Rules and accepted items

- **Grid contents:** Exactly **1 Guide Tome** plus **1 or more valid books**, in any slot arrangement.
- **No accidental consumption:** If *any* non-empty slot holds an unrecognized or hard-excluded item, the recipe produces no output at all.
- **Safe duplicates & reload resilience:** Previewing the craft never alters your library. On craft completion, only books newly added (`ADDED`) are consumed; duplicates, failed stores, or items excluded by a mid-craft config reload remain safely in their crafting grid slot with exact count and components intact.
- **Works while absorption is paused:** Deliberate crafting ignores the **Absorb: Off** toggle.
- **Accepts previously extracted books:** Unlike ambient absorption, crafting explicitly accepts books carrying `guidetome:extracted` (or legacy `custom_data` markers) and clears the marker on the stored copy.
- **Accepts the vanilla book family** (when `craftingAcceptsVanillaBooks = true`): `minecraft:book`, `minecraft:writable_book`, `minecraft:written_book`, `minecraft:enchanted_book`, and `minecraft:knowledge_book`.

Vanilla books are **never** absorbed automatically off the ground or from loot. Each distinct vanilla book is keyed by an 8-character SHA-256 digest of its canonical 1.21.1 `DataComponentPatch`, so two different written books, books-and-quills, or enchanted books become separate rows. Left-clicking a written book or book-and-quill opens Minecraft's native book reader; enchanted, plain, and knowledge books are stored safely for extraction.

---

## Extracting, copying, and reabsorbing

### Extracting a book

Clicking **Extract** (requires `allowBookExtraction = true`, default `true`):

1. Materializes 1 item from the entry's retained `ItemStack` (preserving every 1.21.1 data component).
2. Stamps the physical stack with the native `guidetome:extracted` data component.
3. Places the item in your inventory (or drops it at your feet if your inventory is full).
4. Removes the entry from your library only after delivery succeeds.

Extracted books display a two-line tooltip:

- *Protected from automatic Guide Tome absorption*
- *Craft with a Guide Tome, or sneak-use the Tome with this in your offhand, to reabsorb*

### Copying a book

Clicking **Copy** (requires `allowBookCopying = true`, default `true`):

1. Charges `bookCopyCost` plain, component-free `minecraft:book` items from your main inventory (default `1`; `0` in Creative mode, or if `bookCopyCost = 0`). Renamed or component-modified books are never spent as payment.
2. Delivers 1 physical copy carrying `guidetome:extracted` (so it stays physical in lecterns, item frames, or shelves) while **keeping** the entry in your library.
3. Rate-limited server-side to 10 copy requests per second.

**What cannot be copied:** `minecraft:enchanted_book`, `minecraft:knowledge_book`, any stack carrying `DataComponents.STORED_ENCHANTMENTS`, any globally excluded or functional item, and any legacy entry whose item is no longer recognized under its original key. Use **Extract** to retrieve those items instead.

### Reabsorbing an extracted or copied book

1. **Craft it with the Guide Tome** in any 2×2 or 3×3 crafting grid, or
2. **Sneak + Right-click** while holding the **Guide Tome in your main hand** and the **extracted book in your offhand**.

Only an operator running `/guidetome unmark [<target>]` clears `guidetome:extracted` in-place without consuming the book.
