package com.zarraqai.salati;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import com.zarraqai.salati.core.Schedule;

import java.time.ZonedDateTime;

/**
 * إشعار دائم صامت يظهر على شاشة القفل: الصلاة القادمة وعدّ تنازلي حيّ لأذانها أو لإقامة الحاضرة،
 * ووقت خروج الصلاة القائمة وشريط تقدّمها. في أندرويد 16 يُطلب إبرازه «تحديثًا حيًّا» (Live Update).
 * يُحدَّث مع الويدجتات من {@link WidgetUpdater} عند كل حدّ زمني.
 */
final class LockNotifier {

    static final String CHANNEL = "lock_status";
    static final int ID = 7300;

    // ثوابت أندرويد 16 بأسمائها النصية حتى لا نحتاج رفع compileSdk
    private static final String EXTRA_PROMOTED = "android.requestPromotedOngoing";
    private static final String EXTRA_SHORT_TEXT = "android.shortCriticalText";

    private LockNotifier() {}

    static void update(Context c, Schedule s) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (!Prefs.lockNotif(c)) {
            nm.cancel(ID);
            return;
        }
        ensureChannel(nm);

        String title, text, chip;
        ZonedDateTime target;
        if (s.iqamaActive()) {
            title = "إقامة " + s.previous.name + " " + s.previous.iqama.format(MainActivity.TIME);
            target = s.previous.iqama;
            text = "ثم أذان " + s.next.name + " " + s.next.adhan.format(MainActivity.TIME);
            chip = "إقامة";
        } else {
            title = "أذان " + s.next.name + " " + s.next.adhan.format(MainActivity.TIME);
            target = s.next.adhan;
            if (s.current != null) {
                text = (s.inDarura() ? "ضرورة " + s.current.name + " حتى " : "يخرج " + s.current.name + " ")
                        + s.currentTarget().format(MainActivity.TIME);
            } else {
                text = "لا صلاة قائمة الآن";
            }
            chip = s.next.name;
        }

        Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 9, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Bundle extras = new Bundle();
        extras.putBoolean(EXTRA_PROMOTED, true);
        extras.putCharSequence(EXTRA_SHORT_TEXT, chip);

        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setSubText(Prefs.placeName(c))
                .setWhen(target.toInstant().toEpochMilli())
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(c.getColor(R.color.accent))
                .setContentIntent(pi)
                .addExtras(extras);

        if (s.current != null && !s.iqamaActive()) {
            b.setProgress(1000, (int) (s.currentProgress() * 1000), false);
            String key = Schedule.key(s.current);
            if (!Prefs.isDone(c, key) && Prefs.canMarkDone(c, s.current)) {
                b.addAction(new Notification.Action.Builder(null, "صلّيت ✓",
                        DoneReceiver.pending(c, key, s.current.name, true)).build());
            }
        }

        try {
            nm.notify(ID, b.build());
        } catch (SecurityException ignored) {
            // لا إذن بالإشعارات بعد
        }
    }

    private static void ensureChannel(NotificationManager nm) {
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "شاشة القفل", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("الصلاة القادمة والعدّ التنازلي على شاشة القفل، بلا صوت ولا اهتزاز");
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setShowBadge(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }
}
