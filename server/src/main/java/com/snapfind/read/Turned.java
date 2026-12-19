package com.snapfind.read;

import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Phones save photos sideways, with a note in the file (EXIF) saying how to turn them.
 * Java ignores that note, so this reads it and turns the photo upright.
 */
final class Turned {
    private Turned() {}

    static BufferedImage upright(BufferedImage img, Path file) {
        int how;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            how = orientation(in);
        } catch (IOException | RuntimeException noNote) {
            return img;
        }
        int w = img.getWidth(), h = img.getHeight();
        AffineTransform t = switch (how) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);
            default -> null;
        };
        if (t == null) return img;
        BufferedImage out = how >= 5 ? new BufferedImage(h, w, BufferedImage.TYPE_INT_RGB) : new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        var g = out.createGraphics();
        g.drawImage(img, t, null);
        g.dispose();
        return out;
    }

    /** The EXIF orientation, from 1 (upright) to 8. */
    private static int orientation(DataInputStream in) throws IOException {
        if (in.readUnsignedShort() != 0xFFD8) return 1; // not a JPEG
        while (true) {
            int marker = in.readUnsignedShort(), size = in.readUnsignedShort() - 2;
            if (marker == 0xFFDA || size < 0) return 1; // the picture itself starts here
            byte[] part = in.readNBytes(size);
            if (marker != 0xFFE1 || size < 14 || !new String(part, 0, 4, StandardCharsets.US_ASCII).equals("Exif")) continue;
            ByteBuffer b = ByteBuffer.wrap(part, 6, size - 6).slice();
            b.order(b.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            int at = b.getInt(4);
            int count = b.getShort(at) & 0xFFFF;
            for (int i = 0; i < count; i++)
                if (b.getShort(at + 2 + i * 12) == 0x0112) return b.getShort(at + 10 + i * 12);
            return 1;
        }
    }
}
