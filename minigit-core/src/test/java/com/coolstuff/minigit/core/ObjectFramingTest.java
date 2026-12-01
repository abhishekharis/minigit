package com.coolstuff.minigit.core;

import org.junit.jupiter.api.Test;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ObjectFramingTest {

    @Test
    void frameProducesExactGitByteLayout() {
        byte[] framed = ObjectFraming.frame(ObjectType.BLOB, "hello\n".getBytes(UTF_8));
        assertArrayEquals("blob 6\0hello\n".getBytes(UTF_8), framed);
    }

    @Test
    void parseRoundTripsFrame() {
        byte[] framed = ObjectFraming.frame(ObjectType.TREE, "abc".getBytes(UTF_8));
        ObjectFraming.Framed parsed = ObjectFraming.parse(framed);
        assertEquals(ObjectType.TREE, parsed.type());
        assertArrayEquals("abc".getBytes(UTF_8), parsed.content());
    }
}
