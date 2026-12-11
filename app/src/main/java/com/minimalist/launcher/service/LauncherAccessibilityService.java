package com.minimalist.launcher.service;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.Nullable;

/**
 * Used only to carry out actions the user assigned to a gesture: lock the screen
 * (GLOBAL_ACTION_LOCK_SCREEN, so fingerprint/face unlock keeps working), and open the
 * notification shade or quick settings where the status bar can't be opened directly.
 * <p>
 * It subscribes to no accessibility events, cannot read window content and keeps no data.
 * The user turns it on in Android's accessibility settings after an in-app disclosure.
 */
public class LauncherAccessibilityService extends AccessibilityService {

    @Nullable
    private static volatile LauncherAccessibilityService instance;

    /** The running service, or null if the user has not turned it on */
    @Nullable
    public static LauncherAccessibilityService get() {
        return instance;
    }

    public static boolean isRunning() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    public boolean lockScreen() {
        return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    public boolean openNotifications() {
        return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
    }

    public boolean openQuickSettings() {
        return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // No events are requested (see accessibility_service_config.xml)
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt
    }
}
