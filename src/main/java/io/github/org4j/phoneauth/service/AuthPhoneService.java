package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.Phone;
import java.util.Optional;
import java.util.UUID;

public interface AuthPhoneService {

  Optional<Phone> find(UUID accountId, UUID phoneId);
}
