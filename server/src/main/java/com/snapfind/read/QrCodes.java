package com.snapfind.read;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.qrcode.QRCodeMultiReader;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.image.BufferedImage;
import java.util.*;

/** Reads the QR codes in a picture, and draws new ones. */
public final class QrCodes {
    private static final Map<DecodeHintType, ?> HINTS = Map.of(DecodeHintType.TRY_HARDER, true, DecodeHintType.CHARACTER_SET, "UTF-8");

    private QrCodes() {}

    public static List<String> read(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        LuminanceSource source = new RGBLuminanceSource(w, h, img.getRGB(0, 0, w, h, null, 0, w));
        Set<String> found = new LinkedHashSet<>();
        // Dark-mode apps often show light codes on a dark background, so look at the inverted picture too
        for (LuminanceSource s : List.of(source, source.invert())) {
            BinaryBitmap bits = new BinaryBitmap(new HybridBinarizer(s));
            try {
                for (Result r : new QRCodeMultiReader().decodeMultiple(bits, HINTS)) found.add(r.getText());
            } catch (ReaderException | RuntimeException several) {
                // The library throws when there's nothing to find. Its single-code reader sometimes still succeeds.
                try {
                    found.add(new QRCodeReader().decode(bits, HINTS).getText());
                } catch (ReaderException | RuntimeException none) {
                    continue;
                }
            }
        }
        return found.stream().map(String::strip).filter(t -> !t.isEmpty()).map(t -> t.length() > 2000 ? t.substring(0, 2000) : t).limit(10).toList();
    }

    /** Wi-Fi codes hold a password, and otpauth codes hold a sign-in secret. */
    public static boolean isPrivate(String code) {
        return code.regionMatches(true, 0, "WIFI:", 0, 5) || code.regionMatches(true, 0, "otpauth", 0, 7);
    }

    public static BufferedImage draw(String text, int size) {
        try {
            var bits = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size);
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < size; y++)
                for (int x = 0; x < size; x++) img.setRGB(x, y, bits.get(x, y) ? 0xff000000 : 0xffffffff);
            return img;
        } catch (WriterException e) {
            throw new IllegalArgumentException("That's too long for a QR code");
        }
    }
}
