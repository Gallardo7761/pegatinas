package es.killobyte.pegatinas.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.file.Path;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import es.killobyte.pegatinas.config.PegatinasProperties;

class LoginHandlersTest {

	private final LoginHandlers handlers = new LoginHandlers(
			new PegatinasProperties(Path.of("."), URI.create("https://pegatinas.killobyte.es"), false, null), null);

	@ParameterizedTest
	@CsvSource(nullValues = "null", value = {
			"/packs?x=1,                               /packs?x=1",
			"https://pegatinas.killobyte.es/#packs,    https://pegatinas.killobyte.es/#packs",
			"https://pegatinas.killobyte.es:443/,      https://pegatinas.killobyte.es:443/",
			"null,                                     https://pegatinas.killobyte.es",
			"https://evil.com/,                        https://pegatinas.killobyte.es",
			"//evil.com/x,                             https://pegatinas.killobyte.es",
			"/\\evil.com,                              https://pegatinas.killobyte.es",
			"http://pegatinas.killobyte.es/,           https://pegatinas.killobyte.es",
			"https://pegatinas.killobyte.es.evil.com/, https://pegatinas.killobyte.es",
			"javascript:alert(1),                      https://pegatinas.killobyte.es",
	})
	void onlyRedirectsToTheFrontend(String input, String expected) {
		assertThat(handlers.safeRedirect(input)).isEqualTo(expected);
	}
}
