package io.github.org4j.phoneauth.mapper;

import io.github.org4j.phoneauth.entity.Device;
import io.github.org4j.phoneauth.entity.Session;
import io.github.org4j.phoneauth.entity.User;
import io.github.org4j.phoneauth.model.DeviceDto;
import io.github.org4j.phoneauth.model.SessionDto;
import io.github.org4j.phoneauth.model.UserDto;
import java.util.Locale;

public final class PhoneAuthMapper {

  public UserDto toUserDto(User user) {
    return new UserDto(
        user.getId(), Locale.forLanguageTag(user.getLanguage()), user.getHighestLevel());
  }

  public SessionDto toSessionDto(Session session) {
    return new SessionDto(
        session.getId(), session.getUserId(), session.getDeviceId(), session.getLevel());
  }

  public DeviceDto toDeviceDto(Device device) {
    return new DeviceDto(device.getId(), device.getUserId(), device.getKeyThumbprint());
  }
}
