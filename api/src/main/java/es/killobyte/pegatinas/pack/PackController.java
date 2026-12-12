package es.killobyte.pegatinas.pack;

import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import es.killobyte.pegatinas.common.Page;
import es.killobyte.pegatinas.user.UserService;

@RestController
@RequestMapping("/packs")
class PackController {

	private static final MediaType WASTICKERS = MediaType.parseMediaType("application/zip");

	private final PackService packs;
	private final UserService users;
	private final WaStickers wa;

	PackController(PackService packs, UserService users, WaStickers wa) {
		this.packs = packs;
		this.users = users;
		this.wa = wa;
	}

	@GetMapping
	Page<PackDto> list(@RequestParam(required = false) String cursor, @RequestParam(required = false) Integer limit) {
		return packs.list(cursor, limit);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	PackDto create(@RequestBody PackDraft draft, Authentication auth) {
		return packs.create(users.current(auth), draft);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable UUID id, Authentication auth) {
		packs.delete(users.current(auth), id);
	}

	@GetMapping("/{id}/download")
	ResponseEntity<StreamingResponseBody> download(@PathVariable UUID id) {
		return zip(packs.download(id));
	}

	@PostMapping("/export")
	ResponseEntity<StreamingResponseBody> export(@RequestBody PackDraft draft) {
		return zip(packs.export(draft));
	}

	private ResponseEntity<StreamingResponseBody> zip(PackService.Export e) {
		var disposition = ContentDisposition.attachment().filename(WaStickers.filename(e.name())).build();
		return ResponseEntity.ok()
			.contentType(WASTICKERS)
			.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
			.header(HttpHeaders.CACHE_CONTROL, "no-store")
			.body(out -> wa.write(e.name(), e.publisher(), e.tray(), e.stickers(), out));
	}
}
