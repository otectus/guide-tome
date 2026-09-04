# Runic Tome 1.0.1

## Comprehensive Compatibility, Safety, Native-Use, and Reabsorption Update

**Target mod:** Runic Tome
**Target version:** `1.0.1`
**Minecraft:** `1.20.1`
**Loader:** Forge `47.x`
**Java:** 17
**Baseline:** Runic Tome `1.0.0`, repository `otectus/runic-tome`, `main` at `e3abf926e631f2f0839afb1a2e16b3fe5d4ec595`
**Current network protocol:** `6`
**Current public API version:** `4`

This is an implementation specification. The coding agent should inspect the current source before editing, implement the work below, add automated coverage, and verify the integrations in a real Forge environment with the relevant mods installed.

Do not treat the four reported cases as isolated hardcoded exceptions. Version 1.0.1 should correct the architectural distinction between:

1. persistent documentation that belongs in the Runic Tome;
2. functional or consumable items that only happen to look like books, scrolls, manuscripts, codices, etc.;
3. guide items whose native `use()` behavior carries important server-side side effects;
4. unusual guide books whose registry IDs cannot be detected by name heuristics.

---

# 1. Executive summary

Runic Tome 1.0.0 has a solid storage and safety foundation, but several compatibility gaps remain.

The release must address these confirmed/reported problems:

| ID     | Severity | Problem                                                                                                                                                                                                                |
| ------ | -------: | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| RT-101 |       P1 | Opening certain stored books bypasses their native server-side `use()` logic, so advancements and similar first-use effects do not fire. Botania's Lexica Botania is the confirmed example.                            |
| RT-102 |    P0/P1 | Functional or consumable book-like items can still be misclassified and absorbed. One-use knowledge/learning scrolls are the reported example.                                                                         |
| RT-103 |       P1 | Integrated Dynamics' **On the Dynamics of Integration** is a real guide book but is not detected by Runic Tome.                                                                                                        |
| RT-104 |       P2 | Extracted books can already be deliberately re-filed through crafting, but the feature is effectively undiscoverable and the normal extraction UX implies the exemption is permanent.                                  |
| RT-105 |       P1 | Some compatibility safety still depends too heavily on configurable heuristics/default TOML values instead of immutable runtime safety rules. Old configs can therefore miss protections introduced by newer versions. |
| RT-106 |       P2 | Diagnostics explain which adapter recognized an item, but do not sufficiently distinguish documentation from functional-item vetoes or explain how a stored book will actually be opened.                              |
| RT-107 |       P2 | Documentation/changelog claims about structural Iron's Spellbooks protection no longer cleanly match the current implementation and must be reconciled.                                                                |

The guiding rule for 1.0.1 is:

> **Runic Tome virtualizes persistent documentation. It must not virtualize gameplay items merely because they look or sound like books. When a stored guide has meaningful native use behavior, opening it from the Tome must behave like genuinely right-clicking that guide.**

---

# 2. Grounded findings from the current code

## 2.1 Runic Tome already stores the original stack

The current capability retains an `ItemStack` for an unlocked entry. This is important because compatibility does not need to reconstruct most books from registry IDs.

Use the retained stack whenever possible.

Do not regress to key-only or `bookId -> item registry` assumptions for modern entries.

Relevant code:

* `impl/BookExtraction.java`
* `impl/UseSimulator.java`
* `api/GuideSystemAdapter.java`
* `client/screen/RunicTomeScreen.java`

---

## 2.2 The client/server open split already exists

`RunicTomeScreen.openEntry(...)` currently:

1. sends `OpenBookPacket` to the server;
2. calls the adapter's client-side `open(...)`;
3. supplies the retained stack to the stack-aware overload.

This is a good architecture. Do not replace it.

Instead, make each adapter choose the correct opening strategy.

---

## 2.3 The Lexica Botania regression is traceable

`PatchouliGuideAdapter` currently treats its server-side `openServer(...)` methods as intentional no-ops.

That decision fixed an older bug: a Patchouli `BookKey.bookId()` identifies a **Patchouli book**, not necessarily a Minecraft item. Treating that ID as an item ID could execute the wrong item's `use()` method.

That safety fix is valid.

The problem is that it is now too broad.

Botania's Lexica is a **custom Patchouli book item**. Its real item class performs important work in `use(...)`.

Botania 1.20.x:

`vazkii.botania.common.item.LexicaBotaniaItem#use`

performs, on the server:

```java
UseItemSuccessTrigger.INSTANCE.trigger(...);
PatchouliAPI.get().openBookGUI(...);
playSound(...);
```

Botania's `lexicon_use` advancement is explicitly tied to `UseItemSuccessTrigger` for the Lexica item.

Therefore opening the Lexica through Runic Tome's direct Patchouli GUI path skips the exact server-side method that awards the advancement.

### Required conclusion

Patchouli books require **two distinct opening strategies**:

* generic Patchouli books can use the Patchouli API directly;
* custom physical Patchouli book items should normally reproduce the custom item's real `use()` interaction using the retained physical stack.

Do not restore the unsafe old behavior of blindly treating `BookKey.bookId()` as an item ID.

---

## 2.4 `UseSimulator` is already the right primitive

`UseSimulator`:

* creates a one-item copy;
* temporarily places it in the selected hotbar slot;
* invokes the foreign item's `use(...)`;
* restores the player's real item unconditionally;
* marks the synthetic stack as virtual;
* discards foreign replacement items instead of permitting duplication.

This is precisely the primitive needed for native custom-guide interaction.

Prefer improving how adapters decide **when** to use `UseSimulator`, rather than creating another simulation mechanism.

---

## 2.5 Integrated Dynamics is not heuristically recognizable

Integrated Dynamics 1.20's guide item is:

```text
integrateddynamics:on_the_dynamics_of_integration
```

Its implementation is:

