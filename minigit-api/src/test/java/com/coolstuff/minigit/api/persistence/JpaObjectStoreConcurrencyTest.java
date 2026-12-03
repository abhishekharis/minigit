package com.coolstuff.minigit.api.persistence;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.coolstuff.minigit.core.GitObject;
import com.coolstuff.minigit.core.ObjectId;
import com.coolstuff.minigit.core.ObjectType;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Non-transactional: each write commits on its own thread so a unique-key race can really happen. */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaObjectStoreConcurrencyTest {

    @Autowired
    GitObjectJpaRepository repository;

    @BeforeEach
    @AfterEach
    void cleanCommittedRows() {
        repository.deleteAll();
    }

    @Test
    void concurrentIdenticalWritesDoNotFailAndStoreOneRow() throws Exception {
        JpaObjectStore store = new JpaObjectStore(repository);
        int threads = 8;
        int rounds = 20;
        for (int round = 0; round < rounds; round++) {
            byte[] content = ("racing-" + round).getBytes(UTF_8);
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<ObjectId>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return store.write(new GitObject(ObjectType.BLOB, content));
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            go.countDown();
            ObjectId first = futures.get(0).get(20, TimeUnit.SECONDS);
            for (Future<ObjectId> f : futures) {
                assertEquals(first, f.get(20, TimeUnit.SECONDS));
            }
            pool.shutdownNow();
        }
        assertEquals(rounds, repository.count());
    }
}
