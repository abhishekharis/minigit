package com.coolstuff.minigit.core;

/**
 * Git object types, with the lower-case labels used in object headers.
 */
public enum ObjectType {
    BLOB("blob"),
    TREE("tree"),
    COMMIT("commit");

    private final String label;

    ObjectType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
