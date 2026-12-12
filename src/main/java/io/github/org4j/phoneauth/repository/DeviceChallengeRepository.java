package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.entity.DeviceChallenge;
import java.time.Instant;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface DeviceChallengeRepository extends Repository<DeviceChallenge, String> {

  DeviceChallenge saveAndFlush(DeviceChallenge challenge);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      "delete from DeviceChallenge c where c.challengeHash = :challengeHash"
          + " and c.keyThumbprint = :keyThumbprint and c.expiresAt > :now")
  int deleteUnexpiredByChallengeHashAndKeyThumbprint(
      @Param("challengeHash") String challengeHash,
      @Param("keyThumbprint") String keyThumbprint,
      @Param("now") Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query("delete from DeviceChallenge c where c.expiresAt <= :now")
  void deleteExpired(@Param("now") Instant now);
}
