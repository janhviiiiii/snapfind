package com.snapfind.account;

import com.snapfind.add.DemoLibrary;
import com.snapfind.add.Importer;
import com.snapfind.config.AppSettings;
import com.snapfind.snap.Snap;
import com.snapfind.store.LibraryDatabases;
import com.snapfind.store.Place;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Makes sure everyone has a library of their own, finishes any deletion that was cut short, and sets out the demo. */
@Component
@Profile("accounts")
@Order(1)
class AccountStartup implements ApplicationRunner {
    private final AccountRepository accounts;
    private final Importer importer;
    private final Place place;
    private final boolean cloud;

    AccountStartup(@Qualifier("accountDataSource") DataSource source, AccountRepository accounts, LibraryDatabases libraries, Importer importer,
                   Place place, AppSettings settings, @Value("${snapfind.cloud.on}") boolean cloud) throws IOException {
        OldLayout.split(source, accounts, libraries, place, Path.of(settings.dataDir()));
        if (!cloud) for (Account a : accounts.findAll()) if (!Files.isDirectory(place.of(a.id))) libraries.create(a.id);
        libraries.create(Snap.DEMO);
        this.accounts = accounts;
        this.importer = importer;
        this.place = place;
        this.cloud = cloud;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (cloud) return; // the real libraries are there, and each arrives when its owner does
        for (String owner : place.owners()) if (!owner.equals(Snap.DEMO) && !accounts.existsById(owner)) importer.deleteLibrary(owner);
    }

    /** After the search indexes are ready. */
    @Component
    @Profile("accounts")
    @Order(3)
    static class Demo implements ApplicationRunner {
        private final DemoLibrary demo;
        private final AppSettings settings;
        private final ConfigurableApplicationContext app;

        Demo(DemoLibrary demo, AppSettings settings, ConfigurableApplicationContext app) {
            this.demo = demo;
            this.settings = settings;
            this.app = app;
        }

        @Override
        public void run(ApplicationArguments args) throws Exception {
            demo.freshen(Snap.DEMO);
            if (settings.prepare()) {
                long unread = demo.waitUntilRead(Snap.DEMO);
                System.exit(SpringApplication.exit(app, () -> unread == 0 ? 0 : 1));
            }
        }
    }
}
