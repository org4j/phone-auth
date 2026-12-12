package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.entity.Phone;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PhoneRepository extends Repository<Phone, UUID> {

  @Query(
      "select p.id from Phone p where p.accountId = :accountId and p.keyThumbprint = :keyThumbprint")
  Optional<UUID> findIdByAccountIdAndKeyThumbprint(
      @Param("accountId") UUID accountId, @Param("keyThumbprint") String keyThumbprint);

  Optional<Phone> findByIdAndAccountId(UUID id, UUID accountId);

  Phone saveAndFlush(Phone phone);
}
