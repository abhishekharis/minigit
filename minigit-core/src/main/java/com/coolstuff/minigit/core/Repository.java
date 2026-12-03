package com.coolstuff.minigit.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * A minigit repository rooted at a working directory, with its data in {@code <root>/.minigit}.
 * Every command can use a fresh instance: the staging area is persisted to {@code .minigit/index}.
 */
public final class Repository {

    static final String DIR_NAME = ".minigit";

    private final Path root;
    private final Path repoDir;
    private final ObjectStore store;
    private final Refs refs;

    private Repository(Path root) {
        this.root = root;
        this.repoDir = root.resolve(DIR_NAME);
        this.store = new FileObjectStore(repoDir);
        this.refs = new Refs(repoDir);
    }

    /**
     * Creates {@code .minigit/{objects,refs/heads}} and a {@code HEAD} pointing at {@code refs/heads/main}.
     *
     * @throws RepositoryAlreadyExistsException if {@code .minigit} already exists; nothing is modified
     */
    public static Repository init(Path dir) {
        Path root = dir.toAbsolutePath().normalize();
        Path repoDir = root.resolve(DIR_NAME);
        try {
            Files.createDirectories(root);
            // createDirectory fails atomically if it exists, so an existing repo is never touched.
            Files.createDirectory(repoDir);
        } catch (FileAlreadyExistsException e) {
            if (!Files.isDirectory(repoDir)) {
                throw new IllegalStateException(repoDir + " exists but is not a directory; cannot initialise a repository here");
            }
            throw new RepositoryAlreadyExistsException(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to create " + repoDir, e);
        }
        try {
            Files.createDirectories(repoDir.resolve("objects"));
            Files.createDirectories(repoDir.resolve("refs").resolve("heads"));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to initialise " + repoDir, e);
        }
        Repository repo = new Repository(root);
        repo.refs.writeInitialHead();
        return repo;
    }

    /**
     * Opens an existing repository.
     *
     * @throws RepositoryNotFoundException if {@code dir} has no {@code .minigit} directory
     */
    public static Repository open(Path dir) {
        Path root = dir.toAbsolutePath().normalize();
        if (!Files.isDirectory(root.resolve(DIR_NAME))) {
            throw new RepositoryNotFoundException(root);
        }
        return new Repository(root);
    }

    /**
     * Stores the file's content as a blob and stages it under its path relative to the repository root.
     * A relative {@code file} is resolved against the repository root.
     */
    public ObjectId add(Path file) {
        Path resolved = root.resolve(file).normalize();
        if (!resolved.startsWith(root) || resolved.equals(root)) {
            throw new IllegalArgumentException("Path is outside the repository: " + file);
        }
        Path relative = root.relativize(resolved);
        if (relative.getName(0).toString().equalsIgnoreCase(DIR_NAME)) {
            throw new IllegalArgumentException("Cannot add repository internals: " + file);
        }
        if (!Files.isRegularFile(resolved)) {
            throw new IllegalArgumentException("Not a regular file: " + file);
        }
        List<String> segments = new ArrayList<>();
        relative.forEach(p -> segments.add(p.toString()));
        String path = String.join("/", segments);

        try {
            ObjectId blobId = store.write(new GitObject(ObjectType.BLOB, Files.readAllBytes(resolved)));
            Index index = loadIndex();
            index.stage(path, blobId);
            index.save(indexFile());
            return blobId;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to add " + file, e);
        }
    }

    /**
     * Builds nested trees from the staged paths, wraps the root tree in a commit whose parent is the
     * current HEAD commit (if any), and advances the current branch. The index is kept, as in real Git.
     *
     * @throws IllegalStateException if nothing is staged
     */
    public ObjectId commit(String message, String author) {
        Index index = loadIndex();
        if (index.entries().isEmpty()) {
            throw new IllegalStateException("nothing to commit: the index is empty (use add first)");
        }
        Dir rootDir = new Dir();
        index.entries().forEach(rootDir::insert);
        ObjectId treeId = writeTree(rootDir);

        Commit commit = new Commit(treeId, refs.resolveHead(), author, message);
        ObjectId commitId = store.write(new GitObject(ObjectType.COMMIT, commit.serialize()));
        refs.updateHead(commitId);
        return commitId;
    }

    /** Commits reachable from HEAD, newest first; empty if there are none yet. */
    public List<Commit> log() {
        List<Commit> result = new ArrayList<>();
        Optional<ObjectId> next = refs.resolveHead();
        while (next.isPresent()) {
            Commit c = readCommit(next.get());
            result.add(c);
            next = c.parent();
        }
        return result;
    }

    /** Reads any object (blob, tree or commit) by id; a thin passthrough to the object store. */
    public GitObject readObject(ObjectId id) {
        return store.read(id);
    }

    /** Writes any object to the object store without touching the index or refs; returns its id. */
    public ObjectId writeObject(GitObject obj) {
        return store.write(obj);
    }

    /**
     * Stores the file's content as a blob WITHOUT staging it (like {@code git hash-object -w}).
     * A relative {@code file} is resolved against the repository root.
     */
    public ObjectId hashObject(Path file) {
        Path resolved = root.resolve(file).normalize();
        if (!Files.isRegularFile(resolved)) {
            throw new IllegalArgumentException("Not a regular file: " + file);
        }
        try {
            return store.write(new GitObject(ObjectType.BLOB, Files.readAllBytes(resolved)));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read " + file, e);
        }
    }

    public Commit readCommit(ObjectId id) {
        return Commit.parse(readTyped(id, ObjectType.COMMIT));
    }

    public Tree readTree(ObjectId id) {
        return Tree.parse(readTyped(id, ObjectType.TREE));
    }

    private byte[] readTyped(ObjectId id, ObjectType expected) {
        GitObject obj = store.read(id);
        if (obj.type() != expected) {
            throw new IllegalArgumentException(
                    "Object " + id.toHex() + " is a " + obj.type().label() + ", not a " + expected.label());
        }
        return obj.content();
    }

    private Path indexFile() {
        return repoDir.resolve("index");
    }

    private Index loadIndex() {
        if (!Files.exists(indexFile())) {
            return new Index();
        }
        try {
            return Index.load(indexFile());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read index", e);
        }
    }

    /** Post-order: writes subtrees first so their ids are known when the parent tree is built. */
    private ObjectId writeTree(Dir dir) {
        List<TreeEntry> entries = new ArrayList<>();
        for (Map.Entry<String, ObjectId> file : dir.files.entrySet()) {
            entries.add(new TreeEntry(TreeEntry.FILE_MODE, file.getKey(), file.getValue()));
        }
        for (Map.Entry<String, Dir> sub : dir.dirs.entrySet()) {
            entries.add(new TreeEntry(TreeEntry.DIRECTORY_MODE, sub.getKey(), writeTree(sub.getValue())));
        }
        return store.write(new GitObject(ObjectType.TREE, new Tree(entries).serialize()));
    }

    /** In-memory directory node used only while building trees. */
    private static final class Dir {
        final Map<String, ObjectId> files = new TreeMap<>();
        final Map<String, Dir> dirs = new TreeMap<>();

        void insert(String path, ObjectId blobId) {
            int slash = path.indexOf('/');
            if (slash < 0) {
                files.put(path, blobId);
            } else {
                dirs.computeIfAbsent(path.substring(0, slash), k -> new Dir())
                        .insert(path.substring(slash + 1), blobId);
            }
        }
    }
}
