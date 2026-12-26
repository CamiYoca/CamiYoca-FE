package com.camiyoca.app.live;

import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Membuat gambar QR untuk kode room asli dengan gaya biru tua CamiYoca. */
final class QrCode {
    private static final Map<String, Bitmap> CACHE = new HashMap<>();

    private QrCode() {}

    static Bitmap forRoom(String code) {
        if (code == null || code.isEmpty()) return null;
        Bitmap cached = CACHE.get(code);
        if (cached != null && !cached.isRecycled()) return cached;
        try {
            int size = 512;
            BitMatrix matrix = new QRCodeWriter().encode(
                    code, BarcodeFormat.QR_CODE, size, size,
                    Collections.singletonMap(EncodeHintType.MARGIN, 1));
            int[] pixels = new int[size * size];
            int fg = 0xff102344;
            for (int y = 0; y < size; y++) {
                int offset = y * size;
                for (int x = 0; x < size; x++) {
                    pixels[offset + x] = matrix.get(x, y) ? fg : Color.WHITE;
                }
            }
            Bitmap bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);
            if (CACHE.size() > 16) CACHE.clear();
            CACHE.put(code, bmp);
            return bmp;
        } catch (Exception ignored) {
            return null;
        }
    }
}