```text
org.cyclops.integrateddynamics.item.ItemOnTheDynamicsOfIntegration
```

and it extends CyclopsCore's `ItemGui`.

This is unquestionably a guide book, but its registry path contains none of Runic Tome's default documentation keywords.

Akashic Tome explicitly whitelists the same ID.

Runic Tome should add first-class handling for it rather than weakening the heuristic.

---

## 2.6 Iron's scrolls demonstrate why names are insufficient

Iron's Spells 'n Spellbooks' normal `Scroll`:

```text
io.redspace.ironsspellbooks.item.Scroll
```

implements:

```text
io.redspace.ironsspellbooks.api.item.IScroll
```

and participates in spell casting. The scroll is removed after successful use.

Iron's also exposes:

```java
ISpellContainer.isSpellContainer(ItemStack)
```

and has a `SpellBook` base class.

These are strong structural signals that an item is functional.

The current Runic Tome source still has useful heuristic functional markers such as:

* `spell`
* `scroll`
* `caster`
* `focus`
* `rune`
* `wand`
* `skill`
* `ability`
* `upgrade`

but generic text matching is not sufficient as the primary safety mechanism.

A one-use item should remain physical even if some higher-priority adapter, positive tag, stale configuration, or unusual registry name would otherwise classify it as documentation.

---

# 3. Release invariants

The following invariants are mandatory.

## 3.1 No item loss on uncertainty

If Runic Tome cannot conclusively store an item safely:

> leave the original item physical.

Never consume first and validate afterward.

The existing `UnlockResult` model and `AbsorptionPolicy.consumptionFor(...)` behavior must remain intact.

---

## 3.2 Global safety beats adapter precedence

A functional/consumable veto must be evaluated before:

* explicit built-in adapters;
* config adapters;
* datapack adapters;
* IMC adapters;
* `#runictome:guide_books`;
* keyword heuristics.

A pack accidentally tagging an Iron's scroll as a guide book must not cause the Tome to destroy it.

Precedence should become conceptually:

```text
virtual/extracted protection
    >
hard global exclusions
    >
known functional/consumable protection
    >
#runictome:absorb_blocklist
    >
explicit guide integrations
    >
#runictome:guide_books
    >
heuristic documentation recognition
```

---

## 3.3 Native guide behavior must be preserved

A book opened through Runic Tome should trigger the same externally observable behavior as physically right-clicking that book, where practical:

* advancements;
* statistics;
* native server packets;
* prerequisite checks;
* sounds;
* capability updates;
* unlock flags;
* mod-specific first-use state.

This does **not** mean blindly calling every item's `use()`.

The adapter must know whether native item use or direct API opening is appropriate.

---

## 3.4 Virtual use must remain net-zero

Opening a virtual book must never:

* duplicate items;
* permanently replace the player's selected slot;
* consume the player's real held item;
* create a real synthetic item;
* retain changes made exclusively to the simulated stack unless the foreign mod stores those changes elsewhere legitimately.

Preserve the safeguards in `UseSimulator`.

---

## 3.5 Extracted books stay protected from automatic absorption

Do not remove `runictome:extracted`.

Extraction must continue to mean:

> "I want this copy to remain physical until I deliberately put it back."

Automatic pickup, inventory sweep, crafting-output absorption, and container-close handling must continue ignoring marked stacks.

---

## 3.6 Deliberate reabsorption must be allowed

An extracted guide may be deliberately returned to the Tome.

The extraction marker must not permanently blacklist it.

Runic Tome already implements the essential policy distinction through:

```java
AbsorptionPolicy.isExcludedForExplicitAction(...)
```

Preserve and expose this design.

---

# 4. Workstream A: restore native opening semantics

## 4.1 Refactor Patchouli opening into explicit modes

Modify:

```text
integration/patchouli/PatchouliGuideAdapter.java
```

Introduce an internal concept equivalent to:

```java
enum OpenStrategy {
    PATCHOULI_DIRECT,
    NATIVE_ITEM_USE
}
```

It does not need to be public API.

### `PATCHOULI_DIRECT`

Use for ordinary `patchouli:guide_book` stacks.

Behavior:

* client: call Patchouli's normal client API;
* server: no-op unless Patchouli specifically requires server opening for the installed version;
* do not simulate generic `patchouli:guide_book.use()` unless there is a proven reason.

### `NATIVE_ITEM_USE`

Use for custom physical Patchouli book items.

Examples include:

* Botania's Lexica Botania;
* Ars Nouveau's Worn Notebook;
* other `noBook`/custom-item Patchouli books.

Behavior:

* client: `UseSimulator.simulateClientUse(...)`;
* server: `UseSimulator.simulateServerUse(...)`;
* do not additionally invoke `PatchouliAPI.openBookGUI(...)` from Runic Tome.

The foreign item should decide how its own UI opens.

This reproduces a normal physical right-click as closely as possible.

---

## 4.2 Resolve the native opener from evidence, never coincidence

Add a helper concept such as:

```java
Optional<ItemStack> resolveNativeOpener(
    BookKey key,
    ItemStack retainedStack
)
```

Resolution order:

1. If the retained stack is non-empty and `identify(retainedStack)` resolves to the exact same `BookKey`, use a one-item copy.
2. Otherwise ask Patchouli for its canonical book stack through the already-reflected `getBookStack(bookId)`.
3. Validate that returned stack by feeding it back through this adapter's identification logic.
4. Use it only if it resolves to the same key.
5. Otherwise fall back to direct Patchouli opening.

### Forbidden fallback

Never do this for a Patchouli key:

```java
new ItemStack(ForgeRegistries.ITEMS.getValue(key.bookId()))
```

A Patchouli book ID is not an item identity.

The fact that `botania:lexicon` happens to be both a Patchouli book ID and an item ID is exactly the coincidence that made the older behavior appear to work.

---

## 4.3 Generic versus custom detection

A generic Patchouli opener can be detected from the actual resolved stack:

