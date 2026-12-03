package com.coolstuff.minigit.core;

import java.util.Objects;

/**
 * One entry of a {@link Tree}. {@code mode} is {@link #FILE_MODE} for a blob and
 * {@link #DIRECTORY_MODE} for a subtree; {@code name} is a single path segment (never contains '/').
 */
public record TreeEntry(String mode, String name, ObjectId id) {

    public static final String FILE_MODE = "100644";
    public static final String DIRECTORY_MODE = "040000";

    public TreeEntry {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(id, "id");
        if (name.isEmpty() || name.indexOf('/') >= 0 || name.indexOf('\0') >= 0
                || name.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("Invalid tree entry name: '" + name + "'");
        }
    }

    public boolean isDirectory() {
        return DIRECTORY_MODE.equals(mode);
    }
}
