# Library & Absorption

This page covers how the **Guide Tome** item behaves, how automatic and crafting absorption work, and how to use every control in the library interface.

## The Guide Tome item

| Property | Value |
|---|---|
| **Registry ID** | `guidetome:guide_tome` |
| **Stack size** | `1` |
| **Rarity** | `EPIC` |
| **Fire / lava resistance** | Fire-resistant (`fireResistant()`) |
| **Creative tabs** | **Guide Tome** (`guidetome:main`) and **Tools & Utilities** |
| **Crafting recipe (to obtain)** | None — granted once on first world join (or via `/guidetome give`) |

Your unlocked books, favorites, and pause toggle are stored in a **per-player server capability**, not inside the physical item's NBT. Even if you lose or destroy your tome, your library stays intact.

### Keeping the tome on death

- **With Curios installed:** When worn in the `guide_tome` Curios slot, the tome has the `ALWAYS_KEEP` drop rule (declared on both the slot and the item). It remains in the slot across death regardless of the `keepInventory` gamerule or Curios' own `keepCurios` setting.
- **In your inventory (with or without Curios):** On death, Guide Tome intercepts any `guidetome:guide_tome` stacks in your death drops, stashes the count in your player capability, and restores them on respawn (Curios slot first if empty, then inventory, then dropped at your feet).

---

## Using the library screen

Opening the Guide Tome displays a centered 300×214 panel with:

![Guide Tome library modal listing unlocked vanilla manuals with Copy, Extract, Search, and Absorb toggles](/screenshots/docs/guide-tome/guide-tome-library-screen.webp "Search, copy, or re-extract any absorbed manual directly inside the unified Guide Tome UI.")

- **Search bar:** Focused automatically on open. Filters entries case-insensitively by display name and preserves your search query and scroll position if you resize the game window.

![Guide Tome library screen filtered by typing enchant in the search bar, showing Enchanted Book with Copy and Extract buttons](/screenshots/docs/guide-tome/guidetome-search-filtered-screen.webp "Filter large collections live by typing in the search bar.")

