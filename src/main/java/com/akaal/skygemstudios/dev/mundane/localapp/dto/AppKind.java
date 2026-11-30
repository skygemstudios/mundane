package com.akaal.skygemstudios.dev.mundane.localapp.dto;

public enum AppKind {
    SPRING_BOOT,
    REACT,
    /** Java process that is not recognisably Spring Boot. */
    JAVA,
    /** Node process that is not recognisably React. */
    NODE,
    /** Any other process listening on a port. */
    OTHER
}
