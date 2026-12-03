package com.coolstuff.minigit.api;

import com.coolstuff.minigit.api.dto.CommitRequest;
import com.coolstuff.minigit.api.dto.CommitView;
import com.coolstuff.minigit.core.Commit;
import com.coolstuff.minigit.core.GitObject;
import com.coolstuff.minigit.core.ObjectFraming;
import com.coolstuff.minigit.core.ObjectId;
import com.coolstuff.minigit.core.ObjectNotFoundException;
import com.coolstuff.minigit.core.ObjectType;
import com.coolstuff.minigit.core.Repository;
import com.coolstuff.minigit.core.RepositoryAlreadyExistsException;
import com.coolstuff.minigit.core.Tree;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API over filesystem-backed repositories. Repository {@code {id}} lives at
 * {@code <minigit.repo-path>/<id>} and is initialised lazily on first use.
 *
 * <p>{@code POST .../commits} only commits what is already staged in that repository's on-disk index;
 * there is deliberately no staging endpoint.
 */
@RestController
@RequestMapping("/repos/{id}")
public class RepositoryController {

    static final String TYPE_HEADER = "X-Git-Object-Type";
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9._-]+");

    private final Path root;

    public RepositoryController(
            @Value("${minigit.repo-path:#{systemProperties['java.io.tmpdir']}/minigit-repos}") String repoPath) {
        this.root = Path.of(repoPath).toAbsolutePath().normalize();
    }

    @PostMapping(
            value = "/objects",
            consumes = {MediaType.APPLICATION_OCTET_STREAM_VALUE, MediaType.TEXT_PLAIN_VALUE})
    public Map<String, String> postObject(
            @PathVariable String id,
            @RequestParam(name = "type", required = false) String type,
            @RequestBody(required = false) byte[] body) {
        ObjectType objectType = parseType(type);
        byte[] content = body == null ? new byte[0] : body;
        // Reject malformed trees/commits up front so they cannot poison later reads.
        switch (objectType) {
            case TREE -> Tree.parse(content);
            case COMMIT -> Commit.parse(content);
            case BLOB -> { }
        }
        ObjectId hash = repository(id).writeObject(new GitObject(objectType, content));
        return Map.of("hash", hash.toHex());
    }

    @GetMapping("/objects/{hash}")
    public ResponseEntity<byte[]> getObject(@PathVariable String id, @PathVariable String hash) {
        ObjectId objectId = ObjectId.fromHex(hash);
        Repository repo = existingRepository(id).orElseThrow(() -> new ObjectNotFoundException(objectId));
        GitObject obj = repo.readObject(objectId);
        return ResponseEntity.ok()
                .header(TYPE_HEADER, obj.type().label())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(obj.content());
    }

    @PostMapping("/commits")
    public Map<String, String> commit(@PathVariable String id, @RequestBody CommitRequest request) {
        if (request.message() == null || request.message().isBlank()) {
            throw new IllegalArgumentException("message is required");
        }
        if (request.author() == null || request.author().isBlank() || request.author().indexOf('\n') >= 0) {
            throw new IllegalArgumentException("author is required and must be a single line");
        }
        Repository repo = repository(id);
        return Map.of("hash", repo.commit(request.message(), request.author()).toHex());
    }

    @GetMapping("/log")
    public List<CommitView> log(@PathVariable String id) {
        return existingRepository(id).map(Repository::log).orElse(List.of()).stream()
                .map(c -> new CommitView(
                        ObjectFraming.idOf(ObjectType.COMMIT, c.serialize()).toHex(),
                        c.tree().toHex(),
                        c.parent().map(ObjectId::toHex).orElse(null),
                        c.author(),
                        c.message()))
                .toList();
    }

    private static ObjectType parseType(String type) {
        if (type == null) {
            throw new IllegalArgumentException("query parameter 'type' is required (blob, tree or commit)");
        }
        return Arrays.stream(ObjectType.values())
                .filter(t -> t.label().equals(type))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown object type: " + type));
    }

    private Path repoDir(String id) {
        if (id == null || !VALID_ID.matcher(id).matches() || id.equals(".") || id.equals("..")) {
            throw new IllegalArgumentException("invalid repository id (allowed: letters, digits, '.', '_', '-')");
        }
        Path dir = root.resolve(id).normalize();
        if (!dir.getParent().equals(root)) {
            throw new IllegalArgumentException("invalid repository id");
        }
        return dir;
    }

    /** Read-only lookup: validates the id but never creates anything on disk. */
    private Optional<Repository> existingRepository(String id) {
        Path dir = repoDir(id);
        return Files.isDirectory(dir.resolve(".minigit")) ? Optional.of(Repository.open(dir)) : Optional.empty();
    }

    /** Validates the id (no path traversal), then opens the repository, initialising it on first use. */
    private Repository repository(String id) {
        Path dir = repoDir(id);
        synchronized (this) {
            if (Files.isDirectory(dir.resolve(".minigit"))) {
                return Repository.open(dir);
            }
            try {
                return Repository.init(dir);
            } catch (RepositoryAlreadyExistsException e) {
                return Repository.open(dir);
            }
        }
    }
}
