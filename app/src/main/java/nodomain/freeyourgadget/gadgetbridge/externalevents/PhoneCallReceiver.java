/*  Copyright (C) 2015-2024 Andreas Böhler, Andreas Shimokawa, Carsten
    Pfeiffer, Daniele Gobbetti, Johannes Tysiak, José Rebelo, mvn23, Normano64,
    Taavi Eomäe

    This file is part of Gadgetbridge.

    Gadgetbridge is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Gadgetbridge is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
package nodomain.freeyourgadget.gadgetbridge.externalevents;

import android.app.NotificationManager;
import android.app.NotificationManager.Policy;
import android.app.Service;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.content.ContextCompat;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.telephony.TelephonyManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import nodomain.freeyourgadget.gadgetbridge.GBApplication;
import nodomain.freeyourgadget.gadgetbridge.BuildConfig;
import nodomain.freeyourgadget.gadgetbridge.R;
import nodomain.freeyourgadget.gadgetbridge.model.CallSpec;
import nodomain.freeyourgadget.gadgetbridge.util.Prefs;


public class PhoneCallReceiver extends BroadcastReceiver {
    private static final Logger LOG = LoggerFactory.getLogger(PhoneCallReceiver.class);

    private static int mLastState = TelephonyManager.CALL_STATE_IDLE;
    private static String mSavedNumber;
    private boolean mRestoreMutedCall = false;
    private int mLastRingerMode;

    private final Handler delayHandler = new Handler(Looper.getMainLooper());

    @Override
    public void onReceive(Context context, Intent intent) {
        LOG.debug("Got phone call intent: {}", intent.getAction());

        TelephonyManager tm = (TelephonyManager) context.getSystemService(Service.TELEPHONY_SERVICE);
        if ("android.intent.action.NEW_OUTGOING_CALL".equals(intent.getAction())) {
            mSavedNumber = intent.getExtras().getString("android.intent.extra.PHONE_NUMBER");
        } else if ("nodomain.freeyourgadget.gadgetbridge.MUTE_CALL".equals(intent.getAction())) {
            // Handle the mute request only if the phone is currently ringing
            if (mLastState != TelephonyManager.CALL_STATE_RINGING) {
                LOG.warn("Last state was not ringing ({}), ignoring mute", mLastState);
                return;
            }

            AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            mLastRingerMode = audioManager.getRingerMode();
            try {
                audioManager.setRingerMode(AudioManager.RINGER_MODE_SILENT);
            } catch (SecurityException e) {
                LOG.error("SecurityException when trying to set ringer (no permission granted :/ ?), not setting it then.");
            }
            mRestoreMutedCall = true;
        } else if (BuildConfig.OPENBAND && TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
                unscheduleAllOnSetCallState();
                return;
            }
            // PHONE_STATE still reports state when the number is hidden or READ_CALL_LOG is denied.
            String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
            int callState;
            if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) callState = TelephonyManager.CALL_STATE_RINGING;
            else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) callState = TelephonyManager.CALL_STATE_OFFHOOK;
            else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) callState = TelephonyManager.CALL_STATE_IDLE;
            else return;
            onCallStateChanged(context, callState, intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER));
        } else {
            if (intent.hasExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)) {
                String number = intent.getExtras().getString(TelephonyManager.EXTRA_INCOMING_NUMBER);
                int state = tm.getCallState();
                onCallStateChanged(context, state, number);
            }
        }
    }

    public void onCallStateChanged(Context context, int state, String number) {
        boolean callerUpdated = BuildConfig.OPENBAND && state == TelephonyManager.CALL_STATE_RINGING &&
                number != null && !number.isEmpty() && !number.equals(mSavedNumber);
        if (mLastState == state && !callerUpdated) {
            LOG.debug("Call state changed to same state {}, ignoring", state);
            return;
        }

        LOG.info("Call state changed to {}", state);

        int callCommand = CallSpec.CALL_UNDEFINED;
        switch (state) {
            case TelephonyManager.CALL_STATE_RINGING:
                if (!BuildConfig.OPENBAND || mLastState != state || number != null) mSavedNumber = number;
                callCommand = CallSpec.CALL_INCOMING;
                break;
            case TelephonyManager.CALL_STATE_OFFHOOK:
                if (mLastState == TelephonyManager.CALL_STATE_RINGING) {
                    callCommand = CallSpec.CALL_START;
                } else {
                    callCommand = CallSpec.CALL_OUTGOING;
                    mSavedNumber = number;
                }
                break;
            case TelephonyManager.CALL_STATE_IDLE:
                if (mLastState == TelephonyManager.CALL_STATE_RINGING) {
                    //missed call would be correct here
                    callCommand = CallSpec.CALL_END;
                } else {
                    callCommand = CallSpec.CALL_END;
                }
                if (mRestoreMutedCall) {
                    mRestoreMutedCall = false;
                    AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                    try {
                        audioManager.setRingerMode(mLastRingerMode);
                    } catch (SecurityException e) {
                        LOG.warn("Cannot restore the phone ringer mode", e);
                    }
                }
                break;
        }
        if (callCommand != CallSpec.CALL_UNDEFINED) {
            boolean ending = callCommand == CallSpec.CALL_END || callCommand == CallSpec.CALL_START;
            if (BuildConfig.OPENBAND) {
                mLastState = state;
                if (ending || callerUpdated) unscheduleAllOnSetCallState();
            }
            Prefs prefs = GBApplication.getPrefs();
            if ("never".equals(prefs.getString("notification_mode_calls", "always")) && !(BuildConfig.OPENBAND && ending)) {
                return;
            }
            int dndSuppressed = 0;
            switch (GBApplication.getGrantedInterruptionFilter()) {
                case NotificationManager.INTERRUPTION_FILTER_ALL:
                    break;
                case NotificationManager.INTERRUPTION_FILTER_ALARMS:
                case NotificationManager.INTERRUPTION_FILTER_NONE:
                    dndSuppressed = 1;
                    break;
                case NotificationManager.INTERRUPTION_FILTER_PRIORITY:
                    if (GBApplication.isPriorityNumber(Policy.PRIORITY_CATEGORY_CALLS, mSavedNumber)) {
                        break;
                    }
                    // FIXME: Handle Repeat callers if it is enabled in Do Not Disturb
                    dndSuppressed = 1;
            }
            if (prefs.getBoolean("notification_filter", false) && dndSuppressed == 1 && !(BuildConfig.OPENBAND && ending)) {
                return;
            }
            CallSpec callSpec = new CallSpec();
            callSpec.setNumber(mSavedNumber);
            if (BuildConfig.OPENBAND && (mSavedNumber == null || mSavedNumber.isEmpty())) {
                callSpec.setNumber("");
                callSpec.setName(context.getString(R.string.daytess_incoming_call));
            }
            callSpec.setCommand(callCommand);
            callSpec.setDndSuppressed(dndSuppressed);

            int callDelay = prefs.getInt("notification_delay_calls", 0);
            if (callCommand == CallSpec.CALL_INCOMING) {
                // Delay incoming call notifications by a configurable number of seconds
                if (callDelay <= 0) {
                    GBApplication.deviceService().onSetCallState(callSpec);
                } else {
                    scheduleOnSetCallState(callSpec, callDelay);
                }
            } else {
                if (callCommand == CallSpec.CALL_START || callCommand == CallSpec.CALL_END) {
                    // Call started or ended, unschedule any outstanding notifications
                    unscheduleAllOnSetCallState();
                }

                // propagate the event to the device
                GBApplication.deviceService().onSetCallState(callSpec);
            }
        }
        mLastState = state;
    }

    private void scheduleOnSetCallState(final CallSpec callSpec, final int delaySeconds) {
        if (nodomain.freeyourgadget.gadgetbridge.util.DaytessNotificationQuietHours.isActive(GBApplication.getContext())) return;
        final Runnable runnable = new Runnable() {
            @Override public void run() {
                if (BuildConfig.OPENBAND && (mLastState != TelephonyManager.CALL_STATE_RINGING ||
                        "never".equals(GBApplication.getPrefs().getString("notification_mode_calls", "always")) ||
                        ContextCompat.checkSelfPermission(GBApplication.getContext(), Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)) return;
                GBApplication.deviceService().onSetCallState(callSpec);
            }
        };

        delayHandler.postDelayed(runnable, delaySeconds * 1000);
    }

    private void unscheduleAllOnSetCallState() {
        delayHandler.removeCallbacksAndMessages(null);
    }
}
