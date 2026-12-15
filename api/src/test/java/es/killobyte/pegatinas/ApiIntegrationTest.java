package es.killobyte.pegatinas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(TestcontainersConfiguration.class)
class ApiIntegrationTest {

	@TempDir
	static Path storage;
	@TempDir
	static Path fixtures;

	static byte[] png;
	static byte[] gif;
	static byte[] animatedWebp;

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry r) {
		r.add("pegatinas.storage-dir", () -> storage.toString());
	}

	@Autowired
	MockMvc mvc;
	@Autowired
	ObjectMapper json;
	@Autowired
	JdbcClient jdbc;

	static final RequestPostProcessor ANA = oidcLogin().idToken(t -> t.subject("ana").claim("name", "Ana").claim("email", "ana@x.es"));
	static final RequestPostProcessor BEA = oidcLogin().idToken(t -> t.subject("bea").claim("preferred_username", "bea"));

	@BeforeAll
	static void makeFixtures() throws Exception {
		ffmpeg("-f", "lavfi", "-i", "testsrc2=s=800x400", "-frames:v", "1", fixtures.resolve("a.png").toString());
		ffmpeg("-f", "lavfi", "-i", "testsrc2=s=320x240:d=3:r=20", fixtures.resolve("b.gif").toString());
		ffmpeg("-f", "lavfi", "-i", "testsrc2=s=300x300:d=2:r=10", "-c:v", "libwebp_anim", "-loop", "0", fixtures.resolve("c.webp").toString());
		animatedWebp = Files.readAllBytes(fixtures.resolve("c.webp"));
		png = Files.readAllBytes(fixtures.resolve("a.png"));
		gif = Files.readAllBytes(fixtures.resolve("b.gif"));
	}

	@BeforeEach
	void clean() {
		jdbc.sql("truncate pack, sticker, app_user cascade").update();
	}

	@Test
	void anonymousCanBrowseButNotWrite() throws Exception {
		mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
		mvc.perform(get("/stickers")).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
		mvc.perform(get("/packs")).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
		mvc.perform(multipart("/stickers").file(file("a.png", png)).param("meta", "{}").with(csrf()))
			.andExpect(status().isUnauthorized());
		mvc.perform(multipart("/stickers").file(file("a.png", png)).param("meta", "{}").with(ANA)).andExpect(status().isForbidden());
	}

	@Test
	void meCreatesTheUserFromTheSsoClaims() throws Exception {
		mvc.perform(get("/auth/me").with(ANA))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("ana"))
			.andExpect(jsonPath("$.name").value("Ana"))
			.andExpect(jsonPath("$.email").value("ana@x.es"))
			.andExpect(jsonPath("$.color").isString());
	}

	@Test
	void uploadConvertsToWhatsAppWebp() throws Exception {
		JsonNode up = upload(ANA, List.of(file("a.png", png), file("b.gif", gif)),
				List.of(meta("Prueba", List.of("#Risas ", "risas", "Ok"), List.of("😂", "😂", "👍", "🔥", "✨")), meta(null, null, null)));
		assertThat(up).hasSize(2);
		JsonNode a = up.get(0);
		assertThat(a.get("name").asString()).isEqualTo("Prueba");
		assertThat(a.get("tags").toString()).isEqualTo("[\"risas\",\"ok\"]");
		assertThat(a.get("emojis").toString()).isEqualTo("[\"😂\",\"👍\",\"🔥\"]");
		assertThat(a.get("animated").asBoolean()).isFalse();
		assertThat(a.get("format").asString()).isEqualTo("png");
		assertThat(a.get("uploader").get("name").asString()).isEqualTo("Ana");
		assertThat(a.has("email") || a.get("uploader").has("email")).isFalse();
		JsonNode b = up.get(1);
		assertThat(b.get("name").asString()).isEqualTo("b");
		assertThat(b.get("animated").asBoolean()).isTrue();
		assertThat(b.get("format").asString()).isEqualTo("gif");

		for (JsonNode s : up) {
			String url = s.get("url").asString();
			assertThat(url).startsWith("/api/files/stickers/");
			MvcResult r = mvc.perform(get(url.substring("/api".length())))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "image/webp"))
				.andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")))
				.andReturn();
			byte[] webp = r.getResponse().getContentAsByteArray();
			assertThat(webp.length).isLessThanOrEqualTo(s.get("animated").asBoolean() ? 500_000 : 100_000);
			Path f = Files.write(fixtures.resolve("out.webp"), webp);
			assertThat(probe(f)).isEqualTo("512x512");
		}
	}

	@Test
	void animatedWebpFromWhatsAppIsReadAsAnimated() throws Exception {
		JsonNode s = upload(ANA, List.of(file("reenviado.webp", animatedWebp)), List.of(meta(null, null, null))).get(0);
		assertThat(s.get("animated").asBoolean()).isTrue();
		assertThat(s.get("format").asString()).isEqualTo("webp");
	}

	@Test
	void badFileRejectsTheWholeUpload() throws Exception {
		long before = countFiles();
		mvc.perform(multipart("/stickers").file(file("a.png", png)).file(file("nota.txt", "hola".getBytes()))
			.param("meta", "{}", "{}").with(ANA).with(csrf()))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("«nota.txt»")));
		mvc.perform(get("/stickers")).andExpect(jsonPath("$.total").value(0));
		assertThat(countFiles()).isEqualTo(before);
	}

	@Test
	void singleMetaWithCommasIsNotSplit() throws Exception {
		JsonNode up = upload(ANA, List.of(file("a.png", png)), List.of(meta("Uno, dos", List.of("a", "b"), List.of("😀"))));
		assertThat(up.get(0).get("name").asString()).isEqualTo("Uno, dos");
	}

	private static long countFiles() throws IOException {
		try (var all = Files.walk(storage)) {
			return all.filter(Files::isRegularFile).count();
		}
	}

	@Test
	void listingPaginatesAndFilters() throws Exception {
		var files = new ArrayList<MockMultipartFile>();
		var metas = new ArrayList<String>();
		for (int i = 0; i < 5; i++) {
			files.add(file("s" + i + ".png", png));
			metas.add(meta("Sticker " + i, List.of(i % 2 == 0 ? "par" : "impar"), List.of(i == 3 ? "🐸" : "😀")));
		}
		upload(ANA, files, metas);
		upload(BEA, List.of(file("g.gif", gif)), List.of(meta("Bailando", List.of("baile"), List.of("💃"))));

		// Recientes de 2 en 2: sin huecos ni repetidos, y el lote en el orden en que se subió
		var names = new ArrayList<String>();
		String cursor = null;
		int pages = 0;
		do {
			JsonNode page = getJson("/stickers?limit=2" + (cursor == null ? "" : "&cursor=" + cursor));
			assertThat(page.get("total").asInt()).isEqualTo(6);
			page.get("items").forEach(s -> names.add(s.get("name").asString()));
			cursor = page.get("nextCursor").isNull() ? null : page.get("nextCursor").asString();
			pages++;
		} while (cursor != null);
		assertThat(pages).isEqualTo(3);
		assertThat(names).containsExactly("Bailando", "Sticker 0", "Sticker 1", "Sticker 2", "Sticker 3", "Sticker 4");

		assertThat(getJson("/stickers?type=animated").get("total").asInt()).isEqualTo(1);
		assertThat(getJson("/stickers?type=static&tag=par").get("total").asInt()).isEqualTo(3);
		assertThat(getJson("/stickers?uploader=bea").get("items").get(0).get("name").asString()).isEqualTo("Bailando");
		assertThat(getJson("/stickers?q=BAIL").get("total").asInt()).isEqualTo(1);
		assertThat(getJson("/stickers?q=imp").get("total").asInt()).isEqualTo(2);
		assertThat(getJson("/stickers?q=🐸").get("items").get(0).get("name").asString()).isEqualTo("Sticker 3");
		assertThat(getJson("/stickers?q=100%25").get("total").asInt()).isZero();

		JsonNode popular = getJson("/stickers?sort=popular&limit=4");
		mvc.perform(get("/stickers?limit=4&cursor=" + popular.get("nextCursor").asString()))
			.andExpect(status().isBadRequest());

		JsonNode facets = getJson("/stickers/facets");
		assertThat(facets.get("tags").get(0).get("tag").asString()).isEqualTo("par");
		assertThat(facets.get("tags").get(0).get("count").asInt()).isEqualTo(3);
		assertThat(facets.get("uploaders")).hasSize(2);
	}

	@Test
	void packsLifecycle() throws Exception {
		JsonNode st = upload(ANA, List.of(file("1.png", png), file("2.png", png), file("3.png", png), file("4.gif", gif)),
				List.of(meta("Uno", null, null), meta("Dos", null, null), meta("Tres", null, null), meta("Cuatro", null, null)));
		List<String> statics = List.of(id(st, 0), id(st, 1), id(st, 2));

		postPack(ANA, draft("Corto", statics.subList(0, 2), null)).andExpect(status().isBadRequest());
		postPack(ANA, draft("Icono raro", statics, id(st, 3))).andExpect(status().isBadRequest());
		postPack(ANA, draft("  ", statics, null)).andExpect(status().isBadRequest());

		JsonNode pack = json.readTree(postPack(ANA, draft("Mi pack", statics, id(st, 1)))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
		assertThat(pack.get("createdBy").get("id").asString()).isEqualTo("ana");
		assertThat(pack.get("stickers")).hasSize(3);
		assertThat(pack.get("stickers").get(0).get("name").asString()).isEqualTo("Uno");
		String packId = pack.get("id").asString();

		MvcResult async = mvc.perform(get("/packs/" + packId + "/download")).andExpect(request().asyncStarted()).andReturn();
		MvcResult res = mvc.perform(asyncDispatch(async))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("Mi-pack.wastickers")))
			.andReturn();
		Map<String, byte[]> zip = unzip(res.getResponse().getContentAsByteArray());
		assertThat(zip.keySet()).hasSize(6).contains("title.txt", "author.txt", "tray.png");
		assertThat(new String(zip.get("title.txt"))).isEqualTo("Mi pack");
		assertThat(new String(zip.get("author.txt"))).isEqualTo("Ana");
		assertThat(zip.get("tray.png").length).isLessThanOrEqualTo(50_000);
		assertThat(probe(Files.write(fixtures.resolve("tray.png"), zip.get("tray.png")))).isEqualTo("96x96");
		assertThat(zip.keySet().stream().filter(k -> k.endsWith(".webp")).sorted().findFirst().orElseThrow()).startsWith("01_" + id(st, 0));

		JsonNode packs = getJson("/packs");
		assertThat(packs.get("total").asInt()).isEqualTo(1);
		assertThat(packs.get("items").get(0).get("downloads").asInt()).isEqualTo(1);
		assertThat(getJson("/stickers?sort=popular").get("items").get(0).get("uses").asInt()).isEqualTo(1);

		MvcResult ex = mvc.perform(post("/packs/export").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content(draft("Al vuelo", statics, null))).andExpect(request().asyncStarted()).andReturn();
		assertThat(unzip(mvc.perform(asyncDispatch(ex)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()))
			.containsKey("tray.png");

		mvc.perform(delete("/packs/" + packId).with(BEA).with(csrf())).andExpect(status().isForbidden());
		mvc.perform(delete("/packs/" + packId).with(ANA).with(csrf())).andExpect(status().isNoContent());
		mvc.perform(get("/packs/" + packId + "/download")).andExpect(status().isNotFound());
	}

	@Test
	void packWithDeletedStickersCannotBeDownloaded() throws Exception {
		JsonNode st = upload(ANA, List.of(file("1.png", png), file("2.png", png), file("3.png", png)),
				List.of(meta("Uno", null, null), meta("Dos", null, null), meta("Tres", null, null)));
		String packId = json.readTree(postPack(ANA, draft("P", List.of(id(st, 0), id(st, 1), id(st, 2)), null))
			.andReturn().getResponse().getContentAsString()).get("id").asString();
		jdbc.sql("delete from sticker where id = ?::uuid").param(id(st, 2)).update();

		JsonNode p = getJson("/packs").get("items").get(0);
		assertThat(p.get("stickerIds")).hasSize(3);
		assertThat(p.get("stickers")).hasSize(2);
		mvc.perform(get("/packs/" + packId + "/download")).andExpect(status().isConflict());
	}

	@Test
	void onlyTheUploaderCanEditAStickerAndItsFile() throws Exception {
		JsonNode st = upload(ANA, List.of(file("a.png", png)), List.of(meta("Viejo", List.of("uno"), List.of("😀"))));
		String id = id(st, 0);
		String oldUrl = st.get(0).get("url").asString();

		mvc.perform(edit(id, meta("Robado", null, null), null).with(BEA).with(csrf())).andExpect(status().isForbidden());
		mvc.perform(edit(id, meta("  ", null, null), null).with(ANA).with(csrf())).andExpect(status().isBadRequest());

		JsonNode s = json.readTree(mvc.perform(edit(id, meta("Nuevo", List.of("#Dos", "tres"), List.of("🔥")), null).with(ANA).with(csrf()))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(s.get("name").asString()).isEqualTo("Nuevo");
		assertThat(s.get("tags").toString()).isEqualTo("[\"dos\",\"tres\"]");
		assertThat(s.get("emojis").toString()).isEqualTo("[\"🔥\"]");
		assertThat(s.get("url").asString()).isEqualTo(oldUrl);

		long before = countFiles();
		mvc.perform(edit(id, meta("Nuevo", null, null), new MockMultipartFile("file", "x.txt", "text/plain", "hola".getBytes()))
			.with(ANA).with(csrf())).andExpect(status().isUnprocessableContent());
		assertThat(countFiles()).isEqualTo(before);
		assertThat(getJson("/stickers").get("items").get(0).get("tags")).hasSize(2);

		JsonNode g = json.readTree(mvc.perform(edit(id, meta("Animado", null, null), new MockMultipartFile("file", "b.gif", "image/gif", gif))
			.with(ANA).with(csrf())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(g.get("animated").asBoolean()).isTrue();
		assertThat(g.get("format").asString()).isEqualTo("gif");
		assertThat(g.get("url").asString()).isNotEqualTo(oldUrl).endsWith("?v=2");
		assertThat(countFiles()).isEqualTo(before);
		try (var originals = Files.list(storage.resolve("originals"))) {
			assertThat(originals.map(p -> p.getFileName().toString()).filter(n -> n.startsWith(id))).containsExactly(id + ".gif");
		}
		mvc.perform(get(g.get("url").asString().substring("/api".length()))).andExpect(status().isOk());
		assertThat(getJson("/stickers/tags")).isEmpty();
	}

	@Test
	void mixedPacksExportStaticsAsAnimated() throws Exception {
		JsonNode st = upload(ANA, List.of(file("1.png", png), file("2.png", png), file("3.png", png), file("4.gif", gif)),
				List.of(meta("Uno", null, null), meta("Dos", null, null), meta("Tres", null, null), meta("Cuatro", null, null)));
		List<String> ids = List.of(id(st, 0), id(st, 1), id(st, 2), id(st, 3));
		JsonNode pack = json.readTree(postPack(ANA, draft("Mixto", ids, id(st, 0)))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
		assertThat(pack.get("animated").asBoolean()).isTrue();

		Map<String, byte[]> zip = exportZip(draft("Mixto", ids, null));
		for (String id : ids) {
			byte[] webp = zip.entrySet().stream().filter(e -> e.getKey().contains(id)).findFirst().orElseThrow().getValue();
			Path f = Files.write(fixtures.resolve("mixed.webp"), webp);
			assertThat(frames(f)).as(id).isGreaterThan(1);
			assertThat(probe(f)).isEqualTo("512x512");
			assertThat(webp.length).isLessThanOrEqualTo(500_000);
		}
		// En la biblioteca siguen siendo estáticos
		assertThat(getJson("/stickers?type=static").get("total").asInt()).isEqualTo(3);

		Map<String, byte[]> statics = exportZip(draft("Solo estáticos", ids.subList(0, 3), null));
		for (var e : statics.entrySet()) {
			if (e.getKey().endsWith(".webp")) {
				assertThat(frames(Files.write(fixtures.resolve("static.webp"), e.getValue()))).isEqualTo(1);
			}
		}
	}

	@Test
	void stickersAreDeletedOnlyByTheirUploader() throws Exception {
		JsonNode ana = upload(ANA, List.of(file("1.png", png), file("2.png", png), file("3.png", png)),
				List.of(meta("Uno", List.of("x"), null), meta("Dos", List.of("x", "y"), null), meta("Tres", null, null)));
		JsonNode bea = upload(BEA, List.of(file("4.png", png)), List.of(meta("Cuatro", List.of("y"), null)));
		long files = countFiles();

		mvc.perform(delete("/stickers/" + id(ana, 0)).with(BEA).with(csrf())).andExpect(status().isForbidden());
		mvc.perform(delete("/stickers/" + id(ana, 0)).with(ANA).with(csrf())).andExpect(status().isNoContent());
		mvc.perform(delete("/stickers/" + id(ana, 0)).with(ANA).with(csrf())).andExpect(status().isNotFound());
		mvc.perform(get("/files/stickers/" + id(ana, 0) + ".webp")).andExpect(status().isNotFound());

		String body = json.writeValueAsString(Map.of("ids", List.of(id(ana, 1), id(ana, 2), id(bea, 0))));
		mvc.perform(post("/stickers/delete").with(ANA).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
		JsonNode res = json.readTree(mvc.perform(post("/stickers/delete").with(ANA).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(res.get("deleted")).hasSize(2);
		JsonNode left = getJson("/stickers");
		assertThat(left.get("total").asInt()).isEqualTo(1);
		assertThat(left.get("items").get(0).get("name").asString()).isEqualTo("Cuatro");
		assertThat(getJson("/stickers/tags").toString()).isEqualTo("[{\"tag\":\"y\",\"count\":1}]");
		assertThat(countFiles()).isEqualTo(files - 3 * 3); // webp, tray y original
	}

	private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder edit(String id, String meta,
			MockMultipartFile file) {
		var req = multipart(org.springframework.http.HttpMethod.PATCH, "/stickers/" + id);
		if (file != null) {
			req.file(file);
		}
		req.param("meta", meta);
		return req;
	}

	@Test
	void devLoginOnlyRedirectsToTheFrontend() throws Exception {
		mvc.perform(get("/auth/login").param("redirect", "https://evil.com/"))
			.andExpect(status().is3xxRedirection())
			.andExpect(header().string("Location", "http://localhost:5173"));
		mvc.perform(get("/auth/login").param("redirect", "http://localhost:5173/#packs"))
			.andExpect(header().string("Location", "http://localhost:5173/#packs"));
	}

	private JsonNode upload(RequestPostProcessor user, List<MockMultipartFile> files, List<String> metas) throws Exception {
		var req = multipart("/stickers");
		files.forEach(req::file);
		String body = mvc.perform(req.param("meta", metas.toArray(String[]::new)).with(user).with(csrf()))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return json.readTree(body);
	}

	private org.springframework.test.web.servlet.ResultActions postPack(RequestPostProcessor user, String draft) throws Exception {
		return mvc.perform(post("/packs").with(user).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(draft));
	}

	private String draft(String name, List<String> ids, String tray) {
		var m = new HashMap<String, Object>();
		m.put("name", name);
		m.put("publisher", "Ana");
		m.put("stickerIds", ids);
		m.put("trayStickerId", tray);
		return json.writeValueAsString(m);
	}

	private String meta(String name, List<String> tags, List<String> emojis) {
		var m = new HashMap<String, Object>();
		m.put("name", name);
		m.put("tags", tags);
		m.put("emojis", emojis);
		return json.writeValueAsString(m);
	}

	private JsonNode getJson(String url) throws Exception {
		return json.readTree(mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
	}

	private static String id(JsonNode stickers, int i) {
		return stickers.get(i).get("id").asString();
	}

	private static MockMultipartFile file(String name, byte[] bytes) {
		return new MockMultipartFile("files", name, "application/octet-stream", bytes);
	}

	private static Map<String, byte[]> unzip(byte[] bytes) throws IOException {
		var out = new HashMap<String, byte[]>();
		try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
			for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
				out.put(e.getName(), zip.readAllBytes());
			}
		}
		return out;
	}

	private Map<String, byte[]> exportZip(String draft) throws Exception {
		MvcResult ex = mvc.perform(post("/packs/export").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(draft))
			.andExpect(request().asyncStarted()).andReturn();
		return unzip(mvc.perform(asyncDispatch(ex)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
	}

	private static int frames(Path f) throws Exception {
		var p = new ProcessBuilder("ffprobe", "-v", "error", "-select_streams", "v:0", "-count_packets", "-show_entries",
				"stream=nb_read_packets", "-of", "csv=p=0", f.toString()).start();
		String out = new String(p.getInputStream().readAllBytes()).strip();
		p.waitFor();
		return Integer.parseInt(out);
	}

	private static String probe(Path f) throws Exception {
		var p = new ProcessBuilder("ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height",
				"-of", "csv=p=0:s=x", f.toString()).start();
		String out = new String(p.getInputStream().readAllBytes()).strip();
		p.waitFor();
		return out;
	}

	private static void ffmpeg(String... args) throws Exception {
		var cmd = new ArrayList<>(List.of("ffmpeg", "-v", "error", "-y"));
		cmd.addAll(List.of(args));
		var p = new ProcessBuilder(cmd).inheritIO().start();
		assertThat(p.waitFor()).isZero();
	}
}
