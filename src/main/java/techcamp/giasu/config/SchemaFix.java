package techcamp.giasu.config;

import javax.sql.DataSource;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Database tạo từ bản cũ chỉ cho cột loại danh mục nhận đúng các giá trị lúc đó (H2 dùng kiểu enum,
 * PostgreSQL dùng ràng buộc check), mà ddl-auto=update không tự nới. Bỏ giới hạn để thêm được loại mới.
 */
@Component
public class SchemaFix implements CommandLineRunner {
    private final JdbcTemplate jdbc;

    public SchemaFix(DataSource dataSource) { this.jdbc = new JdbcTemplate(dataSource); }

    @Override
    public void run(String... args) throws Exception {
        String db;
        try (var connection = jdbc.getDataSource().getConnection()) {
            db = connection.getMetaData().getDatabaseProductName();
        }
        if ("H2".equals(db)) jdbc.execute("alter table catalog_item alter column type set data type varchar(20)");
        if ("PostgreSQL".equals(db)) jdbc.execute("alter table catalog_item drop constraint if exists catalog_item_type_check");
    }
}
