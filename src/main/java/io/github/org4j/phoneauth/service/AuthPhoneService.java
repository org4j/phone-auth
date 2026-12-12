package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.PhoneDto;
import java.util.Optional;
import java.util.UUID;

public interface AuthPhoneService {

  Optional<PhoneDto> find(UUID accountId, UUID phoneId);
}
