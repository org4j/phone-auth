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

  @Query("select k.publicKey from DeviceKey k where k.deviceId = :deviceId")
  Optional<String> findPublicKeyByDeviceId(@Param("deviceId") UUID deviceId);

  // 0 when the device already has a key.
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      nativeQuery = true,
      value =
          "INSERT INTO {h-schema}device_key (device_id, public_key, attestation, created_at)"
              + " VALUES (:deviceId, :publicKey, :attestation, :now)"
              + " ON CONFLICT (device_id) DO NOTHING")
  int insert(
      @Param("deviceId") UUID deviceId,
      @Param("publicKey") String publicKey,
      @Param("attestation") String attestation,
      @Param("now") Instant now);
}
