# Dependency compatibility findings

Checked 2026-12-13 against Maven Central and Spring Boot documentation:

- Selected Spring Boot: 4.2.0, the latest stable release.
- Selected Jakarta Validation API: 3.1.1, the latest stable release; 4.0.0-M1 is a milestone.
- Spring Boot 4.2.0 manages Hibernate Validator 9.1.6.Final and Jakarta Validation 3.1.1.
- Retain Java 25, supported by Spring Boot.
- Selected OpenAPI Generator: 7.28.0, using its `useSpringBoot4` option.

An isolated Maven 3.9.11 build on Java 25 generated this project's OpenAPI sources and compiled production sources using the selected versions. Full compatibility is not yet established: the test compilation failed because the existing test imports Jackson 2's `jsr310` module, which the upgraded dependencies did not provide. Task 2.1 must resolve the Jackson migration and run the complete behavior and startup verification.

Sources: [Spring Boot dependency BOM](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.0/spring-boot-dependencies-4.2.0.pom), [Spring Boot requirements](https://docs.spring.io/spring-boot/system-requirements.html), [OpenAPI Generator Spring options](https://openapi-generator.tech/docs/generators/spring/), and Maven Central metadata for each artifact.
