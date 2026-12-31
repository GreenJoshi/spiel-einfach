package io.github.greenjoshi.spieleinfach.data.repository;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.Base64;

import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.FutureTarget;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.concurrent.ExecutionException;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.domain.Game;

/**
 * Eigene Fotos als Spielbild. Sie werden klein gerechnet und direkt im Spiel gespeichert, dadurch wandern sie
 * ohne Weiteres in Sicherung und Abgleich mit. Aufnahmeort und andere Zusatzdaten gehen dabei verloren.
 */
@Singleton
public class PhotoRepository {
    private static final int MAX_SIDE = 640;
    private static final int MAX_BYTES = 80_000;
    private final Context context;

    @Inject
    public PhotoRepository(@ApplicationContext Context context) {
        this.context = context;
    }

    /** Hierhin legt die Kamera-App ihre Aufnahme; es gibt immer nur eine. */
    public Uri cameraTarget() {
        File file = cameraFile();
        file.getParentFile().mkdirs();
        return FileProvider.getUriForFile(context, context.getPackageName() + ".files", file);
    }

    private File cameraFile() {
        return new File(new File(context.getCacheDir(), "photos"), "camera.jpg");
    }

    /** Blockiert. Liefert den Wert für {@link Game#coverUrl} oder null, wenn das Bild nicht lesbar ist. */
    @Nullable
    public String encode(Uri photo) {
        FutureTarget<Bitmap> target = Glide.with(context).asBitmap().load(photo).skipMemoryCache(true)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .centerInside().submit(MAX_SIDE, MAX_SIDE);
        try {
            Bitmap bitmap = target.get();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            for (int quality = 85; quality >= 25; quality -= 15) {
                bytes.reset();
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bytes);
                if (bytes.size() <= MAX_BYTES) {
                    return Game.PHOTO + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
                }
            }
            return null;
        } catch (ExecutionException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            Glide.with(context).clear(target);
            cameraFile().delete();
        }
    }
}
