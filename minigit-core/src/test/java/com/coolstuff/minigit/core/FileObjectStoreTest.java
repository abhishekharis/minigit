package com.coolstuff.minigit.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileObjectStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void hashOfKnownBlobMatchesRealGit() {
        FileObjectStore store = new FileObjectStore(tempDir);
        ObjectId id = store.write(new GitObject(ObjectType.BLOB, "hello world\n".getBytes(UTF_8)));
        // Known value: `git hash-object` on the literal bytes "hello world\n"
        assertEquals("3b18e512dba79e4c8300dd08aeb37f8e728b8dad", id.toHex());
    }

    @Test
    void writeThenReadRoundTrips() {
        FileObjectStore store = new FileObjectStore(tempDir);
        GitObject original = new GitObject(ObjectType.BLOB, "round trip".getBytes(UTF_8));
        ObjectId id = store.write(original);
        GitObject read = store.read(id);
        assertEquals(ObjectType.BLOB, read.type());
        assertArrayEquals(original.content(), read.content());
    }

    @Test
    void writingIdenticalContentTwiceIsIdempotent() {
        FileObjectStore store = new FileObjectStore(tempDir);
        ObjectId first = store.write(new GitObject(ObjectType.BLOB, "same".getBytes(UTF_8)));
        ObjectId second = store.write(new GitObject(ObjectType.BLOB, "same".getBytes(UTF_8)));
        assertEquals(first, second);
    }

    @Test
    void readingMissingObjectThrowsObjectNotFoundException() {
        FileObjectStore store = new FileObjectStore(tempDir);
        ObjectId missing = ObjectId.fromHex("0".repeat(40));
        assertThrows(ObjectNotFoundException.class, () -> store.read(missing));
    }
}