```text
patchouli:guide_book
```

A resolved non-generic item that validates back to the same Patchouli key should use `NATIVE_ITEM_USE`.

Do not maintain a hardcoded Botania-only exception.

The Lexica must be a test case for a general custom-Patchouli solution.

---

## 4.4 Prevent duplicate GUI opening

For one click, exactly one opening strategy must execute.

For `NATIVE_ITEM_USE`:

```text
client native use
+
server native use
```

is one simulated normal interaction across both logical sides.

Do **not** also run direct Patchouli opening.

For `PATCHOULI_DIRECT`, do not additionally native-use a custom-looking fallback stack.

---

## 4.5 Botania acceptance test

With a fresh player who has not earned Botania's Lexica advancement:

1. obtain the Lexica;
2. allow Runic Tome to absorb it;
3. verify it appears once in the library;
4. open it from Runic Tome;
5. verify the Lexica GUI opens;
6. verify Botania's `lexicon_use` advancement is awarded;
7. verify it is awarded only once;
8. verify no duplicate GUI opens;
9. verify no duplicate opening sound;
10. verify the player's selected real item remains unchanged;
11. close and reopen the Lexica repeatedly;
12. verify no additional item/state corruption.

Also test the physical Lexica directly as the behavioral control.

The Tome path and physical path should have equivalent advancement behavior.

---

# 5. Workstream B: introduce a real functional-item safety layer

## 5.1 Create a centralized detector

Add an internal class, for example:

```text
impl/FunctionalItemDetector.java
```

or:

```text
impl/AbsorptionSafetyClassifier.java
```

Suggested interface:

```java
public final class FunctionalItemDetector {
    public static Decision evaluate(ItemStack stack);
}
```

with a diagnostic decision carrying at least:

```text
functional: boolean
reason: enum/string
detector: optional detail
```

Possible reasons:

```text
KNOWN_CONSUMABLE
IRON_SCROLL
IRON_SPELLBOOK
IRON_SPELL_CONTAINER
FUNCTIONAL_CLASS
FUNCTIONAL_PATH
DAMAGEABLE
ENCHANTED
STATEFUL
```

The detector must perform **inspection only**.

Never probe an unknown item by calling `use()`.

---

## 5.2 Integrate it into `AbsorptionPolicy`

Extend:

```text
impl/AbsorptionPolicy.java
```

with a new reason such as:

```java
FUNCTIONAL_ITEM
```

Run functional-item protection at the global policy level.

That guarantees every absorption route obeys it.

### Explicit actions

`isExcludedForExplicitAction(...)` must continue bypassing only:

```text
EXTRACTED
```

It must **not** bypass:

```text
FUNCTIONAL_ITEM
GLOBAL_ITEM
GLOBAL_NAMESPACE
BLOCKLIST_TAG
VIRTUAL
```

A player deliberately crafting a one-use spell scroll with the Tome should not be allowed to destroy it by filing it as documentation.

---

# 6. Workstream C: restore structural Iron's Spells 'n Spellbooks protection

## 6.1 Add optional reflective compatibility

Runic Tome must remain free of a required Iron's dependency.

Use a small optional integration/detector initialized only when:

```java
ModList.get().isLoaded("irons_spellbooks")
```

Prefer cached reflection rather than reflection on every inventory sweep.

Inspect the actual target 1.20.1 Iron's build before implementing signatures.

At minimum detect the equivalent of:

### Spellbooks

```text
io.redspace.ironsspellbooks.item.SpellBook
```

Reject when:

```java
spellBookClass.isInstance(stack.getItem())
```

### Scrolls

```text
io.redspace.ironsspellbooks.api.item.IScroll
```

Reject any item implementing the interface.

This also protects third-party Iron's addons whose scroll implementation derives from the API contract.

### Spell containers

Inspect:

```text
io.redspace.ironsspellbooks.api.spells.ISpellContainer
```

and invoke its static:

```java
isSpellContainer(ItemStack)
```

where that method exists in the supported 1.20.1 API.

A positive result means the stack is functional and must not be absorbed.

---

## 6.2 Do not rely solely on namespace configuration

Current `bookBlocklistMods` includes:

```text
irons_spellbooks
ars_nouveau
scriptor
```

but this is a heuristic-only configuration.

Keep it as a secondary safety net.

Do not make it the primary Iron's protection.

Furthermore, built-in heuristic safety defaults should be merged with the configured list on every config rebuild instead of assuming the player's TOML has gained every newer default.

Older Forge config files are not automatically rewritten when defaults change.

Refactor constants if useful:

```java
DEFAULT_BOOK_BLOCKLIST_MODS
DEFAULT_FUNCTIONAL_MARKERS
```

Then build effective sets as:

```text
built-in defaults
+
user configuration
```

not:

```text
user configuration replaces defaults
```

---

## 6.3 Do not add `knowledge` as a generic documentation keyword

Akashic Tome's historical whitelist includes `"knowledge"` as a book-like name.

Runic Tome should **not** copy this behavior.

The user's report demonstrates why.

Names such as:

* Knowledge Scroll
* Knowledge Fragment
* Knowledge Manuscript
* Tome of Knowledge

may describe a consumable progression item rather than documentation.

Explicitly document:

> The word `knowledge` by itself is not evidence that an item is a persistent guide.

Recognize actual guides structurally, explicitly, by adapter, by positive tag, or by configured item ID.

---

## 6.4 Preserve pack-author escape hatches

Continue supporting:

```text
#runictome:absorb_blocklist
```

as the pack-author hard opt-out.

Continue supporting:

```text
#runictome:guide_books
```

for legitimate guides rejected by the heuristic.

However, functional-item runtime safety must still win over the positive guide tag.

If there is ever a need to override functional safety, that should be a separate deliberate future API/config decision. Do not add a dangerous force override casually in 1.0.1.

---

# 7. Workstream D: repair already-absorbed functional items

