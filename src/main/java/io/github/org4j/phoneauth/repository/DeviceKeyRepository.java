package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.entity.DeviceKey;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface DeviceKeyRepository extends Repository<DeviceKey, UUID> {

  @Query("select k.publicKey from DeviceKey k where k.phoneId = :phoneId")
  Optional<String> findPublicKeyByPhoneId(@Param("phoneId") UUID phoneId);

  // 0 when the phone already has a key.
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      nativeQuery = true,
      value =
          "INSERT INTO {h-schema}device_key (phone_id, public_key, attestation, created_at)"
              + " VALUES (:phoneId, :publicKey, :attestation, :now)"
              + " ON CONFLICT (phone_id) DO NOTHING")
  int insert(
      @Param("phoneId") UUID phoneId,
      @Param("publicKey") String publicKey,
      @Param("attestation") String attestation,
      @Param("now") Instant now);
}
