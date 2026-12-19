package com.snapfind.cloud;

import java.io.IOException;
import java.nio.file.Path;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/** Brings the logins back before anything opens them. */
@Component
@ConditionalOnBooleanProperty("snapfind.cloud.on")
public class LoginsReady {
    private final CloudStore store;

    LoginsReady(CloudStore store) {
        this.store = store;
    }

    public void bring(Path folder) throws IOException {
        boolean found = Copies.bring(store, Copies.LOGINS, folder);
        LoggerFactory.getLogger(LoginsReady.class).info(found ? "Logins came back from the cloud" : "No logins in the cloud yet, so this is a new start");
    }
}
