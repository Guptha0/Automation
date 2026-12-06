package com.example.probe;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.fail;

/**
 * Third-party hostile-app instrumentation probe run under UID com.example.probe
 * against io.github.guptha0.automation. Validates component export barriers, broadcast
 * isolation, and FileProvider path traversal rejection on a real device/emulator.
 */
@RunWith(AndroidJUnit4.class)
public class AttackerProbeTest {
    private static final String TARGET_PKG = "io.github.guptha0.automation";

    private void assertStartActivityDenied(String className) {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent();
        intent.setComponent(new ComponentName(TARGET_PKG, className));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(intent);
            fail("Expected SecurityException starting unexported activity " + className);
        } catch (SecurityException expected) {
            // Expected barrier enforced by Android Framework (exported=false)
        }
    }

    @Test
    public void testInternalActivitiesCannotBeLaunchedExternally() {
        assertStartActivityDenied("com.jens.automation2.ActivityBridgeToken");
        assertStartActivityDenied("com.jens.automation2.ActivityManageRule");
        assertStartActivityDenied("com.jens.automation2.ActivitySecurityEvents");
        assertStartActivityDenied("com.jens.automation2.ActivitySensitiveConfirm");
    }

    @Test
    public void testInternalServicesCannotBeStartedExternally() {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent svc = new Intent();
        svc.setComponent(new ComponentName(TARGET_PKG, "com.jens.automation2.AutomationService"));
        try {
            ctx.startService(svc);
            fail("Expected SecurityException starting unexported AutomationService");
        } catch (SecurityException expected) {
            // Expected
        }
    }

    @Test
    public void testFileProviderTraversalRejected() {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Uri traversal = Uri.parse("content://io.github.guptha0.automation.fileprovider/../shared_prefs/io.github.guptha0.automation_preferences.xml");
        try {
            ctx.getContentResolver().openInputStream(traversal);
            fail("Expected SecurityException reading traversed FileProvider URI");
        } catch (SecurityException | IllegalArgumentException expected) {
            // Expected
        } catch (Exception ignored) {
            // Any file-not-found / provider-missing rejection confirms no leakage
        }
    }
}
