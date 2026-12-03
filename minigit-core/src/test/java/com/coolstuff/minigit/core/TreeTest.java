package com.coolstuff.minigit.core;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TreeTest {

    private final ObjectId someId1 = ObjectId.fromHex("3b18e512dba79e4c8300dd08aeb37f8e728b8dad");
    private final ObjectId someId2 = ObjectId.fromHex("0123456789abcdef0123456789abcdef01234567");
    private final ObjectId someSubtreeId = ObjectId.fromHex("4b825dc642cb6eb9a060e54bf8d69288fbee4904");

    @Test
    void entriesAreSortedByName() {
        Tree tree = new Tree(List.of(
                new TreeEntry("100644", "zeta.txt", someId1),
                new TreeEntry("100644", "alpha.txt", someId2)));
        assertEquals("alpha.txt", tree.entries().get(0).name());
    }

    @Test
    void serializeThenParseRoundTrips() {
        Tree original = new Tree(List.of(new TreeEntry("100644", "a.txt", someId1)));
        Tree parsed = Tree.parse(original.serialize());
        assertEquals(original.entries(), parsed.entries());
    }

    @Test
    void subtreeEntryUsesDirectoryMode() {
        Tree tree = new Tree(List.of(new TreeEntry("040000", "src", someSubtreeId)));
        assertEquals("040000", tree.entries().get(0).mode());
    }

    @Test
    void directoryIsSortedAsIfNameHadTrailingSlash() {
        // Canonical order: "a-b" < "a.txt" < "a/" (since '-' < '.' < '/'), and "a0" > "a/".
        Tree tree = new Tree(List.of(
                new TreeEntry("100644", "a0", someId1),
                new TreeEntry("040000", "a", someSubtreeId),
                new TreeEntry("100644", "a.txt", someId1),
                new TreeEntry("100644", "a-b", someId1)));
        List<String> names = tree.entries().stream().map(TreeEntry::name).collect(Collectors.toList());
        assertEquals(List.of("a-b", "a.txt", "a", "a0"), names);
    }

    @Test
    void directoryModeIsWrittenWithoutLeadingZeroOnTheWireAndParsedBack() {
        Tree tree = new Tree(List.of(new TreeEntry("040000", "src", someSubtreeId)));
        byte[] wire = tree.serialize();
        String head = new String(wire, 0, 10, StandardCharsets.US_ASCII);
        assertEquals("40000 src\0", head);
        assertEquals("040000", Tree.parse(wire).entries().get(0).mode());
    }

    @Test
    void serializeWritesRawIdBytes() {
        Tree tree = new Tree(List.of(new TreeEntry("100644", "a", someId1)));
        byte[] wire = tree.serialize();
        assertEquals("100644 a\0".length() + 20, wire.length);
        byte[] tail = java.util.Arrays.copyOfRange(wire, wire.length - 20, wire.length);
        assertArrayEquals(someId1.toBytes(), tail);
    }

    @Test
    void emptyTreeHashesToWellKnownEmptyTreeId(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) {
        FileObjectStore store = new FileObjectStore(tempDir);
        ObjectId id = store.write(new GitObject(ObjectType.TREE, new Tree(List.of()).serialize()));
        assertEquals("4b825dc642cb6eb9a060e54bf8d69288fbee4904", id.toHex());
    }

    @Test
    void parseRejectsTruncatedContent() {
        byte[] wire = new Tree(List.of(new TreeEntry("100644", "a", someId1))).serialize();
        byte[] truncated = java.util.Arrays.copyOf(wire, wire.length - 1);
        assertThrows(IllegalArgumentException.class, () -> Tree.parse(truncated));
    }

    @Test
    void entryNameWithSlashIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new TreeEntry("100644", "src/Main.java", someId1));
    }

    @Test
    void entryNamesWithCarriageReturnAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new TreeEntry("100644", "a\rb", ObjectId.fromHex("0".repeat(40))));
    }
}