Some existing 1.0.0 worlds may already contain items that 1.0.1 now recognizes as functional.

Do not silently leave destructive entries trapped in player libraries.

## 7.1 Extend exclusion recovery

The current `AbsorptionPolicy.findExcluded(...)` / purge infrastructure should recognize the new `FUNCTIONAL_ITEM` reason when evaluating retained stacks.

`/runictome purge-excluded` or the existing equivalent recovery workflow must therefore be capable of locating these entries.

But do **not** simply delete them.

For newly identified functional entries, the preferred recovery sequence is:

1. identify entry as newly unsafe;
2. materialize the retained physical stack;
3. return it to the player inventory or drop safely using `ItemDelivery`;
4. only after successful delivery remove the virtual entry;
5. mark it so the ambient Tome does not immediately reabsorb it if appropriate.

If the existing purge command currently only deletes entries, add a safer migration/recovery operation for functional items rather than repurposing a destructive admin command without notice.

Suggested command:

```text
/runictome recover-excluded
```

or integrate an explicit `recover` mode into the existing purge command.

### Invariant

No 1.0.0 player should lose an already-absorbed functional item merely because 1.0.1 finally learns that the item was never a guide.

---

# 8. Workstream E: Integrated Dynamics first-class support

## 8.1 Add explicit integration

Modify:

```text
integration/ModIntegrations.java
```

Add:

```java
registerIntegratedDynamics();
```

during built-in setup.

The implementation should be equivalent to:

```java
private static void registerIntegratedDynamics() {
    if (!ModList.get().isLoaded("integrateddynamics")) return;

    registerSimpleBook(
        "integrateddynamics",
        "on_the_dynamics_of_integration",
        "integrateddynamics"
    );
}
```

Use the project's actual helper signatures and conventions.

Do not add a compile-time Integrated Dynamics dependency if it is unnecessary.

---

## 8.2 Why explicit support is preferable

The actual item is:

```text
integrateddynamics:on_the_dynamics_of_integration
```

Its registry ID intentionally does not contain:

* book;
* guide;
* manual;
* tome;
* lexicon;
* codex.

Weakening the heuristic to recognize ordinary phrases such as:

```text
integration
dynamics
the
of
```

would be unacceptable.

Akashic Tome solves the same problem with an explicit whitelist entry.

Runic Tome should follow the same principle.

---

## 8.3 Native opening

Integrated Dynamics' item extends its `ItemGui` infrastructure and opens a CyclopsCore-backed info-book container.

Use the normal `ItemBasedAdapter` + retained-stack `UseSimulator` mechanism unless testing demonstrates that Integrated Dynamics needs a specialized adapter.

Do not write a specialized direct-GUI integration without evidence that native item use fails.

---

## 8.4 Integrated Dynamics acceptance test

With Integrated Dynamics installed:

1. obtain **On the Dynamics of Integration**;
2. verify it is recognized without user config;
3. verify automatic absorption works;
4. verify the correct title and icon appear;
5. open it from Runic Tome;
6. verify the actual Integrated Dynamics info-book UI opens;
7. verify navigation/tutorial contents behave normally;
8. extract the guide;
9. verify the exact physical item is returned;
10. deliberately reabsorb it;
11. verify the library entry is restored.

Run on both integrated client and dedicated server.

---

# 9. Workstream F: make reabsorption a real player-facing feature

## 9.1 Preserve the existing crafting mechanism

Runic Tome already supports:

```text
Runic Tome + extracted book -> Runic Tome with book re-filed
```

through the custom absorption recipe.

The current crafting handler also correctly clears:

```text
runictome:extracted
```

from the retained internal copy before storing it.

Preserve this behavior.

This is a good design and closely mirrors Akashic Tome's deliberate attachment recipe.

---

## 9.2 Explicitly support the feature as "Reabsorb"

Treat this as a documented 1.0.1 feature rather than an implementation accident.

Player terminology should consistently use:

```text
Extract
Reabsorb
```

The internal code may continue using absorption/refiling terminology.

---

## 9.3 Add an extracted-book tooltip

Because the marker lives on arbitrary foreign items, use a client tooltip event rather than modifying those item classes.

If:

```java
AbsorptionPolicy.isExtracted(stack)
```

append something equivalent to:

```text
Protected from automatic Runic Tome absorption
Craft with a Runic Tome to reabsorb
```

Use translatable strings.

Style the explanatory text subtly, for example gray/dark gray.

Do not imply that the item is globally soulbound or protected from unrelated mods.

---

## 9.4 Add a quick reabsorb interaction

In addition to crafting, implement a convenient Akashic-inspired shortcut.

Recommended behavior:

> **Sneak-right-click the Runic Tome while holding an extracted book in the offhand to reabsorb that book.**

Requirements:

* Runic Tome must be the actively used item.
* Player must be sneaking.
* Other hand must contain a non-empty stack carrying `runictome:extracted`.
* The item must still pass `AbsorptionPolicy.isExcludedForExplicitAction`.
* It must resolve through a valid guide adapter.
* Store a sanitized one-item copy with the extraction marker removed.
* Consume one physical item only after storage succeeds.
* If storage fails, leave the physical item untouched.
* If it is already owned, follow a deliberately defined duplicate policy rather than silently destroying the item.
* Normal right-click without this exact gesture continues opening the Runic Tome UI.
* Do not accidentally invoke the foreign book's own right-click action during the reabsorb gesture.

Implement the server-authoritative logic in a shared helper rather than duplicating the crafting handler.

Suggested helper:

```text
impl/ExplicitReabsorption.java
```

or equivalent.

Both:

```text
Tome crafting
quick reabsorb
```

should call the same storage/sanitization policy.

---

## 9.5 Duplicate behavior for copied books

A copied physical book also carries the extraction/no-reabsorb marker while the virtual entry remains in the library.

Therefore explicit reabsorption may encounter:

