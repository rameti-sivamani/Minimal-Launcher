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
import android.os.SystemClock;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.minimalist.launcher.ui.launcher.LauncherActivity;
import com.minimalist.launcher.utils.FavoritesHelper;
import java.util.Collections;
import org.hamcrest.Matcher;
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

    // The drawer filters on its own executor. Wait for both the adapter and its empty state.
    private void awaitDrawerRows(boolean expectEmpty) {
        onView(withId(R.id.app_list_root)).perform(new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public String getDescription() {
                return expectEmpty ? "wait for the empty app list" : "wait for visible app rows";
            }

            @Override
            public void perform(UiController controller, View root) {
                RecyclerView list = root.findViewById(R.id.apps_recycler_view);
                View emptyState = root.findViewById(R.id.empty_state_text);
                long deadline = SystemClock.uptimeMillis() + 10_000;
                do {
                    int count = list.getAdapter().getItemCount();
                    if (expectEmpty ? count == 0 && emptyState.isShown()
                            : count > 0 && list.getChildCount() > 0 && !emptyState.isShown()) {
                        return;
                    }
                    controller.loopMainThreadForAtLeast(25);
                } while (SystemClock.uptimeMillis() < deadline);
                throw new AssertionError(getDescription() + "; adapter rows: "
                        + list.getAdapter().getItemCount() + ", empty state visible: " + emptyState.isShown());
            }
        });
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
    public void unmatchedSearchClearsDrawerAndClearingQueryRestoresApps() {
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            onView(withId(R.id.all_apps_button)).perform(click());
            awaitDrawerRows(false);
            onView(withId(androidx.appcompat.R.id.search_src_text))
                    .perform(replaceText("nonexistent-qa-package"), closeSoftKeyboard());
            awaitDrawerRows(true);
            onView(withId(androidx.appcompat.R.id.search_src_text)).perform(replaceText(""), closeSoftKeyboard());
            awaitDrawerRows(false);
            pressBack();
            onView(withId(R.id.all_apps_button)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void activeSessionWithNoAllowedAppsEmptiesTheDrawer() {
        FavoritesHelper favorites = new FavoritesHelper(ApplicationProvider.getApplicationContext());
        favorites.applyDefaultsOnce(Collections.emptyList());
        favorites.clearAll();
        try (ActivityScenario<LauncherActivity> home = ActivityScenario.launch(LauncherActivity.class)) {
            onView(withId(R.id.all_apps_button)).perform(click());
            awaitDrawerRows(false);
            onView(withId(androidx.appcompat.R.id.search_src_text)).perform(closeSoftKeyboard());
            pressBack();
            onView(withId(R.id.lock_in_button)).perform(click());
            onView(withId(R.id.apps_summary)).check(matches(withText(R.string.lock_in_no_apps)));
            onView(withId(R.id.start_button)).perform(click());
            onView(withId(R.id.session_label)).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.all_apps_button)).perform(click());
            awaitDrawerRows(true);
        }
    }
}
