package com.otectus.guidetome.api;

/**
 * Outcome of attempting to unlock a book into a player's tome. Callers consume one source item
 * only for {@link #ADDED}; duplicates and failed stores always remain physical.
 */
public enum UnlockResult {
    /** The book was newly added to the player's tome. */
    ADDED,
    /** The player already had the book; nothing changed but it is safely stored. */
    ALREADY_HAD,
    /** The book could not be stored (capability absent or an error occurred). */
    FAILED;

    /** Whether the library contains the book after the attempt. This does not imply consumption. */
    public boolean isStored() {
        return this != FAILED;
    }
}
