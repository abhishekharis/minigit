package com.coolstuff.minigit.core;

import java.nio.file.Path;

/** Thrown by {@link Repository#open} when the directory has no {@code .minigit} repository. */
public class RepositoryNotFoundException extends RuntimeException {

    public RepositoryNotFoundException(Path dir) {
        super("Not a minigit repository (no .minigit directory in " + dir + ")");
    }
}
