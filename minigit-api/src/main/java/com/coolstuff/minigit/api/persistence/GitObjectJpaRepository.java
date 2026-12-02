package com.coolstuff.minigit.api.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link GitObjectEntity}, keyed by object hash. */
public interface GitObjectJpaRepository extends JpaRepository<GitObjectEntity, String> {
}
