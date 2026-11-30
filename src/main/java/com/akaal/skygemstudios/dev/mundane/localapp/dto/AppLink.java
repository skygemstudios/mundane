package com.akaal.skygemstudios.dev.mundane.localapp.dto;

/**
 * This app talks to another running app.
 *
 * @param targetId id of the app it talks to
 * @param via      how Mundane knows, e.g. "nginx proxy /api/", "SPRING_DATASOURCE_URL", "Vite proxy /api"
 * @param live     an open network connection between the two exists right now
 */
public record AppLink(String targetId, String via, boolean live) {
}
