package com.coolstuff.minigit.core;

import java.util.Arrays;

/**
 * An in-memory Git object: its type and raw (unframed) content bytes.
 */
public record GitObject(ObjectType type, byte[] content) {

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof GitObject other)) {
            return false;
        }
        return type == other.type && Arrays.equals(content, other.content);
    }

    @Override
    public int hashCode() {
        return 31 * type.hashCode() + Arrays.hashCode(content);
    }

    @Override
    public String toString() {
        return "GitObject[type=" + type + ", content=" + content.length + " bytes]";
    }
}
