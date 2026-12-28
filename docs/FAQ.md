# FAQ & Troubleshooting

## Gameplay

**How do I get a Guide Tome? Can I craft it?**
You automatically receive one Guide Tome the first time you join a world (placed into your Curios `guide_tome` slot if installed, or your inventory). There is no crafting recipe to create a blank Guide Tome; if you need another, an operator can run `/guidetome give [<player>]` (or disable `grantTomeOnFirstJoin` if your pack distributes it via quests).

**What happens if I lose or destroy my Guide Tome?**
Your unlocked books, favorites, and pause state are saved per-player on the server inside the `guidetome:player_data` attachment — not on the physical item. In addition, the Guide Tome is fire-resistant, stays in its Curios `guide_tome` slot across death (`ALWAYS_KEEP`), and is restored on respawn if carried in your inventory when you die. If you destroy it in a cactus or void, an operator can grant a replacement with `/guidetome give` and your entire library will still be there.

**Does the tome eat duplicate books or whole stacks?**
No. Guide Tome only consumes **1 item** the first time a book key is newly added to your library. Extra items in the stack and duplicate copies of books you already own remain untouched in your inventory. (The old `absorbWholeStack` config option is deprecated and ignored.)

**Can I store vanilla books, written books, or enchanted books?**
Yes, by crafting them with the Guide Tome in your 2×2 inventory grid or a 3×3 crafting table (`absorbViaCrafting` and `craftingAcceptsVanillaBooks` are enabled by default). Vanilla `book`, `writable_book`, `written_book`, `enchanted_book`, and `knowledge_book` are **never** absorbed automatically off the ground. Each distinct written or enchanted book gets its own row, written books open in Minecraft's book reader, and **Extract** returns the exact original item with all 1.21.1 components intact. (For safety, enchanted books and knowledge books cannot be duplicated with **Copy**.)

**How do I keep a physical book on a lectern, in an item frame, or in my inventory without the tome eating it?**
You have two options:
1. **Permanent per-item exemption:** Click **Extract** (moves the book out of your library) or **Copy** (prints a spare for `bookCopyCost` plain books while keeping the library entry). Both stamp the `guidetome:extracted` data component onto the stack, so automatic absorption ignores it permanently — even if dropped or picked up by another player.
2. **Temporary per-player pause:** Open the tome and click **Absorb: On** at the bottom-left to switch it to **Absorb: Off**.

**How do I put an extracted or copied book back into my Guide Tome?**
Either **craft it with the Guide Tome** in any crafting grid, or **Sneak + Right-click** while holding the Guide Tome in your main hand and the extracted book in your offhand.

**Why didn't `absorbOnPickup = false` stop books from entering my tome?**
`absorbOnPickup` only disables immediate ground-pickup interception (`ItemEntityPickupEvent.Pre`). The periodic inventory sweep (`sweepIntervalTicks`) and container-close sweep continue to run unless the player switches on **Absorb: Off** in the tome screen or the item is marked `guidetome:extracted` / excluded via config or tags.

---

## Compatibility & Servers

**Why wasn't a blank `patchouli:guide_book`, `guideme:guide`, or `modonomicon:modonomicon` absorbed?**
Those items are unconfigured template items without a `patchouli:book`, `guideme:guide_id`, or `modonomicon:book_id` data component — right-clicking them opens nothing. Guide Tome intentionally ignores blank template items while automatically absorbing every real component-configured Patchouli, GuideME, and Modonomicon book.

**Why doesn't Guide Tome absorb RPG Lore's Lore Books or Lore Codex?**
By design, `rpg_lore:lore_book` and `rpg_lore:lore_codex` are excluded from Guide Tome so collected world lore stays in RPG Lore's dedicated Lore Codex instead of being conflated with mod guidebooks. Both mods (and both Curios slots) coexist cleanly side by side.

**Why wasn't another modded guide book absorbed automatically?**
The item may not match any built-in integration or default keyword, may contain a functional path word (such as `rune`, `spell`, `skill`, or `xp`), or may carry non-cosmetic data components.
- Hold the item and run `/guidetome debug identify` to see the exact reason.
- If it is legitimate documentation and not blocked by structural safety, add it via a datapack file at `data/<namespace>/guidetome/books/<name>.json`, add its item ID to `#guidetome:guide_books` (`data/guidetome/tags/item/guide_books.json`), or add it to `extraBookItemIds` in `config/guidetome-common.toml`.

**Why won't my dedicated server let me connect (protocol mismatch)?**
Guide Tome negotiates **protocol `"6"`** on its custom payloads. Install the same Guide Tome version on both client and server.

**Custom books work in singleplayer, but on a dedicated server `extraBookItemIds` doesn't open properly.**
NeoForge does **not** sync `COMMON` config (`guidetome-common.toml`) from server to clients. Either distribute the same `guidetome-common.toml` to clients, or move those custom definitions into a datapack under `data/<namespace>/guidetome/books/*.json`, which Guide Tome **does** sync automatically to connecting clients.

**What happens if I temporarily remove a guidebook mod from my world?**
Guide Tome preserves the entry and keeps the raw serialized stack NBT (`unparsedBookStacks`) across saves instead of silently deleting it. When the mod is restored, the stack loads cleanly again.

---

## Reporting a problem

Before opening an issue, gather:

1. **Versions:** Minecraft (`1.21.1`), NeoForge version, Guide Tome version (`1.0.4`), Java version (`21`), and singleplayer vs dedicated server.
2. **Diagnostic command output:**
   - For a specific item issue: hold the item and paste `/guidetome debug identify`.
   - For pack-wide absorption questions: run `/guidetome debug scan` and attach `guidetome-scan.txt`.
3. **Logs:** Set `verboseLogging = true` under `[debug]` in `config/guidetome-common.toml`, reproduce the issue once, and include `logs/latest.log`.
4. **Relevant overrides:** Note any custom entries in `guidetome-common.toml`, datapack files in `guidetome/books/`, or `#guidetome:guide_books` / `#guidetome:absorb_blocklist` tags.
