package io.github.greenjoshi.spieleinfach.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.widget.ImageView;

import androidx.annotation.ColorInt;
import androidx.annotation.IntegerRes;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.ColorUtils;

import com.bumptech.glide.Glide;

import io.github.greenjoshi.spieleinfach.R;

/**
 * Cover und Spielfarben. Der Farbton ist zufällig, hängt aber an der ID des Spiels und bleibt dadurch
 * immer gleich. Die Helligkeit ist nach menschlicher Wahrnehmung berechnet, damit kein Farbton
 * heraussticht und die Figur auf jedem gut erkennbar ist.
 */
final class Covers {
    /** Blass, wenn die Lösung schon bekannt ist. */
    static final float KNOWN_ALPHA = 0.35f;
    private static final float VIVID = 56;
    private static final float SOFT = 24;
    /** Der Verlauf wandert ein Stück im Farbkreis weiter. */
    private static final float HUE_SHIFT = 24;

    private Covers() {
    }

    static void load(ImageView view, @Nullable String url, String gameId) {
        load(view, url, new LayerDrawable(new Drawable[]{
                background(view.getContext(), gameId), figure(view.getContext(), gameId)}));
    }

    /** Für Flächen, die schon {@link #background} tragen. */
    static void loadWithoutBackground(ImageView view, @Nullable String url, String gameId) {
        load(view, url, figure(view.getContext(), gameId));
    }

    private static void load(ImageView view, @Nullable String url, Drawable placeholder) {
        Glide.with(view).load(url).placeholder(placeholder).fallback(placeholder).error(placeholder).into(view);
    }

    static GradientDrawable background(Context context, String gameId) {
        float hue = hue(gameId);
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                color(context, hue, VIVID, R.integer.cover_tone_top),
                color(context, (hue + HUE_SHIFT) % 360, VIVID, R.integer.cover_tone_bottom)});
    }

    /** Färbt ein Symbol auf runder Fläche passend zum Spiel. */
    static void tintIcon(ImageView icon, String gameId) {
        Context context = icon.getContext();
        icon.setBackgroundTintList(ColorStateList.valueOf(
                color(context, hue(gameId), SOFT, R.integer.cover_tone_soft)));
        icon.setImageTintList(ColorStateList.valueOf(
                color(context, hue(gameId), VIVID, R.integer.cover_tone_on_soft)));
    }

    private static Drawable figure(Context context, String gameId) {
        Drawable figure = AppCompatResources.getDrawable(context, R.drawable.cover_placeholder).mutate();
        figure.setTint(color(context, hue(gameId), VIVID, R.integer.cover_tone_figure));
        return figure;
    }

    private static float hue(String gameId) {
        long mixed = gameId.hashCode() * 0x9E3779B97F4A7C15L;
        return (mixed >>> 40) % 360;
    }

    @ColorInt
    private static int color(Context context, float hue, float chroma, @IntegerRes int tone) {
        return ColorUtils.M3HCTToColor(hue, chroma, context.getResources().getInteger(tone));
    }
}
