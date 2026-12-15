package techcamp.giasu;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
@EnableJpaRepositories(considerNestedRepositories = true)
public class GiasuApplication {

	public static void main(String[] args) {
		SpringApplication.run(GiasuApplication.class, args);
	}

}
