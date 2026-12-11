package com.minimalist.launcher.data.gestures;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class GestureActionTest {

    @Test
    public void unknownOrMissingIdFallsBack() {
        assertEquals(GestureAction.CAMERA, GestureAction.fromId(null, GestureAction.CAMERA));
        assertEquals(GestureAction.CAMERA, GestureAction.fromId("teleport", GestureAction.CAMERA));
    }

    @Test
    public void everyIdRoundTrips() {
        for (GestureAction action : GestureAction.values()) {
            assertEquals(action, GestureAction.fromId(action.id, GestureAction.NONE));
        }
    }

    @Test
    public void preferenceKeysAreUnique() {
        Set<String> keys = new HashSet<>();
        for (Gesture gesture : Gesture.values()) {
            keys.add(gesture.prefKey);
            keys.add(gesture.appPrefKey());
            assertNotEquals(gesture.prefKey, gesture.appPrefKey());
        }
        assertEquals(Gesture.values().length * 2, keys.size());
    }

    @Test
    public void defaultsKeepEarlierSwipes() {
        assertEquals(GestureAction.APP_LIST, Gesture.SWIPE_UP.defaultAction);
        assertEquals(GestureAction.APP_LIST, Gesture.SWIPE_RIGHT.defaultAction);
        assertEquals(GestureAction.CAMERA, Gesture.SWIPE_LEFT.defaultAction);
    }
}
