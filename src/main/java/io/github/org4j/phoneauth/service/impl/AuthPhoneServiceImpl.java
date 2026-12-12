package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.mapper.PhoneAuthMapper;
import io.github.org4j.phoneauth.model.Phone;
import io.github.org4j.phoneauth.repository.PhoneRepository;
import io.github.org4j.phoneauth.service.AuthPhoneService;
import java.util.Optional;
import java.util.UUID;

public final class AuthPhoneServiceImpl implements AuthPhoneService {

  private final PhoneRepository phones;

  public AuthPhoneServiceImpl(PhoneRepository phones) {
    this.phones = phones;
  }

  @Override
  public Optional<Phone> find(UUID accountId, UUID phoneId) {
    return phones.findByIdAndAccountId(phoneId, accountId).map(PhoneAuthMapper::phone);
  }
}
