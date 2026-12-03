package com.coolstuff.minigit.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * The staging area: a sorted map of repo-relative, '/'-separated file paths to blob ids. Nested paths
 * such as {@code "src/Main.java"} are supported. Persisted as one {@code "<hex> <path>"} line per entry.
 */
public final class Index {

    private final TreeMap<String, ObjectId> entries = new TreeMap<>();

    public void stage(String path, ObjectId blobId) {
        validate(path);
        Objects.requireNonNull(blobId, "blobId");
        // Like real Git, a file replaces a directory of the same name and vice versa.
        entries.keySet().removeIf(existing -> existing.startsWith(path + "/") || path.startsWith(existing + "/"));
        entries.put(path, blobId);
    }

    /** Read-only view of path to blob id, sorted by path. */
    public Map<String, ObjectId> entries() {
        return Collections.unmodifiableMap(entries);
    }

    public void save(Path indexFile) throws IOException {
        StringBuilder sb = new StringBuilder();
        entries.forEach((path, id) -> sb.append(id.toHex()).append(' ').append(path).append('\n'));
        Path parent = indexFile.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(indexFile, sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static Index load(Path indexFile) throws IOException {
        Index index = new Index();
        for (String line : Files.readAllLines(indexFile, StandardCharsets.UTF_8)) {
            if (line.isEmpty()) {
                continue;
            }
            int space = line.indexOf(' ');
            if (space != 40) {
                throw new IllegalArgumentException("Malformed index line: " + line);
            }
            index.stage(line.substring(space + 1), ObjectId.fromHex(line.substring(0, space)));
        }
        return index;
    }

    private static void validate(String path) {
        Objects.requireNonNull(path, "path");
        if (path.isEmpty() || path.indexOf('\n') >= 0 || path.indexOf('\r') >= 0 || path.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Invalid index path: '" + path + "'");
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("Invalid index path: '" + path + "'");
            }
        }
    }
}
