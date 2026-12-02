package com.coolstuff.minigit.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Git object framing: {@code "<type> <length>\0<content>"}. The SHA-1 of these exact bytes is the object id.
 */
public final class ObjectFraming {

    private ObjectFraming() {
    }

    /** A parsed object: its type and raw content bytes. */
    public record Framed(ObjectType type, byte[] content) {
    }

    public static byte[] frame(ObjectType type, byte[] content) {
        byte[] header = (type.label() + " " + content.length + "\0").getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream out = new ByteArrayOutputStream(header.length + content.length);
        out.write(header, 0, header.length);
        out.write(content, 0, content.length);
        return out.toByteArray();
    }

    /** The object id of the given content: SHA-1 of its framed bytes (what every store must agree on). */
    public static ObjectId idOf(ObjectType type, byte[] content) {
        try {
            return ObjectId.of(java.security.MessageDigest.getInstance("SHA-1").digest(frame(type, content)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 algorithm not available", e);
        }
    }

    public static Framed parse(byte[] framed) {
        int space = indexOf(framed, (byte) ' ', 0);
        if (space < 0) {
            throw new IllegalArgumentException("Malformed object: no space after type label");
        }
        int nul = indexOf(framed, (byte) 0, space + 1);
        if (nul < 0) {
            throw new IllegalArgumentException("Malformed object: no NUL after header");
        }
        String label = new String(framed, 0, space, StandardCharsets.US_ASCII);
        ObjectType type = Arrays.stream(ObjectType.values())
                .filter(t -> t.label().equals(label))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown object type: " + label));

        String lengthText = new String(framed, space + 1, nul - space - 1, StandardCharsets.US_ASCII);
        int declaredLength;
        try {
            declaredLength = Integer.parseInt(lengthText);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Malformed object length: " + lengthText, e);
        }
        byte[] content = Arrays.copyOfRange(framed, nul + 1, framed.length);
        if (declaredLength != content.length) {
            throw new IllegalArgumentException("Object length mismatch: header says "
                    + declaredLength + ", content is " + content.length);
        }
        return new Framed(type, content);
    }

    private static int indexOf(byte[] data, byte target, int from) {
        for (int i = from; i < data.length; i++) {
            if (data[i] == target) {
                return i;
            }
        }
        return -1;
    }
}
