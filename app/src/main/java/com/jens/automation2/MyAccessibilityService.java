package com.jens.automation2;

import android.accessibilityservice.AccessibilityService;
import android.os.Build;
import android.util.Log;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

public class MyAccessibilityService extends AccessibilityService
{
    static MyAccessibilityService instance;

    public static MyAccessibilityService getInstance()
    {
        if(instance == null)
        {
            instance = new MyAccessibilityService();
        }

        return instance;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent accessibilityEvent)
    {
        // Deliberately ignore all events and never inspect or log window/screen content.
    }

    @Override
    public void onInterrupt()
    {

    }

    @Override
    public void onCreate()
    {
        super.onCreate();
        instance = this;
    }

    @Override
    protected void onServiceConnected()
    {
        super.onServiceConnected();
        if (!Settings.accessibilityFeatureEnabled || !HardeningMode.current().isAccessibilityAllowed())
        {
            Miscellaneous.logEvent("w", "Accessibility service", "Accessibility feature is OFF by default or blocked by HardeningMode.", 2);
            return;
        }
        Miscellaneous.logEvent("i", "Accessibility service", "Service started (minimal screenshot mode).", 4);
    }
}