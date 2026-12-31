package io.github.greenjoshi.spieleinfach.data.sync;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.reminder.LoanReminders;

/** Sicherung als Datei. Den Ort wählt der Nutzer, darum braucht die App keine Speicherberechtigung. */
@Singleton
public class BackupRepository {
    private static final int MAX_BYTES = 40 * 1024 * 1024;
    private final ContentResolver files;
    private final SyncStore store;
    private final LoanReminders reminders;
    private final ExecutorService executor;

    /** Was eine gewählte Datei hinzufügen würde. */
    public static final class Preview {
        private final BackupCodec.Backup backup;
        private final BackupCodec.Plan plan;

        private Preview(BackupCodec.Backup backup, BackupCodec.Plan plan) {
            this.backup = backup;
            this.plan = plan;
        }

        public int games() {
            return BackupCodec.count(plan.records(), SyncRecord.Type.game);
        }

        public boolean isEmpty() {
            return plan.isEmpty();
        }

        public int unusable() {
            return backup.unusable();
        }
    }

    @Inject
    public BackupRepository(@ApplicationContext Context context, SyncStore store, LoanReminders reminders,
                            ExecutorService executor) {
        files = context.getContentResolver();
        this.store = store;
        this.reminders = reminders;
        this.executor = executor;
    }

    /** onDone bekommt false, wenn die Datei nicht geschrieben werden konnte. */
    public void export(Uri file, Consumer<Boolean> onDone) {
        executor.execute(() -> {
            byte[] content = store.backup(System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8);
            boolean written = false;
            // "wt": Eine längere alte Datei darf keinen Rest hinterlassen.
            try (OutputStream out = files.openOutputStream(file, "wt")) {
                if (out != null) {
                    out.write(content);
                    written = true;
                }
            } catch (IOException | RuntimeException e) {
                written = false; // Andere Apps stellen die Datei bereit und werfen auch Laufzeitfehler.
            }
            onDone.accept(written);
        });
    }

    /** onRead bekommt null, wenn die Datei keine lesbare Sicherung ist. */
    public void read(Uri file, Consumer<Preview> onRead) {
        executor.execute(() -> onRead.accept(preview(file)));
    }

    public void add(Preview preview, Runnable onDone) {
        executor.execute(() -> {
            store.addMissing(preview.backup, System.currentTimeMillis());
            reminders.planNext();
            onDone.run();
        });
    }

    @Nullable
    private Preview preview(Uri file) {
        BackupCodec.Backup backup;
        try (InputStream in = files.openInputStream(file)) {
            if (in == null) {
                return null;
            }
            backup = BackupCodec.read(readLimited(in));
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return new Preview(backup, store.plan(backup));
    }

    /** Die Größenangabe des Anbieters ist nicht verlässlich, deshalb zählt nur, was ankommt. */
    private static String readLimited(InputStream in) throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int read = in.read(buffer); read != -1; read = in.read(buffer)) {
            content.write(buffer, 0, read);
            if (content.size() > MAX_BYTES) {
                throw new IOException("Zu groß");
            }
        }
        return content.toString("UTF-8");
    }
}
