package com.minimalist.launcher.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.view.ContextThemeWrapper;

import com.minimalist.launcher.R;

/**
 * Visual styles and accent colours.
 *
 * Styles: Aura (bold, dark, one bright accent), Mono (black, serif clock, typewriter
 * names), Paper (warm off-white, serif) and Auto (Aura at night, Paper by day).
 * Every screen reads its colours and typefaces from here and re-applies them in onResume.
 */
public class ThemeManager {

    public static final int STYLE_AURA = 0;
    public static final int STYLE_MONO = 1;
    public static final int STYLE_PAPER = 2;
    public static final int STYLE_AUTO = 3;

    private static final String PREFS_NAME = "theme_prefs";
    private static final String KEY_STYLE = "style";
    private static final String KEY_ACCENT = "accent_index";
    // v1 key: 0 OLED black, 1 dark gray, 2 light, 3 auto
    private static final String KEY_LEGACY_THEME = "selected_theme";

    private static final int[] DARK_ACCENTS = { R.color.lime, R.color.tangerine, R.color.sky, R.color.orchid };
    private static final int[] PAPER_ACCENTS = { R.color.rust, R.color.forest, R.color.ink, R.color.plum };
    private static final int[] DARK_DIALOG_ACCENTS = { R.style.LauncherDialogAccent_Lime, R.style.LauncherDialogAccent_Tangerine,
            R.style.LauncherDialogAccent_Sky, R.style.LauncherDialogAccent_Orchid };
    private static final int[] PAPER_DIALOG_ACCENTS = { R.style.LauncherDialogAccent_Rust, R.style.LauncherDialogAccent_Forest,
            R.style.LauncherDialogAccent_Ink, R.style.LauncherDialogAccent_Plum };

    private final SharedPreferences prefs;
    private final Context context;

    public ThemeManager(Context context) {
        this.context = context;
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------------
    // Settings
    // ---------------------------------------------------------------------

    /** The chosen style (may be STYLE_AUTO) */
    public int getCurrentTheme() {
        if (!prefs.contains(KEY_STYLE) && prefs.contains(KEY_LEGACY_THEME)) {
            // Keep the look people already chose in v1
            int legacy = prefs.getInt(KEY_LEGACY_THEME, 0);
            int style = legacy == 2 ? STYLE_PAPER : legacy == 3 ? STYLE_AUTO : STYLE_MONO;
            prefs.edit().putInt(KEY_STYLE, style).apply();
            return style;
        }
        return prefs.getInt(KEY_STYLE, STYLE_AURA);
    }

    public void setTheme(int style) {
        prefs.edit().putInt(KEY_STYLE, style).apply();
    }

    public int getAccentIndex() {
        int index = prefs.getInt(KEY_ACCENT, 0);
        return index >= 0 && index < DARK_ACCENTS.length ? index : 0;
    }

    public void setAccentIndex(int index) {
        prefs.edit().putInt(KEY_ACCENT, index).apply();
    }

    /** The four accent choices for the style in effect now */
    public int[] getAccentOptions() {
        int[] colors = new int[DARK_ACCENTS.length];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = accentColorAt(i);
        }
        return colors;
    }

    /** The style in effect right now (resolves Auto) */
    public int getEffectiveTheme() {
        int style = getCurrentTheme();
        if (style == STYLE_AUTO) {
            int nightMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return nightMode == Configuration.UI_MODE_NIGHT_YES ? STYLE_AURA : STYLE_PAPER;
        }
        return style;
    }

    /** Changes whenever anything visual changes; screens compare it to skip re-styling */
    public String getSignature() {
        return getEffectiveTheme() + ":" + getAccentIndex();
    }

    // ---------------------------------------------------------------------
    // Colours
    // ---------------------------------------------------------------------

    public boolean isDarkTheme() {
        return getEffectiveTheme() != STYLE_PAPER;
    }

    public int getBackgroundColor() {
        switch (getEffectiveTheme()) {
            case STYLE_PAPER:
                return context.getColor(R.color.paper_background);
            case STYLE_MONO:
                return context.getColor(R.color.mono_background);
            default:
                return context.getColor(R.color.aura_background);
        }
    }

