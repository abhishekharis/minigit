package com.coolstuff.minigit.core;

import org.junit.jupiter.api.Test;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class ZlibTest {

    @Test
    void deflateThenInflateReturnsOriginalBytes() {
        byte[] original = "some content to compress".getBytes(UTF_8);
        assertArrayEquals(original, Zlib.inflate(Zlib.deflate(original)));
    }
}
