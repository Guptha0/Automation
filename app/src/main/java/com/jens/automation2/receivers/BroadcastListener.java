package com.jens.automation2.receivers;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import com.jens.automation2.ActivityPermissions;
import com.jens.automation2.AutomationService;
import com.jens.automation2.BridgeSecurityStore;
import com.jens.automation2.HardeningMode;
import com.jens.automation2.Miscellaneous;
import com.jens.automation2.Rule;
import com.jens.automation2.Settings;
import com.jens.automation2.Trigger;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class BroadcastListener extends android.content.BroadcastReceiver implements AutomationListenerInterface
{
    ArrayList<EventOccurrence> broadcastsCollection = new ArrayList<>();
    public static AutomationService automationServiceRef = null;
    private static boolean broadcastReceiverActive = false;
    private static BroadcastListener broadcastReceiverInstance = null;
    private static IntentFilter broadcastIntentFilter = null;
    private static Intent broadcastStatus = null;

    public static BroadcastListener getInstance()
    {
        if(broadcastReceiverInstance == null)
            broadcastReceiverInstance = new BroadcastListener();

        return broadcastReceiverInstance;
    }

    public static class EventOccurrence
    {
        Calendar time;
        String event;

        public EventOccurrence(Calendar time, String event)
        {
            this.time = time;
            this.event = event;
        }
    }

    public static final String EXTRA_EXTERNAL_SECRET = "automation_secret";

    public static boolean isExternalSenderAuthorized(
            boolean featureEnabled,
            HardeningMode mode,
            String expectedSecret,
            String providedSecret,
            String allowedPackagesRaw,
            String senderPackage)
    {
        if (!featureEnabled || (mode != null && !mode.isLaunchOrBroadcastAllowed()))
            return false;
        if (expectedSecret == null || expectedSecret.isEmpty() || providedSecret == null || providedSecret.isEmpty())
            return false;
        boolean secretMatch = MessageDigest.isEqual(
                expectedSecret.getBytes(StandardCharsets.UTF_8),
                providedSecret.getBytes(StandardCharsets.UTF_8));
        if (!secretMatch)
            return false;
        if (allowedPackagesRaw != null && !allowedPackagesRaw.trim().isEmpty() && senderPackage != null && !senderPackage.isEmpty())
        {
            String cleanSender = senderPackage.trim();
            boolean found = false;
            for (String p : allowedPackagesRaw.split("[,\\r\\n]+"))
            {
                if (cleanSender.equals(p.trim()))
                {
                    found = true;
                    break;
                }
            }
            if (!found)
                return false;
        }
        return true;
    }

    @Override
    public void onReceive(Context context, Intent intent)
    {
        if (intent == null || !Settings.allowExternalBroadcastTriggers || !HardeningMode.current().isLaunchOrBroadcastAllowed())
        {
            Miscellaneous.logEvent("w", "BroadcastListener", "Ignored external broadcast while external trigger gate is disabled.", 2);
            return;
        }

        String senderPkg = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        {
            try
            {
                senderPkg = getSentFromPackage();
            }
            catch (Exception ignored) {}
        }

        String expectedSecret = BridgeSecurityStore.getOrCreateExternalTriggerSecret(context);
        String providedSecret = intent.getStringExtra(EXTRA_EXTERNAL_SECRET);
        if (!isExternalSenderAuthorized(
                Settings.allowExternalBroadcastTriggers,
                HardeningMode.current(),
                expectedSecret,
                providedSecret,
                Settings.allowedExternalBroadcastPackages,
                senderPkg))
        {
            Miscellaneous.logEvent("w", "BroadcastListener", "SECURITY: Rejected unauthorized external broadcast attempt.", 1);
            return;
        }

        broadcastsCollection.add(new EventOccurrence(Calendar.getInstance(), intent.getAction()));

        Miscellaneous.logEvent("i", "Broadcast received", "Authorized broadcast " + intent.getAction() + " received.", 4);

        ArrayList<Rule> ruleCandidates = Rule.findRuleCandidates(Trigger.Trigger_Enum.broadcastReceived);
        for(int i=0; i<ruleCandidates.size(); i++)
        {
            if(ruleCandidates.get(i).getsGreenLight(context))
                ruleCandidates.get(i).activate(automationServiceRef, false);
        }
    }

    public ArrayList<EventOccurrence> getBroadcastsCollection()
    {
        return broadcastsCollection;
    }

    public boolean hasBroadcastOccurred(String event)
    {
        for(EventOccurrence eo : broadcastsCollection)
        {
            if(eo.event.equalsIgnoreCase(event))
                return true;
        }

        return false;
    }

    public boolean hasBroadcastOccurredSince(String event, Calendar timeLimit)
    {
        for(EventOccurrence eo : broadcastsCollection)
        {
            if(eo.event.equalsIgnoreCase(event) && (timeLimit == null || eo.time.getTimeInMillis() > timeLimit.getTimeInMillis()))
                return true;
        }

        return false;
    }

    @Override
    public void startListener(AutomationService automationService)
    {
        if (!Settings.allowExternalBroadcastTriggers || !HardeningMode.current().isLaunchOrBroadcastAllowed())
        {
            Miscellaneous.logEvent("i", "BroadcastListener", "External broadcast triggers are disabled by default policy.", 3);
            return;
        }
        if(!broadcastReceiverActive)
        {
            BroadcastListener.automationServiceRef = automationService;

            if(broadcastReceiverInstance == null)
                broadcastReceiverInstance = new BroadcastListener();

            if(broadcastIntentFilter == null)
            {
                broadcastIntentFilter = new IntentFilter();

                List<String> actionList = new ArrayList<>();
                ArrayList<Rule> ruleCandidates = Rule.findRuleCandidates(Trigger.Trigger_Enum.broadcastReceived);
                for(int i=0; i<ruleCandidates.size(); i++)
                {
                    for(Trigger t : ruleCandidates.get(i).getTriggerSet())
                    {
                        if(t.getTriggerType().equals(Trigger.Trigger_Enum.broadcastReceived))
                        {
                            ActivityPermissions.addToArrayListUnique(t.getTriggerParameter2(), actionList);
                        }
                    }
                }

                for(String s : actionList)
                    broadcastIntentFilter.addAction(s);
            }

            try
            {
                if(Build.VERSION.SDK_INT >= 33)
                    broadcastStatus = automationServiceRef.registerReceiver(broadcastReceiverInstance, broadcastIntentFilter, Context.RECEIVER_EXPORTED);
                else
                    broadcastStatus = automationServiceRef.registerReceiver(broadcastReceiverInstance, broadcastIntentFilter);

                broadcastReceiverActive = true;
            }
            catch(Exception e)
            {
                /*
                    We might be confronted with permission issues here.
                 */
                Miscellaneous.logEvent("e", "BroadcastListener", Log.getStackTraceString(e), 1);
                broadcastReceiverActive = false;
            }
        }
    }

    @Override
    public void stopListener(AutomationService automationService)
    {
        if(broadcastReceiverActive)
        {
            if(broadcastReceiverInstance != null)
            {
                automationServiceRef.unregisterReceiver(broadcastReceiverInstance);
                broadcastReceiverInstance = null;
            }

            broadcastReceiverActive = false;
        }
    }

    @Override
    public boolean isListenerRunning()
    {
        return broadcastReceiverActive;
    }

    @Override
    public Trigger.Trigger_Enum[] getMonitoredTrigger()
    {
        return new Trigger.Trigger_Enum[] { Trigger.Trigger_Enum.broadcastReceived };
    }
}