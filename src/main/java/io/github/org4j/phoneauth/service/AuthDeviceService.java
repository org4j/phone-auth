package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.DeviceDto;
import java.util.Optional;
import java.util.UUID;

public interface AuthDeviceService {

  Optional<DeviceDto> find(UUID userId, UUID deviceId);
}
