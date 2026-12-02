package com.coolstuff.minigit.cli;

import com.coolstuff.minigit.core.Commit;
import com.coolstuff.minigit.core.GitObject;
import com.coolstuff.minigit.core.ObjectFraming;
import com.coolstuff.minigit.core.ObjectId;
import com.coolstuff.minigit.core.ObjectNotFoundException;
import com.coolstuff.minigit.core.ObjectType;
import com.coolstuff.minigit.core.Repository;
import com.coolstuff.minigit.core.RepositoryAlreadyExistsException;
import com.coolstuff.minigit.core.RepositoryNotFoundException;
import com.coolstuff.minigit.core.Tree;
import com.coolstuff.minigit.core.TreeEntry;
import java.io.PrintStream;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * minigit command line. Every invocation reopens the repository in the working directory
 * ({@link Repository#open}); only {@code init} creates one.
 *
 * <p>Commit author: env {@code MINIGIT_AUTHOR} if set, otherwise {@code user.name} system property
 * formatted as {@code "<name> <minigit@example.com>"}, otherwise {@code "MiniGit <minigit@example.com>"}.
 */
public final class Main {

    static final String USAGE = """
            usage: minigit <command> [args]
              init                    create a repository in the current directory
              hash-object <file>      store a file as a blob (not staged) and print its hash
              cat-file -p <hash>      print an object (blob content, tree listing, commit text)
              add <file>              stage a file
              commit -m <message>     commit the staged files
              log                     show commits, newest first""";

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(execute(args, Path.of(".")));
    }

    /** Runs a command and converts failures into a message on stderr plus an exit code. */
    static int execute(String[] args, Path workingDir) {
        try {
            run(args, workingDir);
            return 0;
        } catch (CliException e) {
            System.err.println(e.isUsage() ? "minigit: " + e.getMessage() + "\n" + USAGE : "minigit: " + e.getMessage());
            return 1;
        } catch (RuntimeException e) {
            System.err.println("minigit: " + e);
            return 1;
        }
    }

    public static void run(String[] args, Path workingDir) {
        if (args.length == 0) {
            throw usage("no command given");
        }
        try {
            dispatch(args, workingDir);
        } catch (RepositoryAlreadyExistsException | RepositoryNotFoundException | ObjectNotFoundException e) {
            throw new CliException(e.getMessage(), false);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new CliException(e.getMessage(), false);
        }
    }

    private static void dispatch(String[] args, Path dir) {
        PrintStream out = System.out;
        switch (args[0]) {
            case "init" -> {
                Repository.init(dir);
                out.println("Initialized empty minigit repository in " + dir.toAbsolutePath().normalize().resolve(".minigit"));
            }
            case "hash-object" -> {
                requireArgs(args, 2, "hash-object <file>");
                out.println(Repository.open(dir).hashObject(Path.of(args[1])).toHex());
            }
            case "cat-file" -> {
                if (args.length != 3 || !args[1].equals("-p")) {
                    throw usage("cat-file requires: -p <hash>");
                }
                catFile(Repository.open(dir), args[2], out);
            }
            case "add" -> {
                requireArgs(args, 2, "add <file>");
                out.println("added " + args[1] + " " + Repository.open(dir).add(Path.of(args[1])).toHex());
            }
            case "commit" -> {
                if (args.length != 3 || !args[1].equals("-m")) {
                    throw usage("commit requires: -m <message>");
                }
                ObjectId id = Repository.open(dir).commit(args[2], author());
                out.println("committed " + id.toHex());
            }
            case "log" -> {
                requireArgs(args, 1, "log");
                for (Commit c : Repository.open(dir).log()) {
                    out.println("commit " + idOf(c).toHex());
                    out.println("Author: " + c.author());
                    out.println();
                    c.message().lines().forEach(l -> out.println("    " + l));
                    out.println();
                }
            }
            default -> throw usage("unknown command: " + args[0]);
        }
    }

    private static void catFile(Repository repo, String hash, PrintStream out) {
        GitObject obj = repo.readObject(ObjectId.fromHex(hash));
        switch (obj.type()) {
            case BLOB, COMMIT -> {
                out.write(obj.content(), 0, obj.content().length);
                out.flush();
            }
            case TREE -> {
                List<TreeEntry> entries = Tree.parse(obj.content()).entries();
                for (TreeEntry e : entries) {
                    out.print(e.mode() + " " + (e.isDirectory() ? "tree" : "blob") + " " + e.id().toHex()
                            + "\t" + e.name() + "\n");
                }
                out.flush();
            }
        }
    }

    /** The log needs ids, but {@link Commit} does not carry its own; recompute (SHA-1 of the framed bytes). */
    private static ObjectId idOf(Commit c) {
        try {
            byte[] framed = ObjectFraming.frame(ObjectType.COMMIT, c.serialize());
            return ObjectId.of(MessageDigest.getInstance("SHA-1").digest(framed));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 not available", e);
        }
    }

    static String author() {
        String env = System.getenv("MINIGIT_AUTHOR");
        if (env != null && !env.isBlank() && env.indexOf('\n') < 0) {
            return env;
        }
        String name = System.getProperty("user.name");
        if (name != null && !name.isBlank()) {
            return name + " <minigit@example.com>";
        }
        return "MiniGit <minigit@example.com>";
    }

    private static void requireArgs(String[] args, int count, String form) {
        if (args.length != count) {
            throw usage("expected: " + form);
        }
    }

    private static CliException usage(String message) {
        return new CliException(message, true);
    }
}
