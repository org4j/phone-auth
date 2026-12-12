package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.entity.Session;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface SessionRepository extends Repository<Session, UUID> {

  @Query(
      "select s from Session s join Account a on a.id = s.accountId"
          + " where s.id = :id and s.endedAt is null and a.closedAt is null")
  Optional<Session> findOpenById(@Param("id") UUID id);

  @Query(
      "select s from Session s join Account a on a.id = s.accountId"
          + " where s.accountId = :accountId and s.keyThumbprint = :keyThumbprint"
          + " and s.endedAt is null and a.closedAt is null")
  Optional<Session> findOpenByAccountIdAndKeyThumbprint(
      @Param("accountId") UUID accountId, @Param("keyThumbprint") String keyThumbprint);

  @Query(
      "select s from Session s join Account a on a.id = s.accountId"
          + " where s.keyThumbprint = :keyThumbprint and s.endedAt is null and a.closedAt is null")
  Optional<Session> findOpenByKeyThumbprint(@Param("keyThumbprint") String keyThumbprint);

  // Locked, so the sessions found are the ones ended.
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  List<Session> findByAccountIdAndEndedAtIsNull(UUID accountId);

  @Query("select s.accountId from Session s where s.id = :id")
  Optional<UUID> findAccountIdById(@Param("id") UUID id);

  Session saveAndFlush(Session session);

  // Raises only, and only an open session.
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      "update Session s set s.level = :level"
          + " where s.id = :id and s.endedAt is null and s.level < :level")
  int updateLevelById(@Param("id") UUID id, @Param("level") int level);

  // Of any account: a phone has one open session.
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      "update Session s set s.endedAt = :now"
          + " where s.keyThumbprint = :keyThumbprint and s.endedAt is null")
  void updateEndedAtByKeyThumbprint(
      @Param("keyThumbprint") String keyThumbprint, @Param("now") Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      "update Session s set s.endedAt = :now where s.accountId = :accountId"
          + " and s.keyThumbprint = :keyThumbprint and s.endedAt is null")
  void updateEndedAtByAccountIdAndKeyThumbprint(
      @Param("accountId") UUID accountId,
      @Param("keyThumbprint") String keyThumbprint,
      @Param("now") Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      "update Session s set s.endedAt = :now where s.accountId = :accountId"
          + " and s.keyThumbprint <> :keyThumbprint and s.endedAt is null")
  void updateEndedAtByAccountIdExceptKeyThumbprint(
      @Param("accountId") UUID accountId,
      @Param("keyThumbprint") String keyThumbprint,
      @Param("now") Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      "update Session s set s.endedAt = :now"
          + " where s.accountId = :accountId and s.phoneId = :phoneId and s.endedAt is null")
  int updateEndedAtByAccountIdAndPhoneId(
      @Param("accountId") UUID accountId,
      @Param("phoneId") UUID phoneId,
      @Param("now") Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      "update Session s set s.endedAt = :now where s.accountId = :accountId and s.endedAt is null")
  void updateEndedAtByAccountId(@Param("accountId") UUID accountId, @Param("now") Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query("update Session s set s.endedAt = :now where s.id in :ids and s.endedAt is null")
  void updateEndedAtByIdIn(@Param("ids") Collection<UUID> ids, @Param("now") Instant now);
}
