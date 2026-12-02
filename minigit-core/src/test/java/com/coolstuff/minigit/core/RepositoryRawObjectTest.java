package com.coolstuff.minigit.core;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RepositoryRawObjectTest {

    @TempDir
    Path dir;

    @Test
    void hashObjectStoresBlobWithoutStagingAndMatchesRealGit() throws Exception {
        Repository repo = Repository.init(dir);
        Files.writeString(dir.resolve("h.txt"), "hello world\n");

        ObjectId id = repo.hashObject(Path.of("h.txt"));

        assertEquals("3b18e512dba79e4c8300dd08aeb37f8e728b8dad", id.toHex());
        assertFalse(Files.exists(dir.resolve(".minigit").resolve("index")), "must not stage");
        assertArrayEquals("hello world\n".getBytes(UTF_8), repo.readObject(id).content());
        assertEquals(ObjectType.BLOB, repo.readObject(id).type());
    }

    @Test
    void hashObjectRejectsMissingFile() {
        Repository repo = Repository.init(dir);
        assertThrows(IllegalArgumentException.class, () -> repo.hashObject(Path.of("nope.txt")));
    }

    @Test
    void readObjectReadsTreesAndCommitsAndThrowsOnUnknown() throws Exception {
        Repository repo = Repository.init(dir);
        Files.writeString(dir.resolve("a.txt"), "x");
        repo.add(Path.of("a.txt"));
        ObjectId commitId = repo.commit("m", "A <a@b>");
        Commit c = repo.readCommit(commitId);

        assertEquals(ObjectType.COMMIT, repo.readObject(commitId).type());
        assertEquals(ObjectType.TREE, repo.readObject(c.tree()).type());
        assertThrows(ObjectNotFoundException.class, () -> repo.readObject(ObjectId.fromHex("0".repeat(40))));
    }

    @Test
    void writeObjectReturnsRealGitId() {
        Repository repo = Repository.init(dir);
        ObjectId id = repo.writeObject(new GitObject(ObjectType.BLOB, "hello world\n".getBytes(UTF_8)));
        assertEquals("3b18e512dba79e4c8300dd08aeb37f8e728b8dad", id.toHex());
    }
}
