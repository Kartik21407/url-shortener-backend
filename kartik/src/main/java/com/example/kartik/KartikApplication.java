package com.example.kartik;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

@SpringBootApplication
public class KartikApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(KartikApplication.class);
		app.addInitializers(ctx -> {
			ConfigurableEnvironment env = ctx.getEnvironment();
			String dbUrl = env.getProperty("DB_URL");
			if (dbUrl != null && (dbUrl.startsWith("postgres://") || dbUrl.startsWith("postgresql://"))) {
				URI uri = URI.create(dbUrl.replaceFirst("^postgres(ql)?://", "http://"));
				String host = uri.getHost();
				int port = uri.getPort() != -1 ? uri.getPort() : 5432;
				String query = uri.getQuery() != null ? "?" + uri.getQuery() : "";
				String jdbcUrl = "jdbc:postgresql://" + host + ":" + port + uri.getPath() + query;

				Map<String, Object> props = new HashMap<>();
				props.put("spring.datasource.url", jdbcUrl);
				if (uri.getUserInfo() != null && uri.getUserInfo().contains(":")) {
					String[] parts = uri.getUserInfo().split(":", 2);
					props.put("spring.datasource.username", parts[0]);
					props.put("spring.datasource.password", parts[1]);
				}
				env.getPropertySources().addFirst(new MapPropertySource("renderDatabaseUrl", props));
			}
		});
		app.run(args);
	}

}
