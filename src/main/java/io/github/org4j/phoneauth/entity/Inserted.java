package io.github.org4j.phoneauth.entity;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

// Given an id, Spring Data's save merges: a row with that id would be overwritten. A new entity
// is persisted instead, so a duplicate fails.
@MappedSuperclass
abstract class Inserted<ID> implements Persistable<ID> {

  @Transient private boolean stored;

  @Override
  public boolean isNew() {
    return !stored;
  }

  @PostLoad
  @PostPersist
  void markStored() {
    stored = true;
  }
}
