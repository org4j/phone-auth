package io.github.org4j.phoneauth.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends Inserted<UUID> {

  @Id private UUID id;
  private String phoneNumberHash;
  private String passwordHash;
  private String language;

  @JdbcTypeCode(SqlTypes.SMALLINT)
  private int highestLevel;

  private Instant createdAt;
  private @Nullable Instant closedAt;

  public User(
      UUID id, String phoneNumberHash, String passwordHash, String language, int highestLevel) {
    this.id = id;
    this.phoneNumberHash = phoneNumberHash;
    this.passwordHash = passwordHash;
    this.language = language;
    this.highestLevel = highestLevel;
    this.createdAt = Instant.now();
  }
}
