package com.coolstuff.minigit.core;

import java.nio.file.Path;

/** Thrown by {@link Repository#init} when the directory already contains a {@code .minigit}. */
public class RepositoryAlreadyExistsException extends RuntimeException {

    public RepositoryAlreadyExistsException(Path dir) {
        super("A minigit repository already exists in " + dir);
    }
}
