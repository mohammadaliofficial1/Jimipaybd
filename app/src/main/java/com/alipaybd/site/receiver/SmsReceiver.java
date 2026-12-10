package com.alipaybd.site.receiver;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.os.Build;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.alipaybd.site.AliPayApplication;
import com.alipaybd.site.R;
import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.data.MessageDao;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.sync.QueueProcessor;
import com.alipaybd.site.ui.MainActivity;
import com.alipaybd.site.util.PaymentMethods;
import com.alipaybd.site.util.Permissions;
import com.alipaybd.site.util.SmsParser;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Captures every incoming SMS (priority 999), concatenates multipart PDUs, stores every message
 * locally, auto-detects known payment methods, shows heads-up notifications ONLY for known
 * methods, and queues every row (known or unknown) for /api/add-data upload.
 */
public final class SmsReceiver extends BroadcastReceiver {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
            return;
        }

        final PendingResult pendingResult = goAsync();
        final Context appContext = context.getApplicationContext();

        EXECUTOR.execute(() -> {
            try {
                handleIncomingSms(appContext, intent);
            } catch (Throwable ignored) {
                // Never crash from BroadcastReceiver
            } finally {
                try {
                    pendingResult.finish();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private void handleIncomingSms(@NonNull Context context, @NonNull Intent intent) {
        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (messages == null || messages.length == 0) {
            return;
        }

        String sender = "";
        StringBuilder fullBody = new StringBuilder();
        for (SmsMessage sms : messages) {
            if (sms == null) {
                continue;
            }
            if (sender.isEmpty()) {
                String origin = sms.getDisplayOriginatingAddress();
                if (origin == null || origin.trim().isEmpty()) {
                    origin = sms.getOriginatingAddress();
                }
                if (origin != null) {
                    sender = origin.trim();
                }
            }
            String part = sms.getDisplayMessageBody();
            if (part == null) {
                part = sms.getMessageBody();
            }
            if (part != null) {
                fullBody.append(part);
            }
        }

        String rawBody = fullBody.toString();
        if (sender.isEmpty() && rawBody.trim().isEmpty()) {
            return;
        }

        PaymentMethods.MethodInfo detected = PaymentMethods.detectFromSender(sender);
        boolean isKnownMethod = detected != null;
        String methodLabel = isKnownMethod ? detected.label : PaymentMethods.METHOD_UNKNOWN;

        SmsParser.ParsedSms parsed = SmsParser.parse(rawBody);

        MessageModel model = new MessageModel();
        model.sender = sender;
        model.body = rawBody;
        model.status = MessageModel.STATUS_PENDING;
        model.method = methodLabel;
        model.isKnownMethod = isKnownMethod;
        model.trxId = parsed.trxId;
        model.amount = parsed.amount;
        model.source = MessageModel.SOURCE_SMS;
        model.phone = parsed.phone;
        model.syncStatus = MessageModel.SYNC_NOT_SENT;
        model.attempts = 0;
        model.createdAt = System.currentTimeMillis();

        MessageDao dao = new MessageDao(context);
        long insertedId = dao.insertSmsIfNotDuplicate(model);
        if (insertedId <= 0) {
            return;
        }

        if (isKnownMethod) {
            showPaymentHeadsUpNotification(context, model, insertedId);
            Intent updateIntent = new Intent(QueueProcessor.ACTION_DATA_UPDATED);
            updateIntent.setPackage(context.getPackageName());
            context.sendBroadcast(updateIntent);
        }

        SessionManager sessionManager = new SessionManager(context);
        if (sessionManager.isLoggedIn()) {
            QueueProcessor.getInstance(context).processQueueAsync(false);
        }
    }

    private void showPaymentHeadsUpNotification(
            @NonNull Context context,
            @NonNull MessageModel model,
            long rowId
    ) {
        if (!Permissions.hasNotificationPermission(context)) {
            return;
        }
        try {
            SessionManager sm = new SessionManager(context);
            Intent tapIntent = new Intent(context, MainActivity.class);
            tapIntent.putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_MESSAGES);
            tapIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getActivity(context, (int) (rowId % 10000), tapIntent, flags);

            String amountText = model.amount > 0 ? SmsParser.formatAmount(model.amount) + " via " : "";
            String title = amountText + model.method + " Payment Received";
            String content = model.trxId.isEmpty() ? model.body : "TrxID: " + model.trxId + " • " + model.body;

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, AliPayApplication.CHANNEL_PAYMENT)
                    .setSmallIcon(R.drawable.ic_notification_status)
                    .setContentTitle(title)
                    .setContentText(content)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(model.body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setAutoCancel(true)
                    .setContentIntent(pi);

            if (sm.isSoundEnabled()) {
                builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
            } else {
                builder.setSilent(true);
            }

            NotificationManagerCompat.from(context).notify((int) (2000 + (rowId % 5000)), builder.build());
        } catch (SecurityException ignored) {
        } catch (Throwable ignored) {
        }
    }
}
