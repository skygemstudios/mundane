package com.akaal.skygemstudios.dev.mundane.common.exception;

/**
 * Raised by services when an operation conflicts with the current state
 * (duplicate name, publishing an invalid draft, deleting a template in use...). Mapped to HTTP 409.
 */
public class ResourceConflictException extends RuntimeException {

    public ResourceConflictException(String message) {
        super(message);
    }
}