- **Book list (6 visible rows at a time):**
  - Shows each book's real item icon (including enchantment glint for retained enchanted books) and its actual title (including custom written-book titles).
  - **Favorites** are sorted alphabetically at the top with a filled star; remaining books follow alphabetically. Hovering any row reveals a faint star outline as a reminder that right-click toggles favorite status.
  - **Left-click a row** to open the original manual's native UI. Custom Patchouli books (such as Botania's *Lexica Botania*) replay their own right-click on both client and server, so first-use advancements and sounds trigger normally.
  - **Right-click a row** to favorite or unpin the book.
  - **Copy icon** (left icon on each row): Prints a spare physical copy while keeping the entry in your library. Keeps the screen open so you can click multiple times when stocking a library.
  - **Extract icon** (right icon on each row): Returns the retained physical book and removes the entry from your library, closing the screen immediately to avoid stale clicks.
  - *(Note: Copy and Extract icons stay visible even if disabled in the server's common config; clicking a disabled button displays a server chat message.)*
- **Unlocked counter:** Displays `%s book(s) unlocked` above the bottom button row.
- **Absorb: On / Off button:** Toggles per-player automatic absorption on or off (confirmed in chat and rate-limited to `10/sec`). Persists across death, dimension changes, and relogging.
- **Done button (or `Esc`):** Closes the screen without pausing singleplayer.

---

## How automatic absorption works

Guide Tome captures documentation through multiple server-side channels so books from almost any source enter your library without inventory clutter:

| Channel | When it triggers | Respects `Absorb: Off`? |
|---|---|---|
| **Ground pickup** | Picking up an item entity (`absorbOnPickup = true`) | Yes |
| **Crafting & smelting** | End of the server tick after crafting or smelting (`absorbOnCraft = true`), inspecting your inventory, offhand, and carried cursor | Yes |
| **Container close** | Closing any chest, reward screen, or other container | Yes |
| **Login sweep** | Deferred via server task immediately after logging into a world so capabilities attach first | Yes |
| **Periodic safety sweep** | Every `sweepIntervalTicks` (default `20` ticks / 1 second), staggered across players; checks main inventory, offhand, and carried cursor | Yes |

### Deduplication and stack conservation

- **One item consumed, only on first unlock:** Guide Tome only removes **1 item** from a stack when storing a book key that was not already in your library (`ADDED`).
- **Duplicates and failures stay physical:** If you already own that book key (`ALREADY_HAD`) or if storage fails (`FAILED`), Guide Tome leaves the physical item(s) untouched.
- **Legacy config note:** The older `absorbWholeStack` config option is deprecated and ignored — Guide Tome always conserves extra copies and never destroys stacks of duplicates.
- **Retained data:** For each unlocked entry, Guide Tome keeps a 1-item copy of the original `ItemStack` (including its NBT) so opening and extracting restore the real book. If an older save lacks the retained stack for an entry, picking up or absorbing another copy backfills it silently without showing a second unlock toast.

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

- **Grid contents:** Exactly **1 Guide Tome** plus **1 or more valid books**, in any slot arrangement. The output copies your input Guide Tome, so any custom anvil name or mod NBT on the tome is preserved.
- **No accidental consumption:** If *any* non-empty slot holds an unrecognized or hard-excluded item, the recipe produces no output at all.
- **Safe duplicates:** Previewing the craft never alters your library. On craft completion, only books newly added (`ADDED`) are consumed; duplicates or books that fail to store remain in their crafting grid slot.
- **Works while absorption is paused:** Deliberate crafting ignores the **Absorb: Off** toggle.
- **Accepts previously extracted books:** Unlike ambient absorption, crafting explicitly accepts books carrying the `guidetome:extracted` marker and clears the marker on the stored copy.
- **Accepts the vanilla book family** (when `craftingAcceptsVanillaBooks = true`):
  - `minecraft:book` (Book)
  - `minecraft:writable_book` (Book and Quill)
  - `minecraft:written_book` (Written Book)
  - `minecraft:enchanted_book` (Enchanted Book)
  - `minecraft:knowledge_book` (Knowledge Book)

Vanilla books are **never** absorbed automatically off the ground or from loot. Each distinct vanilla book is keyed by an 8-character SHA-256 digest of its canonical NBT, so two different written books or two different enchanted books become separate rows in your library. Left-clicking a written book or book-and-quill in the tome opens Minecraft's native book reader; enchanted, plain, and knowledge books are stored safely for extraction (clicking them displays `"This book has no pages to read."`).

> **Tip for pack makers:** To allow written books in the crafting grid while rejecting enchanted books, leave `craftingAcceptsVanillaBooks = true` and add `minecraft:enchanted_book` to `#guidetome:absorb_blocklist`. See [Pack Authors](PACK_AUTHORS.md#item-tags).

---

## Extracting, copying, and reabsorbing

### Extracting a book

Clicking **Extract** (requires `allowBookExtraction = true`, default `true`):

1. Materializes 1 item from the entry's retained `ItemStack` (or falls back to the adapter icon / registered item for legacy key-only saves).
2. Stamps the physical stack with `guidetome:extracted` (`true`).
3. Places the item in your inventory (or drops it at your feet if your inventory is full).
4. Removes the entry from your library only after delivery succeeds.

Extracted books display a two-line tooltip:

- *Protected from automatic Guide Tome absorption*
- *Craft with a Guide Tome, or sneak-use the Tome with this in your offhand, to reabsorb*

Because the marker lives in item NBT, automatic absorption ignores extracted books even if you drop them and pick them back up, or if another player picks them up.

### Copying a book

Clicking **Copy** (requires `allowBookCopying = true`, default `true`):

1. Charges `bookCopyCost` plain, untagged `minecraft:book` items from your **main inventory** (not offhand; default `1`, or `0` in Creative mode / when `bookCopyCost = 0`). Renamed or NBT-tagged books are never spent as payment.
2. Delivers 1 physical copy carrying the same `guidetome:extracted` marker (so it stays physical in lecterns, item frames, or chests) while **keeping** the entry in your library.
3. Rate-limited server-side to 10 copy requests per second.

**What cannot be copied:** For safety, Guide Tome refuses to copy `minecraft:enchanted_book`, `minecraft:knowledge_book`, any stack carrying `StoredEnchantments`, any globally excluded or functional item, and any legacy entry whose item is no longer recognized under its original key. Use **Extract** to retrieve those items instead.

### Reabsorbing an extracted or copied book

When you want to return an extracted or copied book to your library, you have two survival options (both preserve all safety checks, so globally excluded or functional items remain refused):

1. **Craft it with the Guide Tome** in any 2×2 or 3×3 crafting grid — works for **all** valid books, including both modded guide books and extracted/copied **vanilla** books (`book`, `writable_book`, `written_book`, `enchanted_book`, `knowledge_book`, when `craftingAcceptsVanillaBooks = true`).
2. **Sneak + Right-click** while holding the **Guide Tome in your main hand** and an extracted/copied **modded guide book** in your **offhand**. The action bar confirms whether the book was reabsorbed, was already in the library (leaving the item untouched), or was rejected. *(Because vanilla books are intentionally excluded from the adapter chain, sneak-using an extracted/copied vanilla book is refused — refile vanilla books via the crafting grid instead. If the offhand item does not carry the `guidetome:extracted` marker, Sneak + Right-click simply opens the Guide Tome screen normally.)*

In normal play, nothing removes the `guidetome:extracted` tag in place. Only an operator running `/guidetome unmark [<target>]` clears the marker from a held book without consuming it.
