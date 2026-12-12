package es.killobyte.pegatinas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PegatinasApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(PegatinasApiApplication.class, args);
	}

}
