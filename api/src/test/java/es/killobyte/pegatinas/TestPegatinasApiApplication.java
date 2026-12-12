package es.killobyte.pegatinas;

import org.springframework.boot.SpringApplication;

public class TestPegatinasApiApplication {

	public static void main(String[] args) {
		SpringApplication.from(PegatinasApiApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
