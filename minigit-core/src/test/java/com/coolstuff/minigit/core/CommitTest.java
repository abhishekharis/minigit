package com.coolstuff.minigit.core;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommitTest {

    private final ObjectId treeId = ObjectId.fromHex("4b825dc642cb6eb9a060e54bf8d69288fbee4904");
    private final ObjectId parentId = ObjectId.fromHex("3b18e512dba79e4c8300dd08aeb37f8e728b8dad");

    @Test
    void serializeWithNoParentOmitsParentLine() {
        Commit commit = new Commit(treeId, Optional.empty(), "Ada <ada@example.com>", "Initial commit");
        String text = new String(commit.serialize(), UTF_8);
        assertFalse(text.contains("parent"));
        assertTrue(text.startsWith("tree " + treeId.toHex() + "\n"));
    }

    @Test
    void serializeThenParseRoundTripsWithParent() {
        Commit original = new Commit(treeId, Optional.of(parentId), "Ada <ada@example.com>", "Second commit");
        Commit parsed = Commit.parse(original.serialize());
        assertEquals(original, parsed);
    }

    @Test
    void serializeMatchesPinnedTextFormat() {
        Commit commit = new Commit(treeId, Optional.of(parentId), "Ada <ada@example.com>", "msg");
        String expected = "tree " + treeId.toHex() + "\nparent " + parentId.toHex()
                + "\nauthor Ada <ada@example.com>\n\nmsg";
        assertEquals(expected, new String(commit.serialize(), UTF_8));
    }

    @Test
    void multiLineMessageWithBlankLinesAndTrailingNewlineRoundTrips() {
        String message = "subject\n\nbody line 1\n\nbody line 2\n";
        Commit original = new Commit(treeId, Optional.empty(), "Ada <ada@example.com>", message);
        assertEquals(original, Commit.parse(original.serialize()));
    }

    @Test
    void unicodeMessageAndAuthorRoundTrip() {
        Commit original = new Commit(treeId, Optional.empty(), "Zoë <zoe@example.com>", "café ☃");
        assertEquals(original, Commit.parse(original.serialize()));
    }

    @Test
    void emptyMessageRoundTrips() {
        Commit original = new Commit(treeId, Optional.empty(), "Ada <ada@example.com>", "");
        assertEquals(original, Commit.parse(original.serialize()));
    }

    @Test
    void parseRejectsMissingTree() {
        byte[] bad = "author Ada\n\nmsg".getBytes(UTF_8);
        assertThrows(IllegalArgumentException.class, () -> Commit.parse(bad));
    }

    @Test
    void parseRejectsMultipleParents() {
        String text = "tree " + treeId.toHex() + "\nparent " + parentId.toHex()
                + "\nparent " + parentId.toHex() + "\nauthor Ada\n\nmsg";
        assertThrows(IllegalArgumentException.class, () -> Commit.parse(text.getBytes(UTF_8)));
    }

    @Test
    void authorWithNewlineIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Commit(treeId, Optional.empty(), "Ada\nEvil", "m"));
    }
}
