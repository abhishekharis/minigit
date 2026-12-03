package com.coolstuff.minigit.api.persistence;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.coolstuff.minigit.core.GitObject;
import com.coolstuff.minigit.core.ObjectFraming;
import com.coolstuff.minigit.core.ObjectId;
import com.coolstuff.minigit.core.ObjectNotFoundException;
import com.coolstuff.minigit.core.ObjectType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

@DataJpaTest
class JpaObjectStoreTest {

    @Autowired
    GitObjectJpaRepository repository;

    @Autowired
    TestEntityManager em;

    private void reallyHitDatabase() {
        em.flush();
        em.clear();
    }

    @Test
    void binaryPayloadOver255BytesRoundTripsFromDatabase() {
        JpaObjectStore store = new JpaObjectStore(repository);
        byte[] payload = new byte[5000];
        for (int i = 0; i < payload.length; i++) {
            payload[i] = (byte) (i * 31 + 7);
        }
        ObjectId id = store.write(new GitObject(ObjectType.BLOB, payload));
        reallyHitDatabase();
        assertArrayEquals(payload, store.read(id).content());
    }

    @Test
    void writeThenReadRoundTripsSameAsFileStore() {
        JpaObjectStore store = new JpaObjectStore(repository);
        ObjectId id = store.write(new GitObject(ObjectType.BLOB, "hello world\n".getBytes(UTF_8)));
        assertEquals("3b18e512dba79e4c8300dd08aeb37f8e728b8dad", id.toHex());
        reallyHitDatabase();
        GitObject read = store.read(id);
        assertEquals(ObjectType.BLOB, read.type());
        assertArrayEquals("hello world\n".getBytes(UTF_8), read.content());
    }

    @Test
    void readingMissingObjectThrowsObjectNotFoundException() {
        JpaObjectStore store = new JpaObjectStore(repository);
        assertThrows(ObjectNotFoundException.class, () -> store.read(ObjectId.fromHex("0".repeat(40))));
    }

    @Test
    void writingSameContentTwiceDedups() {
        JpaObjectStore store = new JpaObjectStore(repository);
        ObjectId first = store.write(new GitObject(ObjectType.BLOB, "same".getBytes(UTF_8)));
        ObjectId second = store.write(new GitObject(ObjectType.BLOB, "same".getBytes(UTF_8)));
        assertEquals(first, second);
        reallyHitDatabase();
        assertEquals(1, repository.count());
    }

    @Test
    void hasReflectsPresence() {
        JpaObjectStore store = new JpaObjectStore(repository);
        GitObject obj = new GitObject(ObjectType.BLOB, "present".getBytes(UTF_8));
        ObjectId id = ObjectFraming.idOf(obj.type(), obj.content());
        assertFalse(store.has(id));
        store.write(obj);
        assertTrue(store.has(id));
    }

    @Test
    void preservesTypeAndEmptyContent() {
        JpaObjectStore store = new JpaObjectStore(repository);
        ObjectId id = store.write(new GitObject(ObjectType.TREE, new byte[0]));
        reallyHitDatabase();
        GitObject read = store.read(id);
        assertEquals(ObjectType.TREE, read.type());
        assertEquals(0, read.content().length);
    }
}