```text
UnlockResult.ALREADY_HAD
```

Define this case intentionally.

Recommended behavior:

* quick reabsorb of an already-owned marked copy does **not** silently destroy it;
* display a message that the book is already in the Tome;
* leave the physical copy untouched.

This matches the safety behavior when `absorbWholeStack=false` and avoids a surprising deletion.

Crafting should retain its documented global duplicate-consumption policy unless changing it is required for consistency.

Do not accidentally turn the convenience feature into a trash button.

---

# 10. Workstream G: improve recognition without making the heuristic dangerous

Akashic Tome is useful inspiration primarily in two areas:

1. deliberate attachment/detachment;
2. explicit support for oddly named documentation items.

Do not copy its broad name matching wholesale.

## 10.1 Audit Akashic Tome's 1.20 known-item list

Review the 1.20 branch's `ConfigHandler` whitelist and compare its entries with actual Forge 1.20.1 mods.

For each candidate:

1. confirm the mod exists for Forge 1.20.1;
2. confirm the item ID is still valid;
3. confirm it is actually persistent documentation;
4. determine whether Runic Tome already handles it through another adapter;
5. add explicit support only when useful.

Do not blindly import stale IDs.

The Integrated Dynamics item is a confirmed candidate.

Other historically whitelisted entries should be considered case-by-case, not automatically copied.

---

## 10.2 Keep the heuristic conservative

The catch-all should favor false negatives over destructive false positives.

A missed guide is inconvenient.

Absorbing a one-use unlock item can destroy player progression resources.

When uncertain, leave the item physical and let:

* `extraBookItemIds`;
* `#runictome:guide_books`;
* a datapack adapter;
* IMC;
* a future built-in integration

opt it in deliberately.

---

# 11. Workstream H: diagnostics and pack-author tooling

## 11.1 Expand `/runictome debug identify`

For the held item, report:

```text
Item ID
NBT/data summary
Extraction marker state
Global absorption policy
Functional-item detector result
Functional detector reason
#runictome:absorb_blocklist state
#runictome:guide_books state
Adapter that would claim it
Adapter priority
Final absorb / do-not-absorb verdict
```

For Patchouli entries, also report where practical:

```text
Patchouli generic/custom
Open strategy: PATCHOULI_DIRECT or NATIVE_ITEM_USE
Resolved physical opener
```

Example:

```text
Item: botania:lexicon
Policy: ALLOWED
Adapter: runictome:patchouli
Patchouli form: custom item
Open strategy: NATIVE_ITEM_USE
Native opener: botania:lexicon
Verdict: absorbable persistent guide
```

Example functional item:

```text
Item: irons_spellbooks:scroll
Functional detector: IRON_SCROLL
Policy: EXCLUDED (FUNCTIONAL_ITEM)
Verdict: never absorb
```

---

## 11.2 Improve `/runictome debug scan`

The registry scan should distinguish:

```text
recognized guide
hard excluded
functional excluded
heuristic rejected
unrecognized
```

At minimum, include functional-safety reasons in the written report.

This gives pack authors a way to audit an entire large modpack before players discover destructive false positives.

---

## 11.3 Improve logging

With `verboseLogging=true`, log decisions in a structured way.

Recommended format:

```text
Runic Tome absorption:
item=<id>
policy=<allowed/excluded>
reason=<reason>
adapter=<adapter or none>
```

Do not spam normal logs when verbose mode is disabled.

Reflection failures for an installed optional compatibility target should produce one useful warning, not repeated per-stack warnings.

---

# 12. File-level implementation map

The exact final file layout may differ if the current source suggests a cleaner home, but all responsibilities below must be covered.

| File / area                                        | Required work                                                                                                                       |
| -------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- |
| `integration/patchouli/PatchouliGuideAdapter.java` | Add generic-vs-custom open strategy; restore native-use behavior safely for validated custom items.                                 |
| `impl/UseSimulator.java`                           | Preserve existing safeguards; only modify if necessary to expose a useful result/diagnostic to the adapter.                         |
| `impl/AbsorptionPolicy.java`                       | Add functional-item exclusion reason and global detector call.                                                                      |
| `impl/FunctionalItemDetector.java`                 | New centralized functional/consumable classifier.                                                                                   |
| `integration/...Iron...`                           | Optional cached reflective Iron's Spellbooks detector.                                                                              |
| `integration/HeuristicBookAdapter.java`            | Use shared safety concepts rather than being the only place functional naming is considered.                                        |
| `RunicTomeConfig.java`                             | Ensure built-in safety defaults are merged rather than replaceable through stale configs. Do not add `knowledge` to guide keywords. |
| `integration/ModIntegrations.java`                 | Register Integrated Dynamics explicitly.                                                                                            |
| `event/CraftingAbsorptionHandler.java`             | Route deliberate reabsorption through a shared helper where sensible.                                                               |
| `impl/ExplicitReabsorption.java`                   | Shared server-authoritative reabsorption implementation if introduced.                                                              |
| `item/RunicTomeItem.java`                          | Add sneak-right-click + marked offhand quick-reabsorb gesture without disturbing normal UI opening.                                 |
| client tooltip event                               | Explain the extracted marker and reabsorption method.                                                                               |
| `command/RunicTomeCommand.java`                    | Expand identify/scan diagnostics and add safe excluded-item recovery if needed.                                                     |
| `impl/AbsorptionScan.java`                         | Include functional/exclusion reason reporting.                                                                                      |
| `assets/runictome/lang/en_us.json`                 | Add all new user-facing text.                                                                                                       |
| tests                                              | Add regression coverage described below.                                                                                            |
| `README.md`                                        | Document functional-item policy, Integrated Dynamics, and Reabsorption.                                                             |
| `CURSEFORGE_DESCRIPTION.md`                        | Update relevant feature/compatibility wording.                                                                                      |
| `CHANGELOG.md`                                     | Add 1.0.1 release entry.                                                                                                            |
| `gradle.properties`                                | `mod_version=1.0.1`.                                                                                                                |

