package com.snapfind.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param redrawDemo     whether to draw the samples again once their dates are a week old
 * @param restoreListMb  how long the list inside a backup may be
 * @param restoreTotalMb how much a backup may hold once unpacked, or 0 for no limit
 * @param keepPictures   how long a browser may show a picture again without asking
 */
@ConfigurationProperties("snapfind")
public record AppSettings(String dataDir, String tessdata, String languages, String pin, boolean demo, boolean prepare, boolean redrawDemo,
                          List<String> allowedOrigins, int restoreListMb, long restoreTotalMb, Duration keepPictures) {

    public boolean hasPin() {
        return pin != null && !pin.isBlank();
    }
}
