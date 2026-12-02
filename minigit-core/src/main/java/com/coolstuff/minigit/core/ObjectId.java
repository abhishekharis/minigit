package com.coolstuff.minigit.core;

import java.util.Arrays;

/**
 * Immutable value type holding a raw 20-byte SHA-1 digest.
 */
public final class ObjectId {

    private static final int RAW_LENGTH = 20;
    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();

    private final byte[] raw;

    private ObjectId(byte[] raw) {
        this.raw = raw;
    }

    public static ObjectId of(byte[] sha1Bytes) {
        if (sha1Bytes == null || sha1Bytes.length != RAW_LENGTH) {
            throw new IllegalArgumentException("ObjectId requires exactly " + RAW_LENGTH + " bytes");
        }
        return new ObjectId(sha1Bytes.clone());
    }

    public static ObjectId fromHex(String hex) {
        if (hex == null || hex.length() != RAW_LENGTH * 2) {
            throw new IllegalArgumentException("ObjectId hex must be " + RAW_LENGTH * 2 + " characters");
        }
        byte[] bytes = new byte[RAW_LENGTH];
        for (int i = 0; i < RAW_LENGTH; i++) {
            int high = Character.digit(hex.charAt(2 * i), 16);
            int low = Character.digit(hex.charAt(2 * i + 1), 16);
            if (high < 0 || low < 0) {
                throw new IllegalArgumentException("Invalid hex character in ObjectId: " + hex);
            }
            bytes[i] = (byte) ((high << 4) | low);
        }
        return new ObjectId(bytes);
    }

    /** Returns a copy of the raw 20 digest bytes. */
    public byte[] toBytes() {
        return raw.clone();
    }

    public String toHex() {
        char[] out = new char[RAW_LENGTH * 2];
        for (int i = 0; i < RAW_LENGTH; i++) {
            int b = raw[i] & 0xFF;
            out[2 * i] = HEX_DIGITS[b >>> 4];
            out[2 * i + 1] = HEX_DIGITS[b & 0x0F];
        }
        return new String(out);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ObjectId other)) {
            return false;
        }
        return Arrays.equals(raw, other.raw);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(raw);
    }
}
