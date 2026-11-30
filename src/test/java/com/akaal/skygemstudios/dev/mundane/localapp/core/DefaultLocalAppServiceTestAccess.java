package com.akaal.skygemstudios.dev.mundane.localapp.core;

/** Exposes package-private helpers to tests in other packages. */
public final class DefaultLocalAppServiceTestAccess {

    private DefaultLocalAppServiceTestAccess() {
    }

    public static String uptime(String etime) {
        return DefaultLocalAppService.humanUptime(etime);
    }
}
