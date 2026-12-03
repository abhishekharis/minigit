package com.coolstuff.minigit.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryTest {

    private static final String AUTHOR = "Ada <ada@example.com>";

    @TempDir
    Path tempDir;

    private void write(String relative, String content) throws IOException {
        Path p = tempDir.resolve(relative);
        Files.createDirectories(p.getParent());
        Files.writeString(p, content);
    }

    private long countObjectFiles() throws IOException {
        try (Stream<Path> s = Files.walk(tempDir.resolve(".minigit/objects"))) {
            return s.filter(Files::isRegularFile).count();
        }
    }

    @Test
    void initTwiceThrows() throws IOException {
        Repository.init(tempDir);
        assertThrows(RepositoryAlreadyExistsException.class, () -> Repository.init(tempDir));
    }

    @Test
    void initCreatesLayoutWithHeadPointingAtMain() throws IOException {
        Repository.init(tempDir);
        assertTrue(Files.isDirectory(tempDir.resolve(".minigit/objects")));
        assertTrue(Files.isDirectory(tempDir.resolve(".minigit/refs/heads")));
        assertEquals("ref: refs/heads/main", Files.readString(tempDir.resolve(".minigit/HEAD")).trim());
        assertFalse(Files.exists(tempDir.resolve(".minigit/refs/heads/main")));
    }

    @Test
    void initOnExistingRepoDoesNotTouchHeadOrMainRef() throws IOException {
        Repository repo = Repository.init(tempDir);
        write("a.txt", "v1");
        repo.add(tempDir.resolve("a.txt"));
        repo.commit("first", AUTHOR);
        String headBefore = Files.readString(tempDir.resolve(".minigit/HEAD"));
        String mainBefore = Files.readString(tempDir.resolve(".minigit/refs/heads/main"));

        assertThrows(RepositoryAlreadyExistsException.class, () -> Repository.init(tempDir));

        assertEquals(headBefore, Files.readString(tempDir.resolve(".minigit/HEAD")));
        assertEquals(mainBefore, Files.readString(tempDir.resolve(".minigit/refs/heads/main")));
        assertEquals(1, Repository.open(tempDir).log().size());
    }

    @Test
    void commitWithEmptyIndexThrows() throws IOException {
        Repository repo = Repository.init(tempDir);
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> repo.commit("empty", AUTHOR));
        assertTrue(e.getMessage().contains("nothing to commit"), e.getMessage());
        assertFalse(Files.exists(tempDir.resolve(".minigit/refs/heads/main")));
    }

    @Test
    void commitWithNestedPathProducesNestedTree() throws IOException {
        Repository repo = Repository.init(tempDir);
        Files.createDirectories(tempDir.resolve("src"));
        Files.writeString(tempDir.resolve("src/Main.java"), "class Main {}");
        repo.add(tempDir.resolve("src/Main.java"));
        ObjectId commitId = repo.commit("add Main", AUTHOR);
        Commit commit = repo.readCommit(commitId);
        Tree rootTree = repo.readTree(commit.tree());
        TreeEntry srcEntry = rootTree.entries().stream()
                .filter(e -> e.name().equals("src")).findFirst().orElseThrow();
        assertEquals("040000", srcEntry.mode());
        Tree srcTree = repo.readTree(srcEntry.id());
        assertEquals("Main.java", srcTree.entries().get(0).name());
    }

    @Test
    void deeplyNestedAndMixedPathsBuildNestedTreesWithoutSlashesInNames() throws IOException {
        Repository repo = Repository.init(tempDir);
        write("top.txt", "t");
        write("a/b/c.txt", "c");
        write("a/b/d.txt", "d");
        write("a/e.txt", "e");
        for (String p : List.of("top.txt", "a/b/c.txt", "a/b/d.txt", "a/e.txt")) {
            repo.add(tempDir.resolve(p));
        }
        Commit commit = repo.readCommit(repo.commit("nested", AUTHOR));
        Tree root = repo.readTree(commit.tree());
        assertEquals(List.of("a", "top.txt"), names(root));
        Tree a = repo.readTree(root.entries().get(0).id());
        assertEquals(List.of("b", "e.txt"), names(a));
        assertEquals("040000", a.entries().get(0).mode());
        Tree b = repo.readTree(a.entries().get(0).id());
        assertEquals(List.of("c.txt", "d.txt"), names(b));
        assertEquals("100644", b.entries().get(0).mode());
    }

    @Test
    void rootTreeHashMatchesRealGitForNestedMixedOrderingExample() throws IOException {
        // Expected value produced by `git add -A && git write-tree` on the same five files.
        Repository repo = Repository.init(tempDir);
        write("a.txt", "A\n");
        write("a/b.txt", "B\n");
        write("a-b", "X\n");
        write("a0", "Z\n");
        write("src/deep/M.java", "M\n");
        for (String p : List.of("a.txt", "a/b.txt", "a-b", "a0", "src/deep/M.java")) {
            repo.add(tempDir.resolve(p));
        }
        Commit commit = repo.readCommit(repo.commit("x", AUTHOR));
        assertEquals("4024216e3be250a77b5a8e0faf75320e8b031d39", commit.tree().toHex());
    }

    private static List<String> names(Tree t) {
        return t.entries().stream().map(TreeEntry::name).collect(Collectors.toList());
    }

    @Test
    void logReturnsCommitsNewestFirst() throws IOException {
        Repository repo = Repository.init(tempDir);
        Files.writeString(tempDir.resolve("a.txt"), "v1");
        repo.add(tempDir.resolve("a.txt"));
        repo.commit("first", AUTHOR);
        Files.writeString(tempDir.resolve("a.txt"), "v2");
        repo.add(tempDir.resolve("a.txt"));
        repo.commit("second", AUTHOR);
        List<Commit> log = repo.log();
        assertEquals(2, log.size());
        assertEquals("second", log.get(0).message());
        assertEquals("first", log.get(1).message());
        assertTrue(log.get(1).parent().isEmpty());
    }

    @Test
    void logOnFreshRepoIsEmpty() throws IOException {
        assertTrue(Repository.init(tempDir).log().isEmpty());
    }

    @Test
    void secondCommitRecordsFirstAsParent() throws IOException {
        Repository repo = Repository.init(tempDir);
        write("a.txt", "v1");
        repo.add(tempDir.resolve("a.txt"));
        ObjectId first = repo.commit("first", AUTHOR);
        write("a.txt", "v2");
        repo.add(tempDir.resolve("a.txt"));
        ObjectId second = repo.commit("second", AUTHOR);
        assertEquals(first, repo.readCommit(second).parent().orElseThrow());
        assertEquals(second.toHex(),
                Files.readString(tempDir.resolve(".minigit/refs/heads/main")).trim());
    }

    @Test
    void identicalContentIsDeduplicated() throws IOException {
        Repository repo = Repository.init(tempDir);
        write("one.txt", "same bytes");
        write("dir/two.txt", "same bytes");
        ObjectId id1 = repo.add(tempDir.resolve("one.txt"));
        long afterFirst = countObjectFiles();
        ObjectId id2 = repo.add(tempDir.resolve("dir/two.txt"));
        assertEquals(id1, id2);
        assertEquals(afterFirst, countObjectFiles());
        // Re-adding the same file is also a no-op for the object store.
        repo.add(tempDir.resolve("one.txt"));
        assertEquals(afterFirst, countObjectFiles());
    }

    @Test
    void addReturnsRealGitBlobHash() throws IOException {
        Repository repo = Repository.init(tempDir);
        write("hello.txt", "hello world\n");
        assertEquals("3b18e512dba79e4c8300dd08aeb37f8e728b8dad",
                repo.add(tempDir.resolve("hello.txt")).toHex());
    }

    @Test
    void addAndCommitWorkAcrossSeparateRepositoryInstances() throws IOException {
        Repository.init(tempDir);
        write("src/Main.java", "class Main {}");
        Repository.open(tempDir).add(tempDir.resolve("src/Main.java"));

        Repository fresh = Repository.open(tempDir);
        ObjectId commitId = fresh.commit("via fresh instance", AUTHOR);

        Repository another = Repository.open(tempDir);
        assertEquals(1, another.log().size());
        Tree root = another.readTree(another.readCommit(commitId).tree());
        assertEquals("src", root.entries().get(0).name());
    }

    @Test
    void indexIsKeptAfterCommit() throws IOException {
        Repository repo = Repository.init(tempDir);
        write("a.txt", "v1");
        repo.add(tempDir.resolve("a.txt"));
        ObjectId first = repo.commit("first", AUTHOR);
        // Index still staged, so a second commit succeeds and has an identical tree.
        ObjectId second = repo.commit("again", AUTHOR);
        assertEquals(repo.readCommit(first).tree(), repo.readCommit(second).tree());
    }

    @Test
    void openOnMissingRepositoryThrowsClearException() {
        RepositoryNotFoundException e = assertThrows(RepositoryNotFoundException.class,
                () -> Repository.open(tempDir));
        assertTrue(e.getMessage().contains(".minigit"), e.getMessage());
    }

    @Test
    void addRejectsFilesOutsideTheRepositoryAndInternals() throws IOException {
        Path repoDir = Files.createDirectories(tempDir.resolve("repo"));
        Repository repo = Repository.init(repoDir);
        Path outside = tempDir.resolve("outside.txt");
        Files.writeString(outside, "x");
        assertThrows(IllegalArgumentException.class, () -> repo.add(outside));
        assertThrows(IllegalArgumentException.class, () -> repo.add(repoDir.resolve(".minigit/HEAD")));
        assertThrows(IllegalArgumentException.class, () -> repo.add(repoDir.resolve("missing.txt")));
        assertThrows(IllegalArgumentException.class, () -> repo.add(repoDir));
    }

    @Test
    void readTreeOnNonTreeObjectFails() throws IOException {
        Repository repo = Repository.init(tempDir);
        write("a.txt", "x");
        ObjectId blob = repo.add(tempDir.resolve("a.txt"));
        assertThrows(IllegalArgumentException.class, () -> repo.readTree(blob));
        assertThrows(IllegalArgumentException.class, () -> repo.readCommit(blob));
    }

    @Test
    void addRejectsRepositoryInternalsCaseInsensitively() throws IOException {
        Repository repo = Repository.init(tempDir);
        assertThrows(IllegalArgumentException.class, () -> repo.add(Path.of(".MINIGIT/HEAD")));
        assertThrows(IllegalArgumentException.class, () -> repo.add(Path.of(".MiniGit/HEAD")));
    }

    @Test
    void initWhenMinigitIsAFileReportsDifferentErrorThanAlreadyExists() throws IOException {
        Files.writeString(tempDir.resolve(".minigit"), "not a dir");
        RuntimeException e = assertThrows(IllegalStateException.class, () -> Repository.init(tempDir));
        assertFalse(e instanceof RepositoryAlreadyExistsException);
        assertTrue(e.getMessage().contains("not a directory"), e.getMessage());
    }
}
