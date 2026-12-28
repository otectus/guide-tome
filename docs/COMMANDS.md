# Commands

All Guide Tome commands live under `/guidetome` and require **permission level 2** (operator or cheats enabled). Every player-scoped subcommand accepts an optional `<target>` player argument, so operators can inspect and repair another player's library directly from the server console.

All command output is localized via translation keys.

## Command reference

| Command | Effect |
|---|---|
| `/guidetome list [<page>]` | List your unlocked books, 20 per page, sorted alphabetically with favorites marked `★` |
| `/guidetome list <target> [<page>]` | List `<target>`'s unlocked books, 20 per page |
| `/guidetome give [<target>]` | Grant a Guide Tome (placed in empty Curios slot first, then inventory, then dropped) |
| `/guidetome unlock <system> <book> [<target>]` | Manually unlock `<system>::<book>` in `<target>`'s library |
| `/guidetome lock <system> <book> [<target>]` | Remove `<system>::<book>` (and its favorite flag) from `<target>`'s library |
| `/guidetome purge [<target>]` | Preview library entries that current exclusion rules no longer permit (up to 30 shown) |
| `/guidetome purge confirm [<target>]` | Permanently remove non-recoverable excluded entries; skips recoverable items and hints `recover` |
| `/guidetome recover [<target>]` | Preview excluded library entries that can be handed back as physical items |
| `/guidetome recover confirm [<target>]` | Return retained excluded items (marked as extracted) and remove each entry only after delivery succeeds |
| `/guidetome unmark [<target>]` | Clear the `guidetome:extracted` exemption from the item in `<target>`'s main hand |
| `/guidetome debug dump` | List every registered adapter with its `systemId`, priority, and bulk enumeration count |
| `/guidetome debug identify [<target>]` | Diagnose how the item in `<target>`'s main hand is classified and whether it would be absorbed |
| `/guidetome debug scan [<namespace>]` | Audit all registered items against your active config and write `guidetome-scan.txt` |

---

## Library management commands

### `list`

![Player holding the green-core Guide Tome while /guidetome list prints unlocked book keys in chat](/screenshots/docs/guide-tome/guidetome-list-command.webp "Audit unlocked adapters and stored book keys via /guidetome list.")

```text
/guidetome list [<page>]
/guidetome list <target> [<page>]
```

- Displays 20 entries per page in `<systemId>::<bookId>` format, sorted alphabetically.
- Favorited books are prefixed with `★`.
- Because a bare integer is parsed as `<page>`, a player whose username consists solely of digits can be targeted with a selector such as `@a[name="5"]`.

### `give`

```text
/guidetome give [<target>]
```

Hands `<target>` one Guide Tome via the standard delivery order: Curios `guide_tome` slot (if available and empty) → player inventory → dropped at their feet. Useful if a player deliberately destroyed their first-join tome or if `grantTomeOnFirstJoin` is disabled.

### `unlock` and `lock`

```text
/guidetome unlock <system> <book> [<target>]
/guidetome lock <system> <book> [<target>]
```

- `<system>` and `<book>` are resource locations (for example, `guidetome:patchouli` and `botania:lexicon`).
- `unlock` adds the key immediately (bypassing pause state and exclusion checks, with no retained stack), fires the client unlock toast (if enabled), and syncs the client. Because no retained stack is stored, opening or extracting relies on the adapter's icon/item fallback.
- `lock` deletes the entry and clears any favorite flag for it.

### `unmark`

```text
/guidetome unmark [<target>]
```

Clears the `guidetome:extracted` NBT marker from the stack held in `<target>`'s main hand (and strips an empty NBT compound if nothing else was stored on the stack). This is the **only** way to remove the extraction marker in-place without crafting or sneak-using the item back into the tome.

---

## Recovery and cleanup commands (`recover` vs `purge`)

When an update or pack change adds new global exclusions or structural protections, existing worlds may still hold functional items absorbed under older rules.

### `recover` (recommended when available)

```text
/guidetome recover [<target>]
/guidetome recover confirm [<target>]
```

