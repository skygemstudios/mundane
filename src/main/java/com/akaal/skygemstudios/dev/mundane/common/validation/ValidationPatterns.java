package com.akaal.skygemstudios.dev.mundane.common.validation;

/**
 * Regular expressions shared by request validation constraints.
 */
public final class ValidationPatterns {

    /** Kebab-case slug, e.g. {@code maven-build}. */
    public static final String SLUG = "^[a-z0-9]+(?:-[a-z0-9]+)*$";
    public static final String SLUG_MESSAGE = "must be lower-case kebab-case (e.g. maven-build)";

    /** Engine reference with version, e.g. {@code command@1}. */
    public static final String ENGINE_ID = "^[a-z0-9]+(?:-[a-z0-9]+)*@[1-9]\\d*$";
    public static final String ENGINE_ID_MESSAGE = "must look like <engine>@<version> (e.g. command@1)";

    /** Template / input variable name usable as a Mustache placeholder. */
    public static final String IDENTIFIER = "^[a-zA-Z][a-zA-Z0-9_]*$";
    public static final String IDENTIFIER_MESSAGE = "must start with a letter and contain only letters, digits or _";

    /** Positive version number. */
    public static final String VERSION = "^[1-9]\\d{0,5}$";
    public static final String VERSION_MESSAGE = "must be a positive version number";

    /** Positive version number or the literal {@code draft}. */
    public static final String VERSION_OR_DRAFT = "^(draft|[1-9]\\d{0,5})$";
    public static final String VERSION_OR_DRAFT_MESSAGE = "must be a positive version number or 'draft'";

    /** Canonical UUID. */
    public static final String UUID = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";
    public static final String UUID_MESSAGE = "must be a valid UUID";

    /** Docker container id or name. */
    public static final String CONTAINER_REF = "^[a-zA-Z0-9][a-zA-Z0-9_.-]{0,127}$";
    public static final String CONTAINER_REF_MESSAGE = "must be a container id or name";

    /** Docker image id or reference (repo[:tag]). */
    public static final String IMAGE_REF = "^[a-zA-Z0-9][a-zA-Z0-9_./:@-]{0,255}$";
    public static final String IMAGE_REF_MESSAGE = "must be an image id or reference";

    /** Free-text display name: any characters except control characters, not only blanks. */
    public static final String DISPLAY_NAME = "^[^\\p{Cntrl}]*[^\\s\\p{Cntrl}][^\\p{Cntrl}]*$";
    public static final String DISPLAY_NAME_MESSAGE = "must not be blank or contain control characters";
    public static final int DISPLAY_NAME_MAX = 100;

    public static final int NAME_MAX = 64;
    public static final int DESCRIPTION_MAX = 500;
    public static final int PATH_MAX = 4096;

    private ValidationPatterns() {
    }
}
