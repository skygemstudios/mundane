package com.akaal.skygemstudios.dev.mundane.common.exception;

/**
 * Raised by services when a requested resource does not exist. Mapped to HTTP 404.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, String id) {
        super(resource + " '" + id + "' was not found");
    }
}
