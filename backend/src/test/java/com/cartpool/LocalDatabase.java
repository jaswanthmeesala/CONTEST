package com.cartpool;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
public class LocalDatabase {
    @Bean(destroyMethod = "close")
    EmbeddedPostgres postgres(@Value("${cartpool.local.data-directory:}") String directory) throws IOException {
        var builder = EmbeddedPostgres.builder().setServerConfig("listen_addresses", "127.0.0.1");
        if (!directory.isBlank()) {
            Path data = Path.of(directory).toAbsolutePath().normalize();
            Files.createDirectories(data);
            // The embedded library normally optimizes disposable test databases for speed.
            builder.setDataDirectory(data)
                    .setCleanDataDirectory(false)
                    .setServerConfig("fsync", "on")
                    .setServerConfig("synchronous_commit", "on")
                    .setServerConfig("full_page_writes", "on");
        }
        return builder.start();
    }

    @Bean
    DataSource dataSource(EmbeddedPostgres postgres) {
        return postgres.getPostgresDatabase();
    }
}
