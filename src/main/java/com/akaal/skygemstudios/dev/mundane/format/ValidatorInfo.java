package com.akaal.skygemstudios.dev.mundane.format;

/**
 * @param tool      external tool used for the full check, null when the check is built in
 * @param available whether the full check can run right now
 */
public record ValidatorInfo(FileFormat format, String description, String tool, boolean available) {
}
