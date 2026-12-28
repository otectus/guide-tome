package com.otectus.guidetome.capability;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.IGuideTomeData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.UnknownNullability;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public class GuideTomeData implements IGuideTomeData {

    private final LinkedHashSet<BookKey> books = new LinkedHashSet<>();
    private final LinkedHashMap<BookKey, ItemStack> bookStacks = new LinkedHashMap<>();
    /**
     * Raw serialized stack tags for entries whose item or data component could not be parsed on
     * load (for example, while an optional guidebook mod is temporarily uninstalled). Retaining the
     * raw NBT prevents saving the world from silently destroying recoverable book data while the
     * mod is absent; once the mod returns, the next load parses the original stack cleanly.
     */
    private final LinkedHashMap<BookKey, CompoundTag> unparsedBookStacks = new LinkedHashMap<>();
    private final LinkedHashSet<BookKey> favorites = new LinkedHashSet<>();
    private boolean receivedTome = false;
    private int stashedTomes = 0;
    private boolean absorptionPaused = false;

    @Override
    public boolean hasBook(BookKey key) {
        return books.contains(key);
    }

    @Override
    public boolean unlockBook(BookKey key) {
        return unlockBook(key, ItemStack.EMPTY);
    }

    @Override
    public boolean unlockBook(BookKey key, ItemStack sourceStack) {
        boolean added = books.add(key);
        if ((added || !bookStacks.containsKey(key)) && sourceStack != null && !sourceStack.isEmpty()) {
            ItemStack retained = sourceStack.copy();
            retained.setCount(1);
            bookStacks.put(key, retained);
            unparsedBookStacks.remove(key);
        }
        return added;
    }

    @Override
    public ItemStack getBookStack(BookKey key) {
        ItemStack stack = bookStacks.get(key);
        return stack == null ? ItemStack.EMPTY : stack.copy();
    }

    /** True when this entry has preserved raw NBT from a currently-unavailable item or component. */
    public boolean hasUnparsedStack(BookKey key) {
        return unparsedBookStacks.containsKey(key);
    }

    @Override
    public boolean lockBook(BookKey key) {
        favorites.remove(key); // a locked book can't stay favorited
        bookStacks.remove(key);
        unparsedBookStacks.remove(key);
        return books.remove(key);
    }

    /** Book count without allocating a snapshot — used by the per-frame UI header. */
    public int bookCount() {
        return books.size();
    }

    /** Resets every field to the state of a freshly-constructed instance. */
    public void clear() {
        books.clear();
        bookStacks.clear();
        unparsedBookStacks.clear();
        favorites.clear();
        receivedTome = false;
        stashedTomes = 0;
        absorptionPaused = false;
    }

    /**
     * An immutable snapshot, not a live view. Callers (the public API, the tome UI, commands, the
     * policy purge) frequently iterate this while the server absorbs or removes a book; an
     * {@code unmodifiableCollection} wrapper would still throw
     * {@link java.util.ConcurrentModificationException} and would silently change under the caller.
     */
    @Override
    public Collection<BookKey> getBooks() {
        return List.copyOf(books);
    }

    @Override
    public boolean isFavorite(BookKey key) {
        return favorites.contains(key);
    }

    @Override
    public boolean toggleFavorite(BookKey key) {
        if (!books.contains(key)) return false; // only unlocked books can be favorited
        if (favorites.remove(key)) return false;
        favorites.add(key);
        return true;
    }

    /** An immutable snapshot; see {@link #getBooks()}. */
    @Override
    public Collection<BookKey> getFavorites() {
        return List.copyOf(favorites);
    }

    @Override
    public boolean hasReceivedTome() {
        return receivedTome;
    }

    @Override
    public void setReceivedTome(boolean value) {
        this.receivedTome = value;
    }

    @Override
    public boolean isAbsorptionPaused() {
        return absorptionPaused;
    }

    @Override
    public void setAbsorptionPaused(boolean paused) {
        this.absorptionPaused = paused;
    }

    @Override
    public int getStashedTomes() {
        return stashedTomes;
    }

    @Override
    public void setStashedTomes(int count) {
        this.stashedTomes = Math.max(0, count);
    }

    @Override
    public void copyFrom(IGuideTomeData other) {
        this.books.clear();
        this.bookStacks.clear();
        this.unparsedBookStacks.clear();
        for (BookKey key : other.getBooks()) {
            unlockBook(key, other.getBookStack(key));
        }
        if (other instanceof GuideTomeData impl) {
            for (Map.Entry<BookKey, CompoundTag> entry : impl.unparsedBookStacks.entrySet()) {
                if (this.books.contains(entry.getKey()) && !this.bookStacks.containsKey(entry.getKey())) {
                    this.unparsedBookStacks.put(entry.getKey(), entry.getValue().copy());
                }
            }
        }
        this.favorites.clear();
        this.favorites.addAll(other.getFavorites());
        this.receivedTome = other.hasReceivedTome();
        this.stashedTomes = other.getStashedTomes();
        this.absorptionPaused = other.isAbsorptionPaused();
    }

    /** Replaces the entire in-memory state from an authoritative network sync payload. */
    public void applySync(List<Map.Entry<BookKey, ItemStack>> syncedBooks,
                          List<BookKey> syncedFavorites,
                          boolean receivedTome,
                          int stashedTomes,
                          boolean absorptionPaused) {
        clear();
        for (Map.Entry<BookKey, ItemStack> entry : syncedBooks) {
            if (entry.getKey() != null) {
                unlockBook(entry.getKey(), entry.getValue() == null ? ItemStack.EMPTY : entry.getValue());
            }
        }
        for (BookKey fav : syncedFavorites) {
            if (fav != null && books.contains(fav)) {
                favorites.add(fav);
            }
        }
        this.receivedTome = receivedTome;
        this.stashedTomes = Math.max(0, stashedTomes);
        this.absorptionPaused = absorptionPaused;
    }

    @Override
    public @UnknownNullability CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (BookKey key : books) {
            CompoundTag entry = key.toNbt();
            ItemStack stack = bookStacks.get(key);
            if (stack != null && !stack.isEmpty()) {
                try {
                    entry.put("stack", stack.save(provider));
                } catch (Throwable t) {
                    GuideTome.LOGGER.warn("Guide Tome: failed to serialize retained stack for {}; keeping key", key, t);
                    CompoundTag fallback = unparsedBookStacks.get(key);
                    if (fallback != null) {
                        entry.put("stack", fallback.copy());
                    }
                }
            } else {
                CompoundTag preserved = unparsedBookStacks.get(key);
                if (preserved != null) {
                    entry.put("stack", preserved.copy());
                }
            }
            list.add(entry);
        }
        tag.put("books", list);
        ListTag favs = new ListTag();
        for (BookKey key : favorites) {
            favs.add(key.toNbt());
        }
        tag.put("favorites", favs);
        tag.putBoolean("receivedTome", receivedTome);
        tag.putInt("stashedTomes", stashedTomes);
        tag.putBoolean("absorptionPaused", absorptionPaused);
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        books.clear();
        bookStacks.clear();
        unparsedBookStacks.clear();
        ListTag list = tag.getList("books", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            // Skip malformed entries instead of letting one bad key abort the whole load;
            // the LinkedHashSet handles duplicates automatically.
            CompoundTag entry = list.getCompound(i);
            BookKey.fromNbt(entry).ifPresent(key -> {
                if (entry.contains("stack", Tag.TAG_COMPOUND)) {
                    CompoundTag stackTag = entry.getCompound("stack");
                    ItemStack parsed = parseRetainedStack(provider, key, stackTag);
                    if (!parsed.isEmpty()) {
                        unlockBook(key, parsed);
                    } else {
                        unlockBook(key);
                        // Preserve raw NBT while an optional mod or component is temporarily absent
                        // so re-saving does not silently destroy recoverable item data.
                        if (!bookStacks.containsKey(key) && !stackTag.isEmpty()) {
                            unparsedBookStacks.put(key, stackTag.copy());
                        }
                    }
                } else {
                    unlockBook(key);
                }
            });
        }
        favorites.clear();
        ListTag favs = tag.getList("favorites", Tag.TAG_COMPOUND);
        for (int i = 0; i < favs.size(); i++) {
            // Only honor favorites that are still unlocked, in case data drifted.
            BookKey.fromNbt(favs.getCompound(i)).filter(books::contains).ifPresent(favorites::add);
        }
        this.receivedTome = tag.getBoolean("receivedTome");
        this.stashedTomes = Math.max(0, tag.getInt("stashedTomes"));
        // Absent in saves written before 0.9.0; getBoolean answers false, which is the intended
        // default for an upgraded world.
        this.absorptionPaused = tag.getBoolean("absorptionPaused");
    }

    private static ItemStack parseRetainedStack(HolderLookup.Provider provider, BookKey key,
                                                CompoundTag stackTag) {
        if (stackTag == null || stackTag.isEmpty()) return ItemStack.EMPTY;
        try {
            return ItemStack.parse(provider, stackTag).orElseGet(() -> {
                GuideTome.LOGGER.warn(
                        "Guide Tome: retained stack for {} could not be resolved (missing mod or incompatible data); "
                                + "preserving raw data until the item is available again",
                        key);
                return ItemStack.EMPTY;
            });
        } catch (Throwable t) {
            GuideTome.LOGGER.warn(
                    "Guide Tome: failed to parse retained stack for {}; preserving raw data",
                    key, t);
            return ItemStack.EMPTY;
        }
    }
}
