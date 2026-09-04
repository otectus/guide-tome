package com.otectus.guidetome.impl;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.api.UnlockResult;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Filing a book back into the tome because its owner asked — by crafting it with the tome, or by
 * sneak-using the tome with the book in the offhand.
 *
 * <p>Server-authoritative and shared by both paths so they can never disagree about what is stored
 * or what is consumed: exactly one item, and only when the book was <em>newly</em> added.
 */
public final class ExplicitReabsorption {

    private ExplicitReabsorption() {}

    /**
     * The single copy to retain in the library. The extraction marker is this mod's bookkeeping,
     * not part of the book; storing it would leave a marked stack sitting in the library for no
     * reason. Never mutates {@code source}.
     */
    public static ItemStack sanitize(ItemStack source) {
        ItemStack retained = source.copyWithCount(1);
        AbsorptionPolicy.clearExtracted(retained);
        return retained;
    }

    public enum Outcome { STORED, ALREADY_STORED, REJECTED, FAILED }

    /** What happened, plus the name to put in the player's message (captured before any shrink). */
    public record Result(Outcome outcome, @Nullable BookKey key, @Nullable UnlockResult unlock,
                         Component bookName) {}

    /**
     * Pure core: identify, store, and consume at most one item. {@code source} is only shrunk on
     * {@link UnlockResult#ADDED} — a duplicate or a failed store leaves the player's item alone.
     */
    public static Result apply(ItemStack source,
                               Function<ItemStack, Optional<BookKey>> identify,
                               BiFunction<BookKey, ItemStack, UnlockResult> store) {
        if (source == null || source.isEmpty()) {
            return new Result(Outcome.REJECTED, null, null, Component.empty());
        }
        // Name it first: shrinking the last item leaves the stack empty, at which point
        // getHoverName() would report "Air".
        Component bookName = source.getHoverName();
        Optional<BookKey> maybe = identify.apply(source);
        if (maybe.isEmpty()) {
            return new Result(Outcome.REJECTED, null, null, bookName);
        }
        BookKey key = maybe.get();
        UnlockResult result = store.apply(key, sanitize(source));
        switch (result) {
            case ADDED -> {
                source.shrink(1);
                return new Result(Outcome.STORED, key, result, bookName);
            }
            case ALREADY_HAD -> {
                return new Result(Outcome.ALREADY_STORED, key, result, bookName);
            }
            default -> {
                return new Result(Outcome.FAILED, key, result, bookName);
            }
        }
    }

    /** Production store: sanitize, file, log. Used directly by the crafting path. */
    public static UnlockResult store(ServerPlayer sp, BookKey key, ItemStack source) {
        UnlockResult result = GuideTomeAPI.unlockBook(sp, key, sanitize(source));
        AbsorptionLog.decision("explicit", source, Optional.of(key), result);
        return result;
    }

    /**
     * The sneak-use gesture. Always tells the player what happened: a silent no-op would look like
     * a broken keybind.
     */
    public static Result reabsorbHeld(ServerPlayer sp, ItemStack source) {
        Result result = apply(source,
                AdapterRegistry.get()::identifyForExplicitAction,
                (key, retained) -> store(sp, key, retained));
        String message = switch (result.outcome()) {
            case STORED -> "guidetome.reabsorb.success";
            case ALREADY_STORED -> "guidetome.reabsorb.already_had";
            default -> "guidetome.reabsorb.rejected";
        };
        sp.displayClientMessage(Component.translatable(message, result.bookName()), true);
        return result;
    }
}
