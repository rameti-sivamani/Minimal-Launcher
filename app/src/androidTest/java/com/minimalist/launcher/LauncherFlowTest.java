package com.minimalist.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withHint;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.minimalist.launcher.ui.launcher.LauncherActivity;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class LauncherFlowTest {
    @Before
    public void prepareReturningUser() {
        Context context = ApplicationProvider.getApplicationContext();
        context.getSharedPreferences("lock_in_prefs", Context.MODE_PRIVATE).edit().clear().commit();
        context.getSharedPreferences("launcher_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("onboarding_done", true).putBoolean("was_default_launcher", false).commit();
    }

    private void enterIntention(String text, int button) {
        onView(withId(R.id.intention_text)).perform(click());
        onView(withHint(R.string.intention_hint)).perform(replaceText(text), closeSoftKeyboard());
        onView(withText(button)).perform(click());
    }

    @Test
    public void savedIntentionSurvivesRecreationAndCancelledEdit() {
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            enterIntention("  Read today  ", R.string.save);
            home.recreate();
            onView(withId(R.id.intention_text)).check(matches(withText("Read today")));
            enterIntention("Discard this", R.string.cancel);
            onView(withId(R.id.intention_text)).check(matches(withText("Read today")));
            enterIntention("   ", R.string.save);
            onView(withId(R.id.intention_text)).check(matches(withText(R.string.intention_prompt)));
        }
    }

    @Test
    public void activeFocusSessionReopensFromHome() {
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            onView(withId(R.id.lock_in_button)).perform(click());
            onView(withId(R.id.label_input)).perform(replaceText("Read"), closeSoftKeyboard());
            onView(withId(R.id.start_button)).perform(click());
            onView(withId(R.id.session_label)).check(matches(withText("Read")));
            pressBack();
            onView(withId(R.id.lock_in_button)).perform(click());
            onView(withId(R.id.session_label)).check(matches(withText("Read")));
        }
    }

    @Test
    public void appDrawerOpensFromHomeAndBackReturnsHome() {
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            onView(withId(R.id.all_apps_button)).perform(click());
            onView(withId(androidx.appcompat.R.id.search_src_text))
                    .perform(replaceText("nonexistent-qa-package"), closeSoftKeyboard());
            onView(withId(R.id.app_list_root)).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.all_apps_button)).check(matches(isDisplayed()));
        }
    }
}
