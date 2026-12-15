package es.killobyte.pegatinas.sticker;

import java.nio.file.Files;
import java.time.Duration;
import java.util.UUID;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import es.killobyte.pegatinas.media.Storage;

/** Caché inmutable: al sustituir el fichero cambia el ?v= de la URL. */
@RestController
class FileController {

	private static final MediaType WEBP = MediaType.parseMediaType("image/webp");

	private final Storage storage;

	FileController(Storage storage) {
		this.storage = storage;
	}

	@GetMapping("/files/stickers/{id}.webp")
	ResponseEntity<Resource> sticker(@PathVariable UUID id) {
		var path = storage.sticker(id);
		if (!Files.isRegularFile(path)) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.ok()
			.contentType(WEBP)
			.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
			.body(new FileSystemResource(path));
	}
}