---

# 13. Automated test requirements

Do not consider 1.0.1 complete merely because it compiles.

## 13.1 Patchouli opening tests

Cover:

* generic Patchouli stack -> `PATCHOULI_DIRECT`;
* valid retained custom stack -> `NATIVE_ITEM_USE`;
* empty retained stack + valid Patchouli canonical custom stack -> `NATIVE_ITEM_USE`;
* mismatched retained stack -> rejected;
* canonical stack that identifies as a different key -> rejected;
* missing opener -> direct Patchouli fallback;
* Patchouli `bookId` that coincidentally equals an item ID -> never accepted solely because of that coincidence.

The last test prevents reintroduction of the original unsafe behavior.

---

## 13.2 Functional safety tests

Verify:

* functional veto is applied before adapter probing;
* a functional item cannot be force-absorbed by the positive guide tag;
* a functional item cannot be absorbed by a config adapter;
* a functional item cannot be absorbed by a datapack adapter;
* a functional item cannot be absorbed through deliberate Tome crafting;
* a normal persistent guide remains allowed.

---

## 13.3 Iron's compatibility tests

Where full Iron's classes cannot be loaded in unit tests, split reflective integration from decision logic so the reflection wrapper can be tested independently or covered in integration tests.

Required real-mod cases:

* base Iron's `Scroll`;
* one Iron's `SpellBook`;
* one `ISpellContainer`;
* the exact knowledge/learning item from the player report once its registry ID/class is identified;
* at least one Iron's addon item if available.

All functional cases must remain physical.

---

## 13.4 Stale-config tests

Simulate an existing config that lacks a newly added built-in blocked namespace/default.

Verify that immutable built-in safety still applies.

A player's old TOML must not disable protections added by 1.0.1 merely because Forge did not rewrite the config.

---

## 13.5 Reabsorption tests

Cover:

### Extraction round trip

```text
absorb
-> extract
-> physical marked item
-> deliberate reabsorb
-> virtual entry restored
```

Verify:

* source is consumed only after successful storage;
* retained internal stack does not contain `runictome:extracted`;
* extracting it again creates a freshly marked physical stack.

### Failed reabsorption

If adapter resolution/storage fails:

* physical item remains;
* count remains unchanged;
* marker remains;
* no phantom library entry appears.

### Functional item

An accidentally marked functional item must still fail reabsorption because explicit actions bypass only `EXTRACTED`, not `FUNCTIONAL_ITEM`.

### Already-owned marked copy

Quick reabsorb must report "already stored" and leave the copy physical.

---

## 13.6 Integrated Dynamics tests

At unit level, test adapter registration logic where practical.

Actual GUI behavior must be covered manually with the mod installed.

---

# 14. Manual integration matrix

Run the finished build in a real Forge 1.20.1 instance.

| Mod / case                                 | Required result                                                                |
| ------------------------------------------ | ------------------------------------------------------------------------------ |
| Botania: Lexica Botania                    | Absorbs, opens correctly, awards initial-use advancement.                      |
| Botania: already-earned Lexica advancement | Opens normally without errors or duplicate effects.                            |
| Ars Nouveau: Worn Notebook                 | Continues opening normally through custom Patchouli native-use strategy.       |
| Generic Patchouli guide book               | Opens through direct Patchouli strategy without unintended native item replay. |
| Iron's Spells: Scroll                      | Never absorbed.                                                                |
| Iron's Spells: SpellBook                   | Never absorbed.                                                                |
| Iron's Spells: spell container             | Never absorbed.                                                                |
| Reported one-use knowledge/learning scroll | Never absorbed and still performs its normal learning/consumption behavior.    |
| Integrated Dynamics guide                  | Automatically recognized, absorbed, opened, extracted, and reabsorbed.         |
| Vanilla written book                       | Existing deliberate-crafting behavior remains intact.                          |
| Tinkers manuals                            | Existing integration remains intact.                                           |
| Immersive Engineering manual               | Existing integration remains intact.                                           |
| Modonomicon                                | Existing integration remains intact.                                           |
| MCA books                                  | Existing integration remains intact.                                           |
| Extracted guide                            | Not automatically reabsorbed.                                                  |
| Extracted guide + Tome crafting            | Reabsorbs.                                                                     |
| Extracted guide + quick gesture            | Reabsorbs.                                                                     |
| Copied marked guide already in library     | Quick gesture does not destroy duplicate unexpectedly.                         |
| `#runictome:absorb_blocklist` item         | Never absorbed.                                                                |
| positive guide-tagged normal guide         | Absorbs.                                                                       |
| positive guide-tagged functional item      | Functional safety wins; remains physical.                                      |

Repeat the important cases on a dedicated server.

---

# 15. Absorption-channel regression matrix

Every safety-sensitive test item should be passed through every path that can cause absorption.

Verify each relevant classification under:

1. direct pickup;
2. crafting output;
3. smelting/output hooks if applicable;
4. container-close handling;
5. periodic safety sweep;
6. `/give` followed by sweep;
7. explicit Tome crafting;
8. quick reabsorption.

The outcome must not depend on which event first noticed the stack.

`AbsorptionPolicy` should remain the single final authority.

---

# 16. UX requirements

## 16.1 Extracted item tooltip

Suggested localization:

```json
"tooltip.runictome.extracted": "Protected from automatic Runic Tome absorption",
"tooltip.runictome.reabsorb": "Craft with a Runic Tome to reabsorb"
```

Wording may be refined to match the existing UI.

---

## 16.2 Quick reabsorption feedback

Success:

```text
Reabsorbed <Book Name> into your Runic Tome.
```

Already stored:

```text
<Book Name> is already in your Runic Tome.
```

Invalid/functional:

