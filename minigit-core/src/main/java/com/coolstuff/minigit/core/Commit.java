package com.coolstuff.minigit.core;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * A commit object with zero or one parent. Text format:
 * {@code "tree <hex>\n[parent <hex>\n]author <author>\n\n<message>"}; the message is everything after
 * the first blank line, preserved verbatim.
 */
public record Commit(ObjectId tree, Optional<ObjectId> parent, String author, String message) {

    public Commit {
        Objects.requireNonNull(tree, "tree");
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(author, "author");
        Objects.requireNonNull(message, "message");
        if (author.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Commit author must not contain a newline");
        }
    }

    public byte[] serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append("tree ").append(tree.toHex()).append('\n');
        parent.ifPresent(p -> sb.append("parent ").append(p.toHex()).append('\n'));
        sb.append("author ").append(author).append("\n\n").append(message);
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static Commit parse(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        int blank = text.indexOf("\n\n");
        if (blank < 0) {
            throw new IllegalArgumentException("Malformed commit: no blank line before message");
        }
        String message = text.substring(blank + 2);
        ObjectId tree = null;
        ObjectId parent = null;
        String author = null;
        for (String line : text.substring(0, blank).split("\n", -1)) {
            if (line.startsWith("tree ") && tree == null) {
                tree = ObjectId.fromHex(line.substring(5));
            } else if (line.startsWith("parent ")) {
                if (parent != null) {
                    throw new IllegalArgumentException("Malformed commit: multiple parents are not supported");
                }
                parent = ObjectId.fromHex(line.substring(7));
            } else if (line.startsWith("author ") && author == null) {
                author = line.substring(7);
            } else {
                throw new IllegalArgumentException("Malformed commit header line: " + line);
            }
        }
        if (tree == null || author == null) {
            throw new IllegalArgumentException("Malformed commit: missing tree or author");
        }
        return new Commit(tree, Optional.ofNullable(parent), author, message);
    }
}
