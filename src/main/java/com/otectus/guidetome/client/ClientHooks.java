package com.otectus.guidetome.client;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.client.screen.GuideTomeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Entry points called from common code — kept as a thin indirection so common classes do not
 * reference client-only types at classload time.
 */
public final class ClientHooks {

    private ClientHooks() {}

    public static void openGuideTomeScreen() {
        Minecraft.getInstance().setScreen(new GuideTomeScreen());
    }

    /**
     * Opens the vanilla book reader for a written book or book-and-quill retained in the tome.
     * In 1.21.1 {@link BookViewScreen.BookAccess#fromItem} returns {@code null} when a book has no
     * page component yet, so fall back to {@link BookViewScreen#EMPTY_ACCESS}.
     */
    public static void openVanillaBook(ItemStack stack) {
        BookViewScreen.BookAccess access = BookViewScreen.BookAccess.fromItem(stack);
        Minecraft.getInstance().setScreen(
                new BookViewScreen(access != null ? access : BookViewScreen.EMPTY_ACCESS));
    }

    /**
     * Reflectively opens MCA Reborn's {@code ExtendedBookScreen} for an
     * {@code ExtendedWrittenBookItem}. MCA's normal server-driven {@code OpenGuiRequest(BOOK)}
     * packet inspects {@code client.player.getItemInHand(MAIN_HAND)} on arrival, which fails once
     * {@code UseSimulator} restores the player's hand. Calling {@code getBook(ItemStack)} and
     * opening {@code ExtendedBookScreen} directly preserves custom page components and avoids any
     * compile-time MCA dependency.
     */
    public static boolean openMcaExtendedBook(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Class<?> bookItemClass = findMcaExtendedWrittenBookClass(stack.getItem().getClass());
        if (bookItemClass == null) return false;
        try {
            String className = bookItemClass.getName();
            int idx = className.lastIndexOf(".item.");
            if (idx <= 0) return false;
            String mcaPkg = className.substring(0, idx);
            Method getBook = bookItemClass.getMethod("getBook", ItemStack.class);
            Object book = getBook.invoke(stack.getItem(), stack);
            if (book == null) return false;

            Class<?> screenClass = Class.forName(mcaPkg + ".client.gui.ExtendedBookScreen",
                    false, bookItemClass.getClassLoader());
            for (Class<?> bookType = book.getClass(); bookType != null; bookType = bookType.getSuperclass()) {
                try {
                    Constructor<?> ctor = screenClass.getConstructor(bookType);
                    Object screen = ctor.newInstance(book);
                    if (screen instanceof Screen mcScreen) {
                        Minecraft.getInstance().setScreen(mcScreen);
                        return true;
                    }
                } catch (NoSuchMethodException ignored) {
                    // try superclass
                }
            }
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("Guide Tome: failed to open MCA ExtendedBookScreen directly", t);
        }
        return false;
    }

    private static Class<?> findMcaExtendedWrittenBookClass(Class<?> itemClass) {
        for (Class<?> c = itemClass; c != null; c = c.getSuperclass()) {
            if ("ExtendedWrittenBookItem".equals(c.getSimpleName())
                    && c.getName().contains(".mca.item.")) {
                return c;
            }
        }
        return null;
    }
}
