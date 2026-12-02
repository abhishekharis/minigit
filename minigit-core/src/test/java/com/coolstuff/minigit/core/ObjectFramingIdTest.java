package com.coolstuff.minigit.core;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ObjectFramingIdTest {

    @Test
    void idOfMatchesRealGitBlobHash() {
        assertEquals("3b18e512dba79e4c8300dd08aeb37f8e728b8dad",
                ObjectFraming.idOf(ObjectType.BLOB, "hello world\n".getBytes(UTF_8)).toHex());
    }
}
