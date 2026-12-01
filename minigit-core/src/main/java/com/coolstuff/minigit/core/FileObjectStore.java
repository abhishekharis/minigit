package com.coolstuff.minigit.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * {@link ObjectStore} backed by loose objects on disk, using real Git's layout:
 * {@code <repoDir>/objects/<first 2 hex chars of id>/<remaining 38 hex chars>}, each file holding
 * the zlib-deflated framed bytes ({@code "<type> <length>\0<content>"}).
 *
 * <p>Content-addressing makes writes naturally idempotent: identical content always frames to
 * identical bytes, which always hashes to the same {@link ObjectId} and therefore the same path, so
 * writing the same content twice touches the same file rather than creating a duplicate object.
 */
public final class FileObjectStore implements ObjectStore {

    private final Path objectsDir;

    public FileObjectStore(Path repoDir) {
        this.objectsDir = repoDir.resolve("objects");
    }

    @Override
    public ObjectId write(GitObject obj) {
        byte[] framed = ObjectFraming.frame(obj.type(), obj.content());
        ObjectId id = ObjectId.of(sha1(framed));
        if (!has(id)) {
            Path path = pathFor(id);
            try {
                Files.createDirectories(path.getParent());
                Files.write(path, Zlib.deflate(framed));
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to write object " + id.toHex(), e);
            }
        }
        return id;
    }

    @Override
    public GitObject read(ObjectId id) {
        Path path = pathFor(id);
        if (!Files.exists(path)) {
            throw new ObjectNotFoundException(id);
        }
        try {
            byte[] framed = Zlib.inflate(Files.readAllBytes(path));
            ObjectFraming.Framed parsed = ObjectFraming.parse(framed);
            return new GitObject(parsed.type(), parsed.content());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read object " + id.toHex(), e);
        }
    }

    @Override
    public boolean has(ObjectId id) {
        return Files.exists(pathFor(id));
    }

    private Path pathFor(ObjectId id) {
        String hex = id.toHex();
        return objectsDir.resolve(hex.substring(0, 2)).resolve(hex.substring(2));
    }

    private static byte[] sha1(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-1").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 algorithm not available", e);
        }
    }
}
