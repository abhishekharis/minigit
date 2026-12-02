package com.coolstuff.minigit.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Reads and writes {@code HEAD} and branch refs as plain text files under the repository directory.
 * {@code HEAD} holds either {@code "ref: refs/heads/<branch>"} or (detached) a commit hex id; a branch
 * ref file holds a commit hex id.
 */
final class Refs {

    static final String DEFAULT_HEAD = "ref: refs/heads/main";
    private static final String SYMBOLIC_PREFIX = "ref: ";

    private final Path repoDir;

    Refs(Path repoDir) {
        this.repoDir = repoDir;
    }

    void writeInitialHead() {
        writeAtomically(repoDir.resolve("HEAD"), DEFAULT_HEAD + "\n");
    }

    /** The commit HEAD currently resolves to, or empty if the branch has no commits yet. */
    Optional<ObjectId> resolveHead() {
        String head = read(repoDir.resolve("HEAD"))
                .orElseThrow(() -> new IllegalStateException("Repository is corrupt: HEAD is missing"));
        if (head.startsWith(SYMBOLIC_PREFIX)) {
            return read(repoDir.resolve(head.substring(SYMBOLIC_PREFIX.length()))).map(ObjectId::fromHex);
        }
        return Optional.of(ObjectId.fromHex(head));
    }

    /** Moves the branch HEAD points to (or HEAD itself, if detached) to the given commit. */
    void updateHead(ObjectId commitId) {
        Path headFile = repoDir.resolve("HEAD");
        String head = read(headFile)
                .orElseThrow(() -> new IllegalStateException("Repository is corrupt: HEAD is missing"));
        Path target = head.startsWith(SYMBOLIC_PREFIX)
                ? repoDir.resolve(head.substring(SYMBOLIC_PREFIX.length()))
                : headFile;
        writeAtomically(target, commitId.toHex() + "\n");
    }

    private static Optional<String> read(Path file) {
        try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8).trim());
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read " + file, e);
        }
    }

    private static void writeAtomically(Path file, String text) {
        Path temp = null;
        try {
            Files.createDirectories(file.getParent());
            temp = Files.createTempFile(file.getParent(), "tmp_ref_", null);
            Files.writeString(temp, text, StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write " + file, e);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // best-effort cleanup
                }
            }
        }
    }
}
