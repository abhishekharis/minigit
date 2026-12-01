package com.coolstuff.minigit.core;

/**
 * Content-addressable storage for {@link GitObject}s, keyed by the {@link ObjectId} (SHA-1 of the
 * framed bytes) of their content.
 */
public interface ObjectStore {

    /**
     * Stores the given object if it is not already present, and returns the {@link ObjectId} that
     * identifies its content. Writing identical content more than once is a no-op after the first
     * write: the same bytes always hash to the same id.
     */
    ObjectId write(GitObject obj);

    /**
     * Reads back the object previously stored under the given id.
     *
     * @throws ObjectNotFoundException if no object with this id has been written
     */
    GitObject read(ObjectId id);

    /** Returns whether an object with the given id is present in this store. */
    boolean has(ObjectId id);
}
