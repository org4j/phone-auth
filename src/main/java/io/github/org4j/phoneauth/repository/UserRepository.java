package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.entity.User;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserRepository extends Repository<User, UUID> {

  boolean existsByPhoneNumberHashAndClosedAtIsNull(String phoneNumberHash);

  Optional<User> findByPhoneNumberHashAndClosedAtIsNull(String phoneNumberHash);

  Optional<User> findByIdAndClosedAtIsNull(UUID id);

  @Query(
      "select a.id from User a where a.phoneNumberHash = :phoneNumberHash"
          + " order by a.createdAt desc")
  List<UUID> findIdsByPhoneNumberHash(@Param("phoneNumberHash") String phoneNumberHash);

  User saveAndFlush(User user);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query("update User a set a.passwordHash = :passwordHash where a.id = :id")
  void updatePasswordHashById(@Param("id") UUID id, @Param("passwordHash") String passwordHash);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query("update User a set a.language = :language where a.id = :id")
  void updateLanguageById(@Param("id") UUID id, @Param("language") String language);

  // Raises only: a lower level leaves the highest one as it is.
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query("update User a set a.highestLevel = :level where a.id = :id and a.highestLevel < :level")
  void updateHighestLevelById(@Param("id") UUID id, @Param("level") int level);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query("update User a set a.closedAt = :now where a.id = :id and a.closedAt is null")
  int updateClosedAtById(@Param("id") UUID id, @Param("now") Instant now);
}
