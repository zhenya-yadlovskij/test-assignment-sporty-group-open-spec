package com.sportygroup.f1betting.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootVersion;

/** Guards the required Spring Boot runtime version. */
class SpringBootVersionTest {
  /** The resolved runtime reports the required Spring Boot version. */
  @Test
  void runsOnRequiredSpringBootVersion() {
    assertEquals("4.2.0", SpringBootVersion.getVersion());
  }
}
