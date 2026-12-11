package com.minimalist.launcher.data.gestures;

/**
 * Configurable gestures on the home screen, with the action each one has out of the box.
 * Defaults keep the launcher's earlier behaviour (up/right open the app list, left opens
 * the camera) and add swipe down for notifications and double tap to lock.
 */
public enum Gesture {
    SWIPE_UP("gesture_swipe_up", GestureAction.APP_LIST),
    SWIPE_DOWN("gesture_swipe_down", GestureAction.NOTIFICATIONS),
    SWIPE_LEFT("gesture_swipe_left", GestureAction.CAMERA),
    SWIPE_RIGHT("gesture_swipe_right", GestureAction.APP_LIST),
    DOUBLE_TAP("gesture_double_tap", GestureAction.LOCK_SCREEN);

    /** Preference key for the action; the app for OPEN_APP is stored under key + "_app" */
    public final String prefKey;
    public final GestureAction defaultAction;

    Gesture(String prefKey, GestureAction defaultAction) {
        this.prefKey = prefKey;
        this.defaultAction = defaultAction;
    }

    public String appPrefKey() {
        return prefKey + "_app";
    }
}
