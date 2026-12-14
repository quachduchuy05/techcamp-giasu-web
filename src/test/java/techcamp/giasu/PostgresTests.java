package techcamp.giasu;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Chạy lại toàn bộ luồng trên PostgreSQL thật, lưu ảnh trong cơ sở dữ liệu như khi triển khai. */
class PostgresTests extends GiasuApplicationTests {
	private static EmbeddedPostgres postgres;

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) throws IOException {
		postgres = EmbeddedPostgres.start();
		registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
		registry.add("spring.datasource.username", () -> "postgres");
		registry.add("spring.datasource.password", () -> "postgres");
		registry.add("spring.jpa.properties.hibernate.use_nationalized_character_data", () -> "false");
		registry.add("app.storage", () -> "db");
	}

	@AfterAll
	static void stop() throws IOException {
		if (postgres != null) postgres.close();
	}
}
