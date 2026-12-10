package com.alipaybd.site.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.sync.PaySmsService;

/**
 * Restarts PaySmsService on device boot or app update if the merchant is logged in.
 */
public final class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        try {
            SessionManager sessionManager = new SessionManager(context);
            if (sessionManager.isLoggedIn()) {
                PaySmsService.start(context);
            }
        } catch (Throwable ignored) {
            // Never throw from BroadcastReceiver
        }
    }
}
