package com.resolveai.common;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;

@Configuration
@ConditionalOnProperty(name = "neon.url")
class Neon {
  @Bean
  HikariDataSource neonDataSource(@Value("${neon.url}") String raw) {
    // Keep credentials out of the JDBC URL, including connection diagnostics.
    try {
      URI uri = URI.create(raw.strip());
      String host = uri.getHost();
      if (host == null || !host.endsWith(".neon.tech") || !uri.getPath().matches("/[a-zA-Z0-9_-]+"))
        throw new IllegalArgumentException();
      String[] info = uri.getUserInfo().split(":", 2);
      var pool = new HikariDataSource();
      pool.setJdbcUrl(
          "jdbc:postgresql://"
              + host
              + ":5432"
              + uri.getPath()
              + "?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory");
      pool.setUsername(info[0]);
      pool.setPassword(info[1]);
      pool.setMaximumPoolSize(4);
      pool.setMinimumIdle(0);
      pool.setConnectionTimeout(10000);
      return pool;
    } catch (RuntimeException ex) {
      throw new IllegalArgumentException("Invalid Neon connection configuration.");
    }
  }
}