```text
<Book Name> cannot be stored in the Runic Tome.
```

No silent failures.

---

## 16.3 Preserve the vanilla-style 1.0.0 GUI

1.0.1 should not redesign the new 1.0.0 screen.

Any new information placed there must fit the existing vanilla-style visual language.

Do not expand the panel merely to advertise reabsorption.

The extracted-item tooltip and crafting/gesture interaction are better places for this information.

---

# 17. Compatibility and versioning requirements

## Network

**Keep protocol `6`.**

None of the required work needs a new client/server packet.

The quick reabsorb action can be handled server-authoritatively through normal item interaction.

Do not bump the protocol merely for diagnostics or internal adapter behavior.

---

## Public API

**Keep API version `4`.**

Prefer internal classes/helpers.

Do not add methods to `GuideSystemAdapter` merely to model Patchouli's internal open strategy.

A future API revision can expose richer guide semantics if third-party demand appears.

---

## Save format

**No save migration should be required.**

Continue reading all 1.0.0 library data.

The recovery system for incorrectly stored functional items should operate against existing retained stacks.

---

## Config

Avoid gratuitous new config keys.

The existing:

```text
absorption.absorbViaCrafting
```

already governs the deliberate crafting route and therefore serves as the server option controlling craft-based reabsorption.

Do not add a redundant `allowReabsorbExtracted` option unless implementation reveals a real need to configure those behaviors separately.

---

# 18. Documentation corrections

## README

Add sections covering:

### What the Tome absorbs

Explain that it stores persistent documentation, not:

* spellbooks used as equipment;
* spell scrolls;
* skill books;
* upgrade books;
* one-use learning items;
* other functional book-shaped tools.

### Reabsorbing extracted books

Explain:

```text
Extracted books are protected from automatic absorption.

To return one:
- craft it together with the Runic Tome; or
- sneak-right-click the Tome with the extracted book in your offhand.
```

### Pack-author overrides

Document:

```text
#runictome:guide_books
#runictome:absorb_blocklist
extraBookItemIds
/runictome debug identify
/runictome debug scan
```

Clarify that the hard safety layer can override accidental positive recognition of functional items.

---

## Correct the Iron's documentation mismatch

The existing changelog/documentation claims structural Iron's Spellbooks recognition involving:

```text
SpellBook
ISpellContainer.isSpellContainer
```

but the current 1.0.0 source does not contain the corresponding implementation.

1.0.1 should either:

1. restore the structural implementation as specified above, making the claim true again; and
2. add regression tests so it cannot silently disappear later.

Do not merely edit the documentation to hide the regression.

---

# 19. Suggested 1.0.1 changelog content

The coding agent should update the final wording after implementation and testing, but the release should communicate roughly:

```markdown
## [1.0.1] - <release date>

### Fixed

- Opening custom guide books through the Runic Tome now preserves their normal
  right-click behavior. This fixes advancements and other first-use effects,
  including Botania's Lexica Botania advancement.
- Functional and consumable book-like items are no longer mistaken for guide
  books. Iron's Spells 'n Spellbooks scrolls, spellbooks and spell containers
  are protected structurally rather than relying only on item names.
- Added built-in support for Integrated Dynamics' On the Dynamics of Integration
  guide book.
- Built-in absorption safety rules remain active even with older config files
  that predate newer exclusions.

### Added

- Extracted books can be deliberately reabsorbed without removing their
  protection from normal automatic absorption.
- Craft an extracted book with the Runic Tome to return it, or sneak-right-click
  the Tome with the extracted book in the offhand.
- Extracted books now explain their reabsorption behavior in their tooltip.
- Absorption diagnostics now report functional-item exclusions and opening
  strategies more clearly.

### Compatibility

- No save-data change.
- Network protocol remains 6.
- Public API remains 4.
```

Adjust claims to match the final implementation exactly.

---

# 20. Implementation order

Execute the work in this order.

## Phase 1: baseline

1. Checkout current `main`.
2. Record HEAD.
3. Run existing test suite.
4. Build 1.0.0 unchanged.
5. Record baseline test count and failures.
6. Do not modify existing tests merely to make later failures disappear.

## Phase 2: safety

7. Introduce centralized functional-item detector.
8. Integrate it into `AbsorptionPolicy`.
9. Add structural Iron's protection.
10. Merge immutable heuristic safety defaults with old config values.
11. Add unit tests.
12. Verify all existing tests still pass.

## Phase 3: native opening

13. Refactor Patchouli opening strategy.
14. Implement validated native opener resolution.
15. Add tests for direct/native selection and mismatched IDs.
16. Test Botania Lexica in-game.
17. Test Ars Nouveau Worn Notebook.
18. Test generic Patchouli book.

## Phase 4: explicit integrations

19. Add Integrated Dynamics registration.
20. Test its native UI on client and dedicated server.
21. Review other Akashic Tome 1.20 whitelist candidates and add only verified persistent guides worth supporting.

## Phase 5: reabsorption

22. Extract shared deliberate-reabsorption helper if warranted.
23. Preserve crafting reabsorption.
24. Add extracted tooltip.
25. Add sneak-right-click/offhand shortcut.
26. Test extraction/reabsorption round trips and failure paths.

## Phase 6: recovery and diagnostics

27. Extend identify/scan output.
28. Ensure already-absorbed functional entries can be recovered safely.
29. Test recovery with full inventory so `ItemDelivery` ground fallback is exercised.

## Phase 7: release

30. Run complete automated suite.
31. Run the manual compatibility matrix.
32. Run dedicated-server smoke test.
33. Bump `mod_version` to `1.0.1`.
34. Update README, CurseForge description where necessary, and changelog.
35. Build the release jar from a clean tree.
36. Verify no unexpected protocol/API/save changes slipped in.

---

# 21. Definition of done

Version 1.0.1 is complete only when all of the following are true:

