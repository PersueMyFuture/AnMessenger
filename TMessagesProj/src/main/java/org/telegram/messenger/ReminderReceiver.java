package org.telegram.messenger;

import android.app.NotificationChannel;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import org.telegram.ui.LaunchActivity;

public class ReminderReceiver extends BroadcastReceiver {

    static final String CHANNEL_ID = "reminders_v3";

    public static void ensureNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        final NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager == null) {
            return;
        }
        final NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "定时提醒", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("消息定时提醒");
        channel.enableLights(true);
        channel.enableVibration(true);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
        channel.setBypassDnd(true);
        channel.setImportance(NotificationManager.IMPORTANCE_HIGH);
        notificationManager.createNotificationChannel(channel);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !MessageReminder.ACTION_REMIND.equals(intent.getAction())) {
            return;
        }
        final int account = intent.getIntExtra("account", 0);
        final long dialogId = intent.getLongExtra("dialog", 0);
        final int messageId = intent.getIntExtra("message", 0);
        final String text = intent.getStringExtra("text");
        MessageReminder.removeFired(context, account, dialogId, messageId);

        ensureNotificationChannel(context);

        final Intent open = new Intent(context, LaunchActivity.class);
        open.setAction("com.tmessages.openchat" + Math.random() + Integer.MAX_VALUE);
        open.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (dialogId > 0) {
            open.putExtra("userId", dialogId);
            open.putExtra("message_id", messageId);
        } else if (dialogId < 0) {
            open.putExtra("chatId", -dialogId);
            open.putExtra("message_id", messageId);
        }
        open.putExtra("currentAccount", account);
        final PendingIntent contentIntent = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT);

        final NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.notification)
                .setContentTitle("定时提醒")
                .setContentText(text == null || text.isEmpty() ? "点击查看消息" : text.replace("\n", " "))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text == null || text.isEmpty() ? "点击查看消息" : text))
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setVibrate(new long[]{0, 250, 150, 250})
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setFullScreenIntent(contentIntent, true)
                .setOnlyAlertOnce(false);

        try {
            NotificationManagerCompat.from(context).notify(("reminder:" + dialogId + ":" + messageId).hashCode(), builder.build());
        } catch (SecurityException e) {
            FileLog.e(e);
        }
    }
}
