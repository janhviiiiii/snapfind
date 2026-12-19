package com.snapfind.store;

import com.snapfind.snap.Snap;
import com.snapfind.snap.SnapRepository;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;

/** Points everything about snaps at {@link LibraryDatabases}. */
@Configuration
@EnableJpaRepositories(basePackageClasses = SnapRepository.class, entityManagerFactoryRef = "libraryEntities", transactionManagerRef = "libraryTransactions")
class LibraryConfig {
    @Bean
    LocalContainerEntityManagerFactoryBean libraryEntities(LibraryDatabases databases) {
        return Entities.bean(databases, Snap.class.getPackageName(), "none");
    }

    @Bean
    PlatformTransactionManager libraryTransactions(@Qualifier("libraryEntities") EntityManagerFactory f) {
        return new JpaTransactionManager(f);
    }
}
