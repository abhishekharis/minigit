package com.coolstuff.minigit.api.persistence;

import com.coolstuff.minigit.core.GitObject;
import com.coolstuff.minigit.core.ObjectFraming;
import com.coolstuff.minigit.core.ObjectId;
import com.coolstuff.minigit.core.ObjectNotFoundException;
import com.coolstuff.minigit.core.ObjectStore;
import com.coolstuff.minigit.core.ObjectType;
import java.util.Arrays;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * {@link ObjectStore} backed by a relational table (H2 by default). Same contract as
 * {@code FileObjectStore}: the id is the SHA-1 of the framed bytes, and writing identical content
 * again is a no-op (the hash is the primary key, so no duplicate row is ever created).
 */
public class JpaObjectStore implements ObjectStore {

    private final GitObjectJpaRepository repository;

    public JpaObjectStore(GitObjectJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public ObjectId write(GitObject obj) {
        ObjectId id = ObjectFraming.idOf(obj.type(), obj.content());
        String hash = id.toHex();
        if (!repository.existsById(hash)) {
            try {
                repository.saveAndFlush(new GitObjectEntity(hash, obj.type().label(), obj.content().clone()));
            } catch (DataIntegrityViolationException e) {
                // A concurrent identical write won the race; content addressing makes that a success.
                if (!repository.existsById(hash)) {
                    throw e;
                }
            }
        }
        return id;
    }

    @Override
    public GitObject read(ObjectId id) {
        GitObjectEntity e = repository.findById(id.toHex()).orElseThrow(() -> new ObjectNotFoundException(id));
        ObjectType type = Arrays.stream(ObjectType.values())
                .filter(t -> t.label().equals(e.getType()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("unknown stored object type: " + e.getType()));
        return new GitObject(type, e.getData().clone());
    }

    @Override
    public boolean has(ObjectId id) {
        return repository.existsById(id.toHex());
    }
}
