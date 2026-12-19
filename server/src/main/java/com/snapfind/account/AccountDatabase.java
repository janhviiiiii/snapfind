package com.snapfind.account;

import com.snapfind.config.AppSettings;
import com.snapfind.store.Entities;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;

/** A database for accounts and logins only. Snaps are never in it: each person's are in a database of their own. */
@Configuration
@Profile("accounts")
@EnableJpaRepositories(basePackageClasses = AccountRepository.class, entityManagerFactoryRef = "accountEntities", transactionManagerRef = "accountTransactions")
class AccountDatabase {
    @Bean
    @Primary
    DataSource accountDataSource(AppSettings settings) {
        var source = new HikariDataSource();
        source.setJdbcUrl("jdbc:h2:file:" + Path.of(settings.dataDir(), "db", "snapfind").toAbsolutePath());
        source.setUsername("sa");
        source.setPassword("");
        source.setPoolName("accounts");
        try {
            OldLayout.refusePersonal(source);
            return source;
        } catch (RuntimeException e) {
            source.close();
            throw e;
        }
    }

    @Bean
    @Primary
    LocalContainerEntityManagerFactoryBean accountEntities(@Qualifier("accountDataSource") DataSource source) {
        return Entities.bean(source, Account.class.getPackageName(), "update");
    }

    @Bean
    @Primary
    PlatformTransactionManager accountTransactions(@Qualifier("accountEntities") EntityManagerFactory f) {
        return new JpaTransactionManager(f);
    }
}
