package io.github.org4j.phoneauth;

/**
 * One way to send codes, such as an SMS provider. A code request names its channel, and the code
 * goes through that one only. A failure the channel throws withdraws the code and answers {@code
 * PROVIDER_UNAVAILABLE}.
 */
public interface CodeChannel {

  String name();

  void send(Code code);
}
