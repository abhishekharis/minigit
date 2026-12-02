package com.coolstuff.minigit.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CliIntegrationTest {

    private static final String HELLO_HASH = "3b18e512dba79e4c8300dd08aeb37f8e728b8dad";

    @TempDir
    Path tempDir;

    private interface Action {
        void run() throws Exception;
    }

    private static byte[] capture(Action action) throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        try {
            action.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toByteArray();
    }

    private String runAndCaptureStdout(Action action) throws Exception {
        return new String(capture(action), StandardCharsets.UTF_8);
    }

    @Test
    void initAddCommitLogEndToEnd() throws Exception {
        Main.run(new String[]{"init"}, tempDir);
        Files.writeString(tempDir.resolve("a.txt"), "hello");
        Main.run(new String[]{"add", "a.txt"}, tempDir);
        Main.run(new String[]{"commit", "-m", "first commit"}, tempDir);
        String output = runAndCaptureStdout(() -> Main.run(new String[]{"log"}, tempDir));
        assertTrue(output.contains("first commit"));
    }

    @Test
    void hashObjectThenCatFileBlobMatchesRealGit() throws Exception {
        Main.run(new String[]{"init"}, tempDir);
        Files.writeString(tempDir.resolve("h.txt"), "hello world\n");

        String hash = runAndCaptureStdout(() -> Main.run(new String[]{"hash-object", "h.txt"}, tempDir)).trim();
        assertEquals(HELLO_HASH, hash);

        byte[] content = capture(() -> Main.run(new String[]{"cat-file", "-p", HELLO_HASH}, tempDir));
        assertArrayEquals("hello world\n".getBytes(StandardCharsets.UTF_8), content);
    }

    @Test
    void catFilePrintsTreeAndCommit() throws Exception {
        Main.run(new String[]{"init"}, tempDir);
        Files.writeString(tempDir.resolve("h.txt"), "hello world\n");
        Main.run(new String[]{"add", "h.txt"}, tempDir);
        Main.run(new String[]{"commit", "-m", "msg"}, tempDir);

        String log = runAndCaptureStdout(() -> Main.run(new String[]{"log"}, tempDir));
        String commitHash = log.lines().filter(l -> l.startsWith("commit ")).findFirst().orElseThrow()
                .substring("commit ".length()).trim();

        String commitText = runAndCaptureStdout(() -> Main.run(new String[]{"cat-file", "-p", commitHash}, tempDir));
        assertTrue(commitText.startsWith("tree "));
        assertTrue(commitText.contains("msg"));

        String treeHash = commitText.lines().findFirst().orElseThrow().substring(5).trim();
        String treeText = runAndCaptureStdout(() -> Main.run(new String[]{"cat-file", "-p", treeHash}, tempDir));
        assertEquals("100644 blob " + HELLO_HASH + "\th.txt\n", treeText);
    }

    @Test
    void initOnExistingRepoFailsClearly() throws Exception {
        Main.run(new String[]{"init"}, tempDir);
        CliException e = assertThrows(CliException.class, () -> Main.run(new String[]{"init"}, tempDir));
        assertTrue(e.getMessage().contains("already exists"));
    }

    @Test
    void commandsOutsideARepoFailWithClearMessage() {
        CliException e = assertThrows(CliException.class, () -> Main.run(new String[]{"log"}, tempDir));
        assertTrue(e.getMessage().contains("Not a minigit repository"));
    }

    @Test
    void commitWithNothingStagedAndUnknownHashFailWithClearMessage() throws Exception {
        Main.run(new String[]{"init"}, tempDir);
        CliException empty = assertThrows(CliException.class,
                () -> Main.run(new String[]{"commit", "-m", "x"}, tempDir));
        assertTrue(empty.getMessage().contains("nothing to commit"));
        assertThrows(CliException.class,
                () -> Main.run(new String[]{"cat-file", "-p", "0".repeat(40)}, tempDir));
        assertThrows(CliException.class, () -> Main.run(new String[]{"cat-file", "-p", "zz"}, tempDir));
    }

    @Test
    void usageErrorsAreCliExceptions() {
        assertThrows(CliException.class, () -> Main.run(new String[]{}, tempDir));
        assertThrows(CliException.class, () -> Main.run(new String[]{"bogus"}, tempDir));
        assertThrows(CliException.class, () -> Main.run(new String[]{"add"}, tempDir));
        assertThrows(CliException.class, () -> Main.run(new String[]{"commit"}, tempDir));
        assertThrows(CliException.class, () -> Main.run(new String[]{"cat-file", "-p"}, tempDir));
        assertThrows(CliException.class, () -> Main.run(new String[]{"hash-object"}, tempDir));
    }

    @Test
    void mainPrintsUsageInsteadOfStackTrace() throws Exception {
        PrintStream originalErr = System.err;
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
        int code;
        try {
            code = Main.execute(new String[]{"bogus"}, tempDir);
        } finally {
            System.setErr(originalErr);
        }
        String text = err.toString(StandardCharsets.UTF_8);
        assertEquals(1, code);
        assertTrue(text.contains("usage"));
        assertFalse(text.contains("\tat "));
    }
}
