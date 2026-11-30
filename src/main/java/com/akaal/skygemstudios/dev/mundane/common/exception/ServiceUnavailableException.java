package com.akaal.skygemstudios.dev.mundane.common.exception;

/**
 * A required external tool is not available (e.g. Docker is not running). Mapped to HTTP 503.
 */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
