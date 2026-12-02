package com.coolstuff.minigit.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * A tree object: a list of entries sorted in canonical order. Names are compared as unsigned UTF-8
 * bytes, with a directory compared as if its name had a trailing '/'.
 *
 * <p>Wire format per entry: {@code "<mode> <name>\0<20 raw id bytes>"}. In memory a subtree's mode is
 * {@code "040000"}; on the wire it is written as {@code "40000"} (no leading zero), as real tools do.
 */
public final class Tree {

    private static final String WIRE_DIRECTORY_MODE = "40000";
    private static final int ID_LENGTH = 20;

    private static final Comparator<TreeEntry> CANONICAL_ORDER =
            Comparator.comparing(Tree::sortKey, Arrays::compareUnsigned);

    private final List<TreeEntry> entries;

    public Tree(List<TreeEntry> entries) {
        List<TreeEntry> sorted = new ArrayList<>(entries);
        sorted.sort(CANONICAL_ORDER);
        this.entries = List.copyOf(sorted);
    }

    public List<TreeEntry> entries() {
        return entries;
    }

    private static byte[] sortKey(TreeEntry e) {
        return (e.isDirectory() ? e.name() + "/" : e.name()).getBytes(StandardCharsets.UTF_8);
    }

    public byte[] serialize() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (TreeEntry e : entries) {
            String wireMode = e.isDirectory() ? WIRE_DIRECTORY_MODE : e.mode();
            byte[] head = (wireMode + " " + e.name()).getBytes(StandardCharsets.UTF_8);
            out.write(head, 0, head.length);
            out.write(0);
            byte[] raw = e.id().toBytes();
            out.write(raw, 0, raw.length);
        }
        return out.toByteArray();
    }

    public static Tree parse(byte[] content) {
        List<TreeEntry> parsed = new ArrayList<>();
        int pos = 0;
        while (pos < content.length) {
            int space = indexOf(content, (byte) ' ', pos);
            int nul = space < 0 ? -1 : indexOf(content, (byte) 0, space + 1);
            if (space < 0 || nul < 0 || nul + 1 + ID_LENGTH > content.length) {
                throw new IllegalArgumentException("Malformed tree object at offset " + pos);
            }
            String mode = new String(content, pos, space - pos, StandardCharsets.US_ASCII);
            if (mode.equals(WIRE_DIRECTORY_MODE)) {
                mode = TreeEntry.DIRECTORY_MODE;
            }
            String name = new String(content, space + 1, nul - space - 1, StandardCharsets.UTF_8);
            ObjectId id = ObjectId.of(Arrays.copyOfRange(content, nul + 1, nul + 1 + ID_LENGTH));
            parsed.add(new TreeEntry(mode, name, id));
            pos = nul + 1 + ID_LENGTH;
        }
        return new Tree(parsed);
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
