# Getting Started

**Guide Tome** gives every player one persistent book — the **Guide Tome** — that acts as a centralized virtual library for modded manuals and guide books. When a supported guide book enters your inventory, the tome absorbs one copy into your per-player library and lets you open that manual's original UI anytime from a single searchable list.

Instead of filling chests with duplicate handbooks or losing a manual in lava, your collection stays linked to your player data across death and loss of the physical item.

## Requirements

Guide Tome has **no hard mod dependencies** beyond NeoForge. Both client and server must run a matching network protocol version (`6` on Guide Tome `1.0.4`).

| Requirement | Version / Status | Side | Notes |
|---|---|---|---|
| **Minecraft** | `1.21.1` (`[1.21.1,1.21.2)`) | Client & Server | Required |
| **NeoForge** | `21.1.150+` (`[21.1.150,)`) | Client & Server | Required; **Java 21** |
| **Guide Tome** (`guidetome`) | `1.0.4` (Protocol `6`) | Client & Server | Must match on both sides in multiplayer |
| **Curios API** | `9.0.0+1.21.1+` (`[9.0.0,)`) | Optional (Client & Server) | Adds a dedicated wearable `guide_tome` slot |
| **Patchouli** | `1.21.1+` | Optional (Client & Server) | Automatically recognized at runtime via reflection (`patchouli:book` + `BookRegistry`) |
| **GuideME** | `21.1+` | Optional (Client & Server) | Automatically recognized via `guideme:guide_id` data component |
| **Modonomicon** | `1.21.1+` | Optional (Client & Server) | Automatically recognized via `modonomicon:book_id` data component |

## Controls and keybinds

| Action | Default control | Where it works |
|---|---|---|
| **Open Guide Tome (item)** | Right-click | While holding the Guide Tome in main hand or offhand |
| **Open Guide Tome (keybind)** | `R` (`Open Guide Tome`, category `Guide Tome`) | In-game with the Guide Tome anywhere in your main inventory, hands, or equipped in the Curios `guide_tome` slot |
| **Quick-reabsorb an extracted book** | `Sneak + Right-click` | Hold the Guide Tome in your **main hand** and the extracted/copied book in your **offhand** |
| **Open a book in the library** | Left-click row | Launches the original book's native screen |
| **Favorite / pin a book** | Right-click row | Pins the entry to the top of the library list (with a gold star) |
| **Copy / Extract a book** | Left-click row icon (`Copy` / `Extract`) | On the right side of each row inside the library UI |
| **Pause automatic absorption** | Click `Absorb: On / Off` | Bottom-left button in the library screen |
| **Close library** | `Esc` or `Done` | Does not pause singleplayer worlds |

You can rebind **Open Guide Tome** in **Options → Controls → Key Binds** under the **Guide Tome** category, and edit config options in-game via **Mods → Guide Tome → Config**.

## First 10 minutes

1. **Join a world.** On your first login, a **Guide Tome** (`guidetome:guide_tome`) is automatically placed into your Curios `guide_tome` slot (if Curios is installed and the slot is empty), or into your inventory (or dropped at your feet if full).
2. **Collect any supported guide book.** Pick up a modded manual from the ground, craft it, smelt it, take it out of a chest, or claim it from a quest reward. One copy is silently absorbed into your library, and an **"Added to Guide Tome"** toast appears in the top-right corner.
3. **Open your library.** Press `R` (the default keybind) or right-click the Guide Tome item.
4. **Find and read a manual.** Type in the search box at the top to filter by title, then **left-click** an entry to open that mod's native manual screen.
5. **Pin favorites.** **Right-click** any frequently used manual to toggle its favorite star and keep it pinned at the top of the list.
6. **Keep physical copies when needed.** Click the **Extract** icon on a row to pull the original book back out, or click **Copy** to print a spare for a lectern or bookshelf — both carry the persistent `guidetome:extracted` data component so the tome does not re-absorb them automatically.
7. **Add vanilla or extracted books deliberately.** Place the Guide Tome and one or more books (including written books, books and quills, enchanted books, or previously extracted books) together in your 2×2 inventory grid or a 3×3 crafting table, then take the Guide Tome out.
8. **Pause absorption when sorting loot.** Click **Absorb: On** at the bottom-left of the library screen to switch it to **Absorb: Off** whenever you want picked-up, crafted, or looted guide books to stay untouched in your inventory.

## Next steps

- Learn all library mechanics, crafting rules, and copy/extract behavior in [Library & Absorption](LIBRARY_AND_ABSORPTION.md).
- See every supported mod and how Guide Tome protects spellbooks and gear in [Supported Mods & Safety](SUPPORTED_MODS_AND_SAFETY.md).
- For server setup or modpack customization, see [Configuration](CONFIGURATION.md), [Compatibility](COMPATIBILITY.md), and [Pack Authors](PACK_AUTHORS.md).