    /** Cards and pills */
    public int getSurfaceColor() {
        switch (getEffectiveTheme()) {
            case STYLE_PAPER:
                return context.getColor(R.color.paper_surface);
            case STYLE_MONO:
                return context.getColor(R.color.mono_surface);
            default:
                return context.getColor(R.color.aura_surface);
        }
    }

    public int getTextColor() {
        return getEffectiveTheme() == STYLE_PAPER ? context.getColor(R.color.paper_text) : context.getColor(R.color.dark_text);
    }

    public int getSecondaryTextColor() {
        switch (getEffectiveTheme()) {
            case STYLE_PAPER:
                return context.getColor(R.color.paper_secondary);
            case STYLE_MONO:
                return context.getColor(R.color.mono_secondary);
            default:
                return context.getColor(R.color.aura_secondary);
        }
    }

    public int getAccentColor() {
        return accentColorAt(getAccentIndex());
    }

    private int accentColorAt(int index) {
        int style = getEffectiveTheme();
        if (style == STYLE_PAPER) {
            return context.getColor(PAPER_ACCENTS[index]);
        }
        if (style == STYLE_MONO && index == 0) {
            return context.getColor(R.color.chalk); // Mono stays monochrome unless a colour is picked
        }
        return context.getColor(DARK_ACCENTS[index]);
    }

    /** Text drawn on top of the accent colour */
    public int getOnAccentColor() {
        return getEffectiveTheme() == STYLE_PAPER ? context.getColor(R.color.white) : context.getColor(R.color.aura_background);
    }

    /** Give Material and platform dialogs the same surface, text and accent as the launching screen. */
    public Context dialogContext() {
        int style = getEffectiveTheme();
        int base = R.style.LauncherDialogAura;
        int accent = DARK_DIALOG_ACCENTS[getAccentIndex()];
        if (style == STYLE_PAPER) {
            base = R.style.LauncherDialogPaper;
            accent = PAPER_DIALOG_ACCENTS[getAccentIndex()];
        } else if (style == STYLE_MONO) {
            base = R.style.LauncherDialogMono;
            if (getAccentIndex() == 0) {
                accent = R.style.LauncherDialogAccent_Chalk;
            }
        }
        ContextThemeWrapper wrapper = new ContextThemeWrapper(context, base);
        wrapper.getTheme().applyStyle(accent, true);
        return wrapper;
    }

    // ---------------------------------------------------------------------
    // Type (system fonts only: nothing is downloaded)
    // ---------------------------------------------------------------------

    public Typeface getClockTypeface() {
        switch (getEffectiveTheme()) {
            case STYLE_PAPER:
            case STYLE_MONO:
                return Typeface.create("serif", Typeface.NORMAL);
            default:
                return Typeface.create("sans-serif-light", Typeface.NORMAL);
        }
    }

    public Typeface getBodyTypeface() {
        switch (getEffectiveTheme()) {
            case STYLE_MONO:
                return Typeface.MONOSPACE;
            case STYLE_PAPER:
                return Typeface.create("sans-serif", Typeface.NORMAL);
            default:
                return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        }
    }

    /** Clock letter spacing in em */
    public float getClockLetterSpacing() {
        return getEffectiveTheme() == STYLE_AURA ? -0.05f : -0.02f;
    }

    /** Mono shows app names in lower case */
    public boolean useLowercaseNames() {
        return getEffectiveTheme() == STYLE_MONO;
    }

    public String getThemeName(int style) {
        String[] names = context.getResources().getStringArray(R.array.themes);
        return style >= 0 && style < names.length ? names[style] : names[STYLE_AURA];
    }

    public String[] getAccentNames() {
        int style = getEffectiveTheme();
        String[] names = context.getResources().getStringArray(
                style == STYLE_PAPER ? R.array.accents_paper : R.array.accents_dark);
        if (style == STYLE_MONO) {
            names[0] = context.getString(R.string.accent_chalk);
        }
        return names;
    }

    public String getAccentName(int index) {
        String[] names = getAccentNames();
        return index >= 0 && index < names.length ? names[index] : names[0];
    }
}
