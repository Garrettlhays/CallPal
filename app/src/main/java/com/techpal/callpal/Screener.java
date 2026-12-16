package com.techpal.callpal;

import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telecom.TelecomManager;

import com.techpal.callpal.core.Entry;
import com.techpal.callpal.core.Numbers;
import com.techpal.callpal.core.Screen;

/**
 * Android hands every incoming call from a number that is not in your contacts to this service,
 * once CallPal is your caller ID and spam app. It must answer within a few seconds, so it only
 * reads the rules and the log already in memory. Nothing leaves the phone.
 */
public final class Screener extends CallScreeningService {
    @Override
    public void onScreenCall(Call.Details d) {
        CallResponse.Builder answer = new CallResponse.Builder();
        if (d.getCallDirection() != Call.Details.DIRECTION_INCOMING) {
            respondToCall(d, answer.build());
            return;
        }
        long now = System.currentTimeMillis();
        String number = d.getHandle() == null ? "" : Numbers.normalize(d.getHandle().getSchemeSpecificPart());
        boolean hidden = d.getHandlePresentation() != TelecomManager.PRESENTATION_ALLOWED;
        Store store = Store.get(this);
        Screen.Decision x;
        try {
            synchronized (store) {
                x = Screen.decide(store.rules(), number, hidden, d.getCallerNumberVerificationStatus(), store.log(), now);
            }
        } catch (RuntimeException e) {
            // If anything goes wrong, the call rings as normal.
            respondToCall(d, answer.build());
            return;
        }
        if (x.action == Screen.Action.BLOCK) {
            // Hung up as if you had declined it. It still shows in your phone's call history.
            answer.setDisallowCall(true).setRejectCall(true).setSkipNotification(true);
        } else if (x.action == Screen.Action.SILENCE) {
            // Rings without sound, so the caller can still leave a voicemail.
            answer.setSilenceCall(true);
        }
        respondToCall(d, answer.build());
        if (!"off".equals(x.reason)) store.add(new Entry(now, hidden ? "" : number, x.action, x.reason));
    }
}
