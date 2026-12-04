package io.github.org4j.phoneauth;

/**
 * The level a session gets from the proof of its sign-in. Without one of the app's, every session
 * is at level 1.
 */
public interface Assurance {

  int level(Proof proof);
}
