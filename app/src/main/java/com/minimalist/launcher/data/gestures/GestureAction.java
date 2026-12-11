package com.minimalist.launcher.data.gestures;

/**
 * What a home-screen gesture does. The id is what gets stored, so never change one.
 */
public enum GestureAction {
    NONE("none"),
    APP_LIST("app_list"),
    NOTIFICATIONS("notifications"),
    QUICK_SETTINGS("quick_settings"),
    LOCK_SCREEN("lock_screen"),
    CAMERA("camera"),
    OPEN_APP("open_app"),
    LAUNCHER_SETTINGS("launcher_settings");

    public final String id;

    GestureAction(String id) {
        this.id = id;
    }

    /** The action stored under {@code id}, or {@code fallback} if unknown */
    public static GestureAction fromId(String id, GestureAction fallback) {
        if (id != null) {
            for (GestureAction action : values()) {
                if (action.id.equals(id)) {
                    return action;
                }
            }
        }
        return fallback;
    }

    /** Needs the launcher's accessibility service to work */
    public boolean needsAccessibility() {
        return this == LOCK_SCREEN;
    }
}
