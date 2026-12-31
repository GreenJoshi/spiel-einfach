package io.github.greenjoshi.spieleinfach.ui;

import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

final class QrCode {
    private static final int SIZE = 720;

    private QrCode() {
    }

    /** Immer schwarz auf weiß, sonst lesen ihn manche Kameras im dunklen Design nicht. */
    static Bitmap draw(String text) {
        try {
            BitMatrix code = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, SIZE, SIZE);
            int[] pixels = new int[SIZE * SIZE];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = code.get(i % SIZE, i / SIZE) ? Color.BLACK : Color.WHITE;
            }
            return Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.RGB_565);
        } catch (WriterException e) {
            throw new IllegalStateException(e); // So lang wird keine Adresse.
        }
    }
}
