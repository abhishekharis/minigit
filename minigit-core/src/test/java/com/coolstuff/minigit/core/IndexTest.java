package com.coolstuff.minigit.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndexTest {

    @TempDir
    Path tempDir;

    private final ObjectId blobId = ObjectId.fromHex("3b18e512dba79e4c8300dd08aeb37f8e728b8dad");
    private final ObjectId otherId = ObjectId.fromHex("0123456789abcdef0123456789abcdef01234567");

    @Test
    void stageThenEntriesContainsThePath() {
        Index index = new Index();
        index.stage("src/Main.java", blobId);
        assertEquals(blobId, index.entries().get("src/Main.java"));
    }

    @Test
    void saveThenLoadRoundTrips() throws IOException {
        Path indexFile = tempDir.resolve("index");
        Index index = new Index();
        index.stage("a.txt", blobId);
        index.save(indexFile);
        Index loaded = Index.load(indexFile);
        assertEquals(index.entries(), loaded.entries());
    }

    @Test
    void entriesAreSortedByPath() {
        Index index = new Index();
        index.stage("z.txt", blobId);
        index.stage("a/b.txt", blobId);
        index.stage("m.txt", blobId);
        assertEquals(List.of("a/b.txt", "m.txt", "z.txt"), List.copyOf(index.entries().keySet()));
    }

    @Test
    void restagingSamePathReplacesBlob() {
        Index index = new Index();
        index.stage("a.txt", blobId);
        index.stage("a.txt", otherId);
        assertEquals(1, index.entries().size());
        assertEquals(otherId, index.entries().get("a.txt"));
    }

    @Test
    void pathsWithSpacesRoundTrip() throws IOException {
        Path indexFile = tempDir.resolve("index");
        Index index = new Index();
        index.stage("my dir/my file.txt", blobId);
        index.save(indexFile);
        assertEquals(blobId, Index.load(indexFile).entries().get("my dir/my file.txt"));
    }

    @Test
    void emptyIndexRoundTrips() throws IOException {
        Path indexFile = tempDir.resolve("index");
        new Index().save(indexFile);
        assertTrue(Index.load(indexFile).entries().isEmpty());
    }

    @Test
    void entriesViewIsReadOnly() {
        Index index = new Index();
        index.stage("a.txt", blobId);
        assertThrows(UnsupportedOperationException.class, () -> index.entries().put("b.txt", blobId));
    }

    @Test
    void invalidPathsAreRejected() {
        Index index = new Index();
        for (String bad : List.of("", "/abs.txt", "a//b", "a/../b", "./a", "a/", "a\nb", "a\rb")) {
            assertThrows(IllegalArgumentException.class, () -> index.stage(bad, blobId), "path: " + bad);
        }
    }

    @Test
    void stagingFileOverDirectoryReplacesConflictingEntries() {
        Index index = new Index();
        index.stage("a/b.txt", blobId);
        index.stage("a", otherId);
        assertEquals(List.of("a"), List.copyOf(index.entries().keySet()));
        index.stage("a/c.txt", blobId);
        assertEquals(List.of("a/c.txt"), List.copyOf(index.entries().keySet()));
    }

    @Test
    void loadMissingFileThrows() {
        assertThrows(NoSuchFileException.class, () -> Index.load(tempDir.resolve("nope")));
    }

    @Test
    void loadRejectsMalformedLine() throws IOException {
        Path indexFile = tempDir.resolve("index");
        Files.writeString(indexFile, "garbage\n");
        assertThrows(IllegalArgumentException.class, () -> Index.load(indexFile));
    }
}
