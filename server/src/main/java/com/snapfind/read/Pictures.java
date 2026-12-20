package com.snapfind.read;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Small image helpers. */
public final class Pictures {
    /** Reading takes a few bytes a pixel, so a small server takes smaller pictures. */
    static final long MAX_PIXELS = Math.min(60_000_000, Runtime.getRuntime().maxMemory() / 16);

    private Pictures() {}

    /** Opens an image, checking its dimensions first so a huge one can't use up all the memory. Photos come out the right way up. */
    public static BufferedImage open(Path file) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("This image type isn't supported");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                // One that is too large still works at half or a third of its width and height
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                int every = 1;
                while (every < 3 && pixels / (every * every) > MAX_PIXELS) every++;
                if (pixels > 60_000_000 || pixels / (every * every) > MAX_PIXELS) throw new IOException("This image is too large");
                ImageReadParam how = reader.getDefaultReadParam();
                how.setSourceSubsampling(every, every, 0, 0);
                return Turned.upright(reader.read(0, how), file);
            } finally {
                reader.dispose();
            }
        }
    }

    public static BufferedImage resize(BufferedImage src, int width, int height, int type) {
        int w = Math.max(1, width), h = Math.max(1, height);
        BufferedImage out = new BufferedImage(w, h, type);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    public static BufferedImage thumbnail(BufferedImage src) {
        int w = Math.min(src.getWidth(), 560);
        // Shrink in halves, which keeps small text much cleaner than one big jump
        BufferedImage img = src;
        while (img.getWidth() / 2 > w)
            img = resize(img, img.getWidth() / 2, img.getHeight() / 2, BufferedImage.TYPE_INT_RGB);
        return resize(img, w, (int) Math.round((double) src.getHeight() * w / src.getWidth()), BufferedImage.TYPE_INT_RGB);
    }

    /** Grey, large enough to read, and dark text on light. Dark-mode screenshots get inverted. */
    public static BufferedImage forReading(BufferedImage src) {
        return darkOnLight(src, src.getWidth() < 1400 ? 2 : 1);
    }

    /** The same, but no larger than it needs to be, since time goes up with size. */
    static BufferedImage forQuickReading(BufferedImage src) {
        double w = src.getWidth();
        return darkOnLight(src, w < 1440 ? Math.min(2, 1440 / w) : Math.min(1, 2400 / w));
    }

    private static BufferedImage darkOnLight(BufferedImage src, double scale) {
        BufferedImage grey = resize(src, (int) Math.round(src.getWidth() * scale), (int) Math.round(src.getHeight() * scale), BufferedImage.TYPE_BYTE_GRAY);
        byte[] px = pixels(grey);
        long sum = 0;
        for (byte p : px) sum += p & 0xff;
        return sum / px.length < 105 ? invert(grey) : grey;
    }

    /** Swaps light and dark in a grey picture. */
    public static BufferedImage invert(BufferedImage grey) {
        BufferedImage out = new BufferedImage(grey.getWidth(), grey.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        byte[] from = pixels(grey), to = pixels(out);
        for (int i = 0; i < from.length; i++) to[i] = (byte) ~from[i];
        return out;
    }

    /** The picture's own bytes, not a copy, since a photo has millions. */
    private static byte[] pixels(BufferedImage grey) {
        return ((DataBufferByte) grey.getRaster().getDataBuffer()).getData();
    }

    /** dHash: shrink to 9x8 and record whether each pixel is brighter than its neighbour. */
    public static long fingerprint(BufferedImage src) {
        var small = resize(thumbnail(src), 9, 8, BufferedImage.TYPE_BYTE_GRAY).getRaster();
        long hash = 0;
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++)
                hash = (hash << 1) | (small.getSample(x, y, 0) > small.getSample(x + 1, y, 0) ? 1 : 0);
        return hash;
    }
}
