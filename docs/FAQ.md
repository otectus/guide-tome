# FAQ & Troubleshooting

## Gameplay

**How do I get a Guide Tome? Can I craft it?**
You automatically receive one Guide Tome the first time you join a world (placed into your Curios `guide_tome` slot if installed, or your inventory). There is no crafting recipe to create a blank Guide Tome; if you need another, an operator can run `/guidetome give [<player>]` (or disable `grantTomeOnFirstJoin` if your pack hands it out through quests).

**What happens if I lose or destroy my Guide Tome?**
Your unlocked books, favorites, and pause state are saved per-player on the server — not on the physical item. In addition, the Guide Tome is fire-resistant (`fireResistant`), stays in its Curios `guide_tome` slot across death (`ALWAYS_KEEP`), and is restored on respawn if carried in your inventory when you die. If you destroy it in a cactus or void, an operator can grant a replacement with `/guidetome give` and your entire library will still be there.

**Does the tome eat duplicate books or whole stacks?**
No. Starting in `1.0.2`, Guide Tome only consumes **1 item** the first time a book key is newly added to your library. Extra items in the stack and duplicate copies of books you already own remain untouched in your inventory. (The old `absorbWholeStack` config option is deprecated and ignored.)

**Can I store vanilla books, written books, or enchanted books?**
Yes, by crafting them with the Guide Tome in your 2×2 inventory grid or a 3×3 crafting table (`absorbViaCrafting` and `craftingAcceptsVanillaBooks` are enabled by default). Vanilla `book`, `writable_book`, `written_book`, `enchanted_book`, and `knowledge_book` are **never** absorbed automatically off the ground. Each distinct written or enchanted book gets its own row, written books open in Minecraft's book reader, and **Extract** returns the exact original item. (For safety, enchanted books and knowledge books cannot be duplicated with **Copy**.)

**How do I keep a physical book on a lectern, in an item frame, or in my inventory without the tome eating it?**
You have two options:
1. **Permanent per-item exemption:** Click **Extract** (moves the book out of your library) or **Copy** (prints a spare for `bookCopyCost` plain books while keeping the library entry). Both stamp the item with `guidetome:extracted`, so automatic absorption ignores it permanently — even if dropped or picked up by another player.
2. **Temporary per-player pause:** Open the tome and click **Absorb: On** at the bottom-left to switch it to **Absorb: Off**. This pauses all automatic pickup, crafting/smelting, container-close, and periodic inventory sweeps until you turn it back on.

**How do I put an extracted or copied book back into my Guide Tome?**
- **Modded guide books:** Either **craft it with the Guide Tome** in any 2×2 or 3×3 crafting grid, or **Sneak + Right-click** while holding the Guide Tome in your main hand and the extracted/copied book in your offhand.
- **Vanilla books** (`book`, `writable_book`, `written_book`, `enchanted_book`, `knowledge_book`): **Craft it with the Guide Tome** in any crafting grid. Sneak + Right-click only resolves books through the adapter chain, so extracted/copied vanilla books are rejected by the offhand gesture and must be refiled via crafting.

Both paths ignore the `guidetome:extracted` marker while continuing to enforce all global and structural safety checks.

**Why didn't `absorbOnPickup = false` stop books from entering my tome?**
`absorbOnPickup` only disables immediate ground-pickup interception (`EntityItemPickupEvent`). The periodic inventory sweep (`sweepIntervalTicks`) and container-close sweep continue to run unless the player switches on **Absorb: Off** in the tome screen or the item is marked `guidetome:extracted` / excluded via config or tags.

---

## Compatibility & Servers

**Why wasn't a modded guide book absorbed automatically?**
The item may not match any built-in integration or default keyword, or it may contain a functional path word (such as `rune`, `spell`, `skill`, or `xp`), or carry custom NBT data.
- Hold the item and run `/guidetome debug identify` to see the exact reason.
- If it is legitimate documentation and not blocked by structural safety, add it via a datapack file at `data/<namespace>/guidetome/books/<name>.json`, add its item ID to `#guidetome:guide_books`, or add it to `extraBookItemIds` in `config/guidetome-common.toml`.

**Why won't my dedicated server let me connect (protocol mismatch)?**
Guide Tome enforces exact network protocol negotiation (`guidetome:main`). Version `1.0.4` uses **protocol `6`** (matching `0.9.0`–`1.0.2`), whereas `0.6.0`–`0.8.x` used protocol `5`. Update Guide Tome to the same version on both client and server.

**Custom books work in singleplayer, but on a dedicated server `extraBookItemIds` doesn't open properly.**
Forge does **not** sync `COMMON` config (`guidetome-common.toml`) from server to clients. Either distribute the same `guidetome-common.toml` to clients, or move those custom definitions into a datapack under `data/<namespace>/guidetome/books/*.json`, which Guide Tome **does** sync automatically to connecting clients.

**I updated from an older version and a player still has an absorbed spellbook or functional item trapped in their tome.**
Run `/guidetome recover <player>` to preview excluded entries with retained items, then `/guidetome recover confirm <player>` to return them as physical, extraction-marked stacks. For stackless legacy entries or items explicitly excluded by pack policy, use `/guidetome purge <player>` and `/guidetome purge confirm <player>`.

**A custom Patchouli book (like Botania's Lexica Botania) didn't grant its advancement when opened.**
Make sure you are on Guide Tome `1.0.1` or newer. Custom Patchouli items use `NATIVE_ITEM_USE` via `UseSimulator`, replaying the item's right-click on both client and server so advancements and sounds fire normally. Run `/guidetome debug identify` while holding the book to verify its open strategy (`NATIVE_ITEM_USE` vs `PATCHOULI_DIRECT`).

---

## Reporting a problem

Before opening an issue, gather the following details so it can be reproduced cleanly:

1. **Versions:** Minecraft (`1.20.1`), Forge version, Guide Tome version (`1.0.4`), and whether you are playing singleplayer or a dedicated server (and confirm client/server versions match).
2. **Diagnostic command output:**
   - For a specific item issue: hold the item and paste the output of `/guidetome debug identify`.
   - For pack-wide absorption questions: run `/guidetome debug scan` and attach `guidetome-scan.txt`.
3. **Logs:** Set `verboseLogging = true` under `[debug]` in `config/guidetome-common.toml`, reproduce the issue once, and include `logs/latest.log`.
4. **Relevant overrides:** Note any custom entries in `guidetome-common.toml`, datapack files in `guidetome/books/`, or `#guidetome:guide_books` / `#guidetome:absorb_blocklist` tags.
