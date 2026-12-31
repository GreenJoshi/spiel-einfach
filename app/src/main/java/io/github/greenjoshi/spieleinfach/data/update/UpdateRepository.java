package io.github.greenjoshi.spieleinfach.data.update;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.core.content.pm.PackageInfoCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.BuildConfig;
import io.github.greenjoshi.spieleinfach.data.remote.HttpFetcher;
import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Sucht und lädt neue App-Versionen auf GitHub, ohne Konto und unabhängig vom Familienserver. Installiert werden
 * sie von Android, das nachfragt und nur eine APK mit derselben Unterschrift wie die installierte annimmt.
 */
@Singleton
public class UpdateRepository {
    /** Hier legt tools/release.sh --github die Dateien ab. */
    private static final String RELEASES = "https://github.com/" + BuildConfig.UPDATE_REPOSITORY + "/releases";
    private static final long MAX_INFO_BYTES = 100_000;
    private static final long CHECK_EVERY_MS = 24L * 60 * 60 * 1000;
    private final Context context;
    private final OkHttpClient client;
    private final HttpFetcher http;
    private final SharedPreferences preferences;
    private final MutableLiveData<AppUpdate> available;
    private final ExecutorService executor;
    private final MutableLiveData<Boolean> noticeClosed = new MutableLiveData<>(false);

    @Inject
    public UpdateRepository(@ApplicationContext Context context, OkHttpClient client, HttpFetcher http,
                            ExecutorService executor) {
        this.context = context;
        // Die App ist groß, deshalb gilt die Zeitgrenze hier nur für Pausen in der Übertragung.
        this.client = client.newBuilder().callTimeout(0, TimeUnit.SECONDS).build();
        this.http = http;
        this.executor = executor;
        preferences = context.getSharedPreferences("updates", Context.MODE_PRIVATE);
        available = new MutableLiveData<>(newer(preferences.getString("latest", "")));
    }

    /** null, wenn diese Version die neueste ist. */
    public LiveData<AppUpdate> getAvailable() {
        return available;
    }

    @Nullable
    private static AppUpdate newer(String json) {
        AppUpdate update = AppUpdate.parse(json);
        return update != null && update.versionCode() > BuildConfig.VERSION_CODE ? update : null;
    }

    /** Höchstens einmal am Tag; ohne Netz geht es beim nächsten Öffnen der App weiter. */
    public void checkDaily() {
        long age = System.currentTimeMillis() - preferences.getLong("checkedAt", 0);
        if (age < 0 || age > CHECK_EVERY_MS) {
            check(found -> { }, error -> Log.i("UpdateRepository", error));
        }
    }

    /** Die Rückmeldungen kommen nicht im Hauptthread; onDone bekommt false, wenn es nichts Neues gibt. */
    public void check(Consumer<Boolean> onDone, Consumer<String> onError) {
        executor.execute(() -> {
            try {
                String json = http.fetch(new Request.Builder().url(RELEASES + "/latest/download/update.json").build(),
                        "GitHub", MAX_INFO_BYTES);
                if (AppUpdate.parse(json) == null) {
                    throw new LookupException("GitHub antwortet anders als erwartet.");
                }
                preferences.edit().putString("latest", json).putLong("checkedAt", System.currentTimeMillis()).apply();
                AppUpdate update = newer(json);
                available.postValue(update);
                onDone.accept(update != null);
            } catch (LookupException e) {
                onError.accept(e.getMessage());
            }
        });
    }

    /** Der Hinweis wurde geschlossen; beim nächsten Start der App kommt er wieder. */
    public LiveData<Boolean> isNoticeClosed() {
        return noticeClosed;
    }

    public void closeNotice() {
        noticeClosed.setValue(true);
    }

    /** Was in dieser Version und den vorigen neu ist. */
    public String installedNews() {
        try (InputStream in = context.getAssets().open(News.FILE)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int read = in.read(buffer); read != -1; read = in.read(buffer)) {
                out.write(buffer, 0, read);
            }
            return News.describe(News.parse(out.toString("UTF-8"), 0));
        } catch (IOException e) {
            return "";
        }
    }

    /** Meldet entweder die geprüfte Datei oder, was nicht geklappt hat; beides nicht im Hauptthread. */
    public void download(AppUpdate update, Consumer<Uri> onReady, Consumer<String> onError) {
        executor.execute(() -> {
            File file = file();
            try {
                load(update, file);
                onReady.accept(FileProvider.getUriForFile(context, context.getPackageName() + ".files", file));
            } catch (LookupException e) {
                file.delete();
                onError.accept(e.getMessage());
            } catch (IOException e) {
                file.delete();
                onError.accept("Der Download wurde unterbrochen. Bitte noch mal versuchen.");
            }
        });
    }

    /** Räumt nach der Installation auf. */
    public void deleteDownload() {
        executor.execute(() -> file().delete());
    }

    private File file() {
        return new File(new File(context.getCacheDir(), "updates"), "update.apk");
    }

    private void load(AppUpdate update, File file) throws LookupException, IOException {
        file.getParentFile().mkdirs();
        MessageDigest digest = sha256();
        long size = 0;
        try (Response response = client.newCall(new Request.Builder()
                .url(RELEASES + "/download/v" + update.versionName() + "/spiel-einfach.apk").build()).execute()) {
            if (response.code() != 200) {
                throw new LookupException("GitHub liefert die neue Version gerade nicht (Fehler "
                        + response.code() + ").");
            }
            try (InputStream in = response.body().byteStream(); OutputStream out = new FileOutputStream(file)) {
                byte[] buffer = new byte[65536];
                for (int read = in.read(buffer); read != -1 && size <= update.size(); read = in.read(buffer)) {
                    size += read;
                    digest.update(buffer, 0, read);
                    out.write(buffer, 0, read);
                }
            }
        }
        if (size != update.size() || !hex(digest.digest()).equals(update.sha256()) || !isThisApp(file, update)) {
            throw new LookupException("Die geladene Datei ist beschädigt oder passt nicht zu dieser App.");
        }
    }

    private boolean isThisApp(File file, AppUpdate update) {
        @Nullable PackageInfo info = context.getPackageManager().getPackageArchiveInfo(file.getPath(), 0);
        return info != null && context.getPackageName().equals(info.packageName)
                && PackageInfoCompat.getLongVersionCode(info) == update.versionCode();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // Gehört zu jedem Android
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        for (byte b : bytes) {
            text.append(String.format("%02x", b));
        }
        return text.toString();
    }
}