- **Dry run (`recover`):** Lists up to 30 entries matching current exclusion rules and shows each exclusion reason.
- **Execute (`recover confirm`):** For **every** excluded entry (`FUNCTIONAL_ITEM`, `GLOBAL_ITEM`, `GLOBAL_NAMESPACE`, or `BLOCKLIST_TAG`) that has a retained `ItemStack`, delivers 1 copy carrying `guidetome:extracted` to `<target>`'s inventory (or feet) and removes the library entry **only after delivery succeeds**.
- Entries whose delivery failed stay in the library so you can free inventory space and retry. Legacy key-only entries with no retained stack cannot be materialized and are reported so you can clean them with `purge`.

### `purge` (destructive cleanup)

```text
/guidetome purge [<target>]
/guidetome purge confirm [<target>]
```

- **Dry run (`purge`):** Lists up to 30 excluded entries and warns that shared retained items (such as `patchouli:guide_book`) can cause a single item exclusion to match multiple entries.
- **Execute (`purge confirm`):** Permanently removes non-recoverable excluded entries (`GLOBAL_ITEM`, `GLOBAL_NAMESPACE`, `BLOCKLIST_TAG`, and stackless legacy entries). Recoverable `FUNCTIONAL_ITEM` entries with retained stacks are automatically skipped with a reminder to run `/guidetome recover` instead.

---

## Diagnostic & pack-audit commands

### `debug dump`

Lists every registered `GuideSystemAdapter` in evaluation order, showing `systemId`, integer `priority`, and `bulk` entry count (`-1` if the adapter does not support bulk enumeration).

### `debug identify`

![In-game chat output of /guidetome debug identify on guidetome:guide_tome showing policy exclusion details followed by /guidetome purge](/screenshots/docs/guide-tome/guidetome-admin-purge-identify.webp "Diagnose exact tag, policy, and adapter verdicts with /guidetome debug identify.")

```text
/guidetome debug identify [<target>]
```

Hold any item in your main hand and run this command to see:

1. Item registry ID and summary of NBT keys
2. `guidetome:extracted` marker state (`true`/`false`)
3. Tag membership (`#guidetome:absorb_blocklist` and `#guidetome:guide_books`)
4. Global policy decision (`ALLOWED` or `EXCLUDED (<Reason>)`)
5. Structural `FunctionalItemDetector` verdict (`functional`, `Reason`, and evidence detail)
6. First claiming adapter and its priority (plus any advisory functional path marker substring — printed when an adapter matches)
7. For Patchouli matches: form (`generic` or `custom`), open strategy (`PATCHOULI_DIRECT` or `NATIVE_ITEM_USE`), and resolved opener item ID
8. For heuristic matches: which keyword matched
9. Final verdict (`would absorb via ...` or `would NOT absorb (...)`, noting when a matching adapter is overridden by a global exclusion)

### `debug scan`

```text
/guidetome debug scan
/guidetome debug scan <namespace>
```

Sweeps every item in `ForgeRegistries.ITEMS` (evaluating `item.getDefaultInstance()` through the real absorption pipeline):

- Without arguments: prints total items scanned, total absorbable, total hard-excluded (`GLOBAL_ITEM`, `GLOBAL_NAMESPACE`, `BLOCKLIST_TAG`), and per-adapter counts in chat, then writes the complete grouped report to **`guidetome-scan.txt`** in your Minecraft server/instance directory. The file separates:
  1. Items that would be absorbed (grouped by mod namespace, showing claiming adapter)
  2. Items claimed by an adapter but blocked by a hard exclusion (`GLOBAL_ITEM`, `GLOBAL_NAMESPACE`, `BLOCKLIST_TAG`)
  3. Items claimed by an adapter but blocked by un-overridable structural functional-item safety (`APOTHEOSIS_TOME`, `IRON_SCROLL`, `IRON_SPELLBOOK`, `IRON_SPELL_CONTAINER`, `DAMAGEABLE`, `ENCHANTED`, `KNOWN_CONSUMABLE`)
  4. Items whose path matched a documentation keyword but were rejected by the heuristic
  5. Unrecognized item count
- With `<namespace>`: prints up to 60 absorbable items belonging to that mod ID directly in chat (does not write `guidetome-scan.txt`).
