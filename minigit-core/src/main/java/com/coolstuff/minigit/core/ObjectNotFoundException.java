package com.coolstuff.minigit.core;

/**
 * Thrown when an {@link ObjectStore} is asked to {@link ObjectStore#read read} an {@link ObjectId}
 * that has no corresponding stored object. Unchecked: callers that look up an object they expect to
 * exist generally cannot recover mid-expression, and callers that merely want to check existence
 * should use {@link ObjectStore#has} instead of relying on catching this.
 */
public class ObjectNotFoundException extends RuntimeException {

    public ObjectNotFoundException(ObjectId id) {
        super("Object not found: " + id.toHex());
    }
}
