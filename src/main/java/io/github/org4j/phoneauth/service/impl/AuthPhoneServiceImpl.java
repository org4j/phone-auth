package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.mapper.PhoneAuthMapper;
import io.github.org4j.phoneauth.model.PhoneDto;
import io.github.org4j.phoneauth.repository.PhoneRepository;
import io.github.org4j.phoneauth.service.AuthPhoneService;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class AuthPhoneServiceImpl implements AuthPhoneService {

  private final PhoneRepository phones;
  private final PhoneAuthMapper mapper;

  @Override
  public Optional<PhoneDto> find(UUID accountId, UUID phoneId) {
    return phones.findByIdAndAccountId(phoneId, accountId).map(mapper::toPhoneDto);
  }
}
