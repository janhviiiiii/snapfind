package com.snapfind.store;

import java.util.HashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl;
import org.hibernate.dialect.H2Dialect;
import org.springframework.boot.hibernate.SpringImplicitNamingStrategy;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

/** Connects the classes in one package to a database. Logins and libraries each get their own, so neither can query the other. */
public final class Entities {
    private Entities() {}

    /** @param tables "update" to add missing tables and columns, "none" to leave them alone */
    public static LocalContainerEntityManagerFactoryBean build(DataSource source, String inPackage, String tables) {
        var f = bean(source, inPackage, tables);
        f.afterPropertiesSet();
        return f;
    }

    public static LocalContainerEntityManagerFactoryBean bean(DataSource source, String inPackage, String tables) {
        var f = new LocalContainerEntityManagerFactoryBean();
        f.setDataSource(source);
        f.setPackagesToScan(inPackage);
        f.setPersistenceUnitName(inPackage);
        f.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        f.setJpaPropertyMap(new HashMap<>(Map.of(
                "hibernate.hbm2ddl.auto", tables,
                "hibernate.physical_naming_strategy", PhysicalNamingStrategySnakeCaseImpl.class.getName(),
                "hibernate.implicit_naming_strategy", SpringImplicitNamingStrategy.class.getName())));
        if (tables.equals("none")) {
            // Library databases are only known once someone asks, so don't look for one while starting
            f.getJpaPropertyMap().put("hibernate.boot.allow_jdbc_metadata_access", false);
            f.getJpaPropertyMap().put("hibernate.dialect", H2Dialect.class.getName());
        }
        return f;
    }
}
