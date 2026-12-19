package com.snapfind.personal;

import com.snapfind.add.DemoLibrary;
import com.snapfind.config.AppSettings;
import com.snapfind.snap.Snap;
import com.snapfind.snap.SnapRepository;
import com.snapfind.store.Current;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Starts folder watching, or fills the demo with samples. */
@Component
@Profile("!accounts")
@Order(3)
class PersonalStartup implements ApplicationRunner {
    private final AppSettings settings;
    private final FolderWatcher folders;
    private final DemoLibrary demo;
    private final ConfigurableApplicationContext app;

    PersonalStartup(AppSettings settings, SnapRepository snaps, FolderWatcher folders, DemoLibrary demo, ConfigurableApplicationContext app) {
        if (Current.get(Snap.LOCAL, () -> snaps.existsByOwnerNot(Snap.LOCAL)))
            throw new IllegalStateException("This data folder belongs to a SnapFind with accounts. Start it with SNAPFIND_MODE=accounts, or use another folder.");
        this.settings = settings;
        this.folders = folders;
        this.demo = demo;
        this.app = app;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!settings.demo()) {
            folders.start();
            return;
        }
        demo.freshen(Snap.LOCAL);
        if (settings.prepare()) {
            long unread = demo.waitUntilRead(Snap.LOCAL);
            System.exit(SpringApplication.exit(app, () -> unread == 0 ? 0 : 1));
        }
    }
}
