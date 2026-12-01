package com.coolstuff.minigit.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ObjectIdTest {

    @Test
    void roundTripsThroughHex() {
        byte[] raw = new byte[20];
        raw[0] = (byte) 0xAB;
        ObjectId id = ObjectId.of(raw);
        ObjectId parsed = ObjectId.fromHex(id.toHex());
        assertEquals(id, parsed);
        assertEquals(40, id.toHex().length());
    }

    @Test
    void rejectsWrongLength() {
        assertThrows(IllegalArgumentException.class, () -> ObjectId.of(new byte[19]));
    }
}
