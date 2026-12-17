package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.entity.Device;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface DeviceRepository extends Repository<Device, UUID> {

  @Query("select p.id from Device p where p.userId = :userId and p.keyThumbprint = :keyThumbprint")
  Optional<UUID> findIdByUserIdAndKeyThumbprint(
      @Param("userId") UUID userId, @Param("keyThumbprint") String keyThumbprint);

  Optional<Device> findByIdAndUserId(UUID id, UUID userId);

  Device saveAndFlush(Device device);
}
