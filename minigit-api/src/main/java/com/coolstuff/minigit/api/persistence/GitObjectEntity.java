package com.coolstuff.minigit.api.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

/**
 * One stored Git object. The 40-char hex object id (SHA-1 of the framed bytes) is the natural
 * content-address key, so it is the primary key rather than a synthetic surrogate id. {@code data}
 * holds the raw (unframed) content, exactly as {@code GitObject.content()}.
 */
@Entity
@Table(name = "git_object")
public class GitObjectEntity implements Persistable<String> {

    @Id
    @Column(length = 40, nullable = false, updatable = false)
    private String hash;

    @Column(nullable = false, length = 16)
    private String type;

    @Lob
    @Column(nullable = false)
    private byte[] data;

    /** Fresh instances are new, so save() issues a plain INSERT (no SELECT-then-merge race). */
    @Transient
    private boolean isNew = true;

    protected GitObjectEntity() {
        // for JPA
    }

    public GitObjectEntity(String hash, String type, byte[] data) {
        this.hash = hash;
        this.type = type;
        this.data = data;
    }

    public String getHash() {
        return hash;
    }

    public String getType() {
        return type;
    }

    public byte[] getData() {
        return data;
    }

    @Override
    public String getId() {
        return hash;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }
}
