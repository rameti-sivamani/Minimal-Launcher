package com.minimalist.launcher.utils;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.minimalist.launcher.R;

/**
 * Prominent disclosure shown before sending the user to turn on the launcher's
 * accessibility service (required by Google Play for apps that use the Accessibility API
 * for something other than helping people with disabilities). Nothing is turned on here:
 * the user decides in Android's own settings.
 */
public final class AccessibilityDisclosure {

    private AccessibilityDisclosure() {
    }

    public static void show(Activity activity) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.accessibility_disclosure_title)
                .setMessage(R.string.accessibility_disclosure_message)
                .setPositiveButton(R.string.accessibility_disclosure_agree, (dialog, which) -> openSettings(activity))
                .setNegativeButton(R.string.not_now, null)
                .show();
    }

    private static void openSettings(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(activity, R.string.accessibility_settings_hint, Toast.LENGTH_LONG).show();
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.accessibility_settings_missing, Toast.LENGTH_LONG).show();
        }
    }
}