* [ ] Lexica Botania opened through Runic Tome earns Botania's initial-use advancement.
* [ ] Custom Patchouli books execute validated native-use behavior.
* [ ] Generic Patchouli books still open normally.
* [ ] No Patchouli key is converted to an item merely because the two IDs happen to match.
* [ ] Iron's scrolls are structurally protected.
* [ ] Iron's spellbooks are structurally protected.
* [ ] Iron's spell containers are structurally protected.
* [ ] The reported one-use knowledge/learning item remains physical and usable.
* [ ] Functional protection applies before every adapter.
* [ ] Positive guide tags cannot accidentally defeat functional safety.
* [ ] Old config files cannot remove newly built-in safety defaults.
* [ ] Integrated Dynamics' guide is recognized with no user configuration.
* [ ] Integrated Dynamics' guide opens its real native interface.
* [ ] Extracted books remain exempt from automatic absorption.
* [ ] Extracted books can be deliberately reabsorbed.
* [ ] Reabsorbed retained stacks do not keep `runictome:extracted`.
* [ ] Failed reabsorption never consumes the physical item.
* [ ] Already-owned copied books are not silently deleted by the convenience action.
* [ ] Already-absorbed newly-unsafe functional items have a non-destructive recovery path.
* [ ] `/runictome debug identify` explains functional-item vetoes.
* [ ] `/runictome debug scan` can expose the same safety information across a pack.
* [ ] Existing 1.0.0 saves load unchanged.
* [ ] Existing Tinkers, MCA, Modonomicon, Immersive Engineering, vanilla-book, extraction, copying, favorites, Curios, and absorption-pause behavior remains intact.
* [ ] Network protocol remains `6`.
* [ ] Public API remains `4`.
* [ ] Full automated suite passes.
* [ ] Dedicated-server integration tests pass.
* [ ] `gradlew build` succeeds from a clean tree.

---

# 22. Source anchors used for this specification

The implementation decisions above were based on the following source rather than assumptions.

## Runic Tome

Repository:

```text
otectus/runic-tome
```

Baseline:

```text
main
e3abf926e631f2f0839afb1a2e16b3fe5d4ec595
```

Key files:

```text
gradle.properties
src/main/java/com/otectus/runictome/api/GuideSystemAdapter.java
src/main/java/com/otectus/runictome/impl/UseSimulator.java
src/main/java/com/otectus/runictome/impl/AbsorptionPolicy.java
src/main/java/com/otectus/runictome/impl/BookExtraction.java
src/main/java/com/otectus/runictome/impl/TomeCraftingMatcher.java
src/main/java/com/otectus/runictome/event/CraftingAbsorptionHandler.java
src/main/java/com/otectus/runictome/integration/HeuristicBookAdapter.java
src/main/java/com/otectus/runictome/integration/ModIntegrations.java
src/main/java/com/otectus/runictome/integration/patchouli/PatchouliGuideAdapter.java
src/main/java/com/otectus/runictome/client/screen/RunicTomeScreen.java
src/main/java/com/otectus/runictome/item/RunicTomeItem.java
src/main/java/com/otectus/runictome/RunicTomeConfig.java
README.md
CHANGELOG.md
RUNIC-TOME-AUDIT.md
```

## Botania

Target source line:

```text
VazkiiMods/Botania
branch: 1.20.x
Xplat/src/main/java/vazkii/botania/common/item/LexicaBotaniaItem.java
Xplat/src/main/java/vazkii/botania/common/advancements/UseItemSuccessTrigger.java
Xplat/src/main/java/vazkii/botania/data/AdvancementProvider.java
```

Confirmed behavior:

```text
LexicaBotaniaItem.use(...)
-> UseItemSuccessTrigger.INSTANCE.trigger(...)
-> PatchouliAPI.openBookGUI(...)
```

and:

```text
lexicon_use
-> UseItemSuccessTrigger
-> BotaniaItems.lexicon
```

## Iron's Spells 'n Spellbooks

Target:

```text
iron431/irons-spells-n-spellbooks
1.20.1 line: 1.20.1-legacy
```

Relevant contracts/classes:

```text
io.redspace.ironsspellbooks.item.Scroll
io.redspace.ironsspellbooks.item.SpellBook
io.redspace.ironsspellbooks.api.item.IScroll
io.redspace.ironsspellbooks.api.spells.ISpellContainer
```

Important semantic:

```text
Scroll is a functional casting item and is removed after its successful use.
```

Therefore it is not documentation merely because it is a scroll.

## Integrated Dynamics

Target:

```text
CyclopsMC/IntegratedDynamics
branch: master-1.20-lts
```

Guide:

```text
integrateddynamics:on_the_dynamics_of_integration
```

Class:

```text
org.cyclops.integrateddynamics.item.ItemOnTheDynamicsOfIntegration
```

The guide extends CyclopsCore's `ItemGui` infrastructure and provides the Integrated Dynamics info-book container.

## Akashic Tome

Reference:

```text
VazkiiMods/AkashicTome
branch: 1.20
```

Relevant files:

```text
AttachementRecipe.java
MorphingHandler.java
TomeItem.java
ConfigHandler.java
```

Useful concepts adopted:

* deliberate Tome + book attachment;
* deliberate removal/return semantics;
* explicit whitelist support for oddly named guides;
* explicit `integrateddynamics:on_the_dynamics_of_integration` support.

Concept deliberately **not** copied:

* broad `"knowledge"` name matching.

Runic Tome should learn from Akashic Tome's explicit compatibility mechanisms without sacrificing the stronger safety guarantees of Runic Tome's virtual-storage architecture.

---

# 23. Final architectural principle

After 1.0.1, adding support for a new mod should not require asking:

> "Does the item name contain book or tome?"

The system should instead ask:

> "Is this persistent documentation, can we identify it reliably, and can we reproduce its normal opening semantics without changing or destroying player state?"

That distinction should govern every future Runic Tome integration.
