package io.github.greenjoshi.spieleinfach.reminder;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.navigation.NavDeepLinkBuilder;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.local.LoanDao;
import io.github.greenjoshi.spieleinfach.domain.LoanWithGame;

/** Plant immer nur die nächste fällige Erinnerung und zeigt fällige an. Alle Methoden blockieren. */
@Singleton
public class LoanReminders {
    private static final String WORK = "loan-reminder";
    private static final String CHANNEL = "loans";
    private static final int NOTIFICATION_ID = 1;
    private final Context context;
    private final LoanDao dao;

    @Inject
    public LoanReminders(@ApplicationContext Context context, LoanDao dao) {
        this.context = context;
        this.dao = dao;
    }

    public static boolean mayNotify(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public void planNext() {
        plan(ExistingWorkPolicy.REPLACE);
    }

    private void plan(ExistingWorkPolicy policy) {
        Long next = dao.nextReminder();
        if (next == null) {
            if (policy == ExistingWorkPolicy.REPLACE) {
                WorkManager.getInstance(context).cancelUniqueWork(WORK);
            }
            return;
        }
        long delay = Math.max(0, next - System.currentTimeMillis());
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy,
                new OneTimeWorkRequest.Builder(ReminderWorker.class)
                        .setInitialDelay(delay, TimeUnit.MILLISECONDS).build());
    }

    /** Ohne Erlaubnis bleibt es beim Hinweis in der App; erneut versucht wird es dann nicht. */
    void showDue() {
        for (LoanWithGame due : dao.findDue(System.currentTimeMillis())) {
            if (mayNotify(context)) {
                show(due);
            }
            dao.markReminded(due.loan.gameId, due.loan.remindAt);
        }
        // Nicht ersetzen: Das würde den gerade laufenden Auftrag abbrechen.
        plan(ExistingWorkPolicy.APPEND_OR_REPLACE);
    }

    public void dismiss(String gameId) {
        NotificationManagerCompat.from(context).cancel(gameId, NOTIFICATION_ID);
    }

    /** Der Name steht nur auf dem entsperrten Gerät in der Mitteilung. */
    @SuppressLint("MissingPermission") // showDue prüft vorher mayNotify
    private void show(LoanWithGame due) {
        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        manager.createNotificationChannel(new NotificationChannelCompat.Builder(CHANNEL,
                NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.lent_games)).build());
        Notification hidden = base().setContentTitle(context.getString(R.string.reminder_public)).build();
        manager.notify(due.loan.gameId, NOTIFICATION_ID, base()
                .setContentTitle(context.getString(R.string.reminder_title, due.game.title))
                .setContentText(context.getString(R.string.reminder_text, due.loan.borrower))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(hidden)
                .setContentIntent(new NavDeepLinkBuilder(context).setGraph(R.navigation.nav_graph)
                        .setDestination(R.id.loansFragment).createPendingIntent())
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build());
    }

    private NotificationCompat.Builder base() {
        return new NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
                .setColor(ContextCompat.getColor(context, R.color.primary));
    }
}
