package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.mapper.PhoneAuthMapper;
import io.github.org4j.phoneauth.model.DeviceDto;
import io.github.org4j.phoneauth.repository.DeviceRepository;
import io.github.org4j.phoneauth.service.AuthDeviceService;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class AuthDeviceServiceImpl implements AuthDeviceService {

  private final DeviceRepository devices;
  private final PhoneAuthMapper mapper;

  @Override
  public Optional<DeviceDto> find(UUID userId, UUID deviceId) {
    return devices.findByIdAndUserId(deviceId, userId).map(mapper::toDeviceDto);
  }
}
