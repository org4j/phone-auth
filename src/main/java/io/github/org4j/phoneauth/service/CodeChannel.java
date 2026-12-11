package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.Code;

public interface CodeChannel {

  String name();

  void send(Code code);
}
