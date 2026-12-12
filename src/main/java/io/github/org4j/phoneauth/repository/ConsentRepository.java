package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.entity.Consent;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ConsentRepository extends Repository<Consent, UUID> {

  Consent saveAndFlush(Consent consent);
}
