package es.killobyte.pegatinas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "pegatinas.storage-dir=${java.io.tmpdir}/pegatinas-csrf-test")
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(TestcontainersConfiguration.class)
class CsrfIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Test
	void csrfWorksLikeTheBrowserDoes() throws Exception {
		// Cualquier GET deja la cookie, legible desde la página (path /, sin HttpOnly)
		var cookie = mvc.perform(get("/stickers")).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(cookie).isNotNull();
		assertThat(cookie.getPath()).isEqualTo("/");
		assertThat(cookie.isHttpOnly()).isFalse();
		// El front reenvía el valor crudo en X-XSRF-TOKEN
		mvc.perform(post("/packs/export").cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue())
			.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
		mvc.perform(post("/packs/export").cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden());
		mvc.perform(post("/auth/logout").with(oidcLogin()).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue()))
			.andExpect(status().isNoContent());
	}
}
