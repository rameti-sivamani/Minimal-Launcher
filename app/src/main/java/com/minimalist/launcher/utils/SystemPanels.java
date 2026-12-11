package com.minimalist.launcher.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Log;

import com.minimalist.launcher.service.LauncherAccessibilityService;

import java.lang.reflect.Method;

/**
 * Opens the notification shade or quick settings from a home-screen gesture.
 * <p>
 * First choice is the launcher's accessibility service when the user has it on (a
 * supported API). Otherwise the status bar is expanded through StatusBarManager, which
 * needs the normal EXPAND_STATUS_BAR permission but whose method is not part of the
 * public SDK; it works on stock Android and most phones, but a phone maker could block it,
 * so every failure is reported to the caller.
 */
public final class SystemPanels {

    private static final String TAG = "SystemPanels";

    private SystemPanels() {
    }

    /** @return true if the notification shade was opened */
    public static boolean openNotifications(Context context) {
        LauncherAccessibilityService service = LauncherAccessibilityService.get();
        if (service != null && service.openNotifications()) {
            return true;
        }
        return callStatusBar(context, "expandNotificationsPanel");
    }

    /** @return true if quick settings were opened */
    public static boolean openQuickSettings(Context context) {
        LauncherAccessibilityService service = LauncherAccessibilityService.get();
        if (service != null && service.openQuickSettings()) {
            return true;
        }
        return callStatusBar(context, "expandSettingsPanel");
    }

    @SuppressLint({ "WrongConstant", "PrivateApi" })
    private static boolean callStatusBar(Context context, String methodName) {
        try {
            Object statusBar = context.getSystemService("statusbar");
            if (statusBar == null) {
                return false;
            }
            Method method = statusBar.getClass().getMethod(methodName);
            method.invoke(statusBar);
            return true;
        } catch (ReflectiveOperationException | SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Status bar " + methodName + " not available", e);
            return false;
        }
    }
}
