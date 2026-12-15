package es.killobyte.pegatinas.media;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import es.killobyte.pegatinas.config.PegatinasProperties;

/**
 * Ficheros en disco:
 * <pre>
 * stickers/{id}.webp   sticker final (512×512, límites de WhatsApp)
 * trays/{id}.png       icono 96×96 por si el sticker es el del pack
 * originals/{id}.{ext} lo que se subió, por si algún día hay que reconvertir
 * tmp/                 subidas a medias (mismo disco: los move son atómicos)
 * </pre>
 */
@Component
public class Storage {

	private final Path stickers;
	private final Path trays;
	private final Path originals;
	private final Path tmp;

	Storage(PegatinasProperties props) {
		Path root = props.storageDir().toAbsolutePath().normalize();
		this.stickers = root.resolve("stickers");
		this.trays = root.resolve("trays");
		this.originals = root.resolve("originals");
		this.tmp = root.resolve("tmp");
		try {
			for (Path dir : new Path[] { stickers, trays, originals, tmp }) {
				Files.createDirectories(dir);
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("No se puede preparar el almacenamiento en " + root, e);
		}
	}

	public Path sticker(UUID id) {
		return stickers.resolve(id + ".webp");
	}

	public Path tray(UUID id) {
		return trays.resolve(id + ".png");
	}

	public Path original(UUID id, String ext) {
		return originals.resolve(id + "." + ext);
	}

	public Path newTemp(String suffix) {
		try {
			return Files.createTempFile(tmp, "up-", suffix);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public void publish(Path tmp, Path target) throws IOException {
		Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		try {
			Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("rw-r--r--"));
		}
		catch (UnsupportedOperationException ignored) {
			// sistema de ficheros sin permisos POSIX
		}
	}

	public void replace(UUID from, UUID to) throws IOException {
		publish(sticker(from), sticker(to));
		publish(tray(from), tray(to));
		List<Path> old;
		List<Path> fresh;
		try (var files = Files.list(originals)) {
			var all = files.toList();
			old = all.stream().filter(p -> p.getFileName().toString().startsWith(to + ".")).toList();
			fresh = all.stream().filter(p -> p.getFileName().toString().startsWith(from + ".")).toList();
		}
		old.forEach(Storage::deleteQuietly);
		for (Path p : fresh) {
			String ext = p.getFileName().toString().substring(from.toString().length() + 1);
			publish(p, original(to, ext));
		}
	}

	public void delete(UUID id) {
		try (var files = Files.list(originals)) {
			deleteQuietly(sticker(id));
			deleteQuietly(tray(id));
			files.filter(p -> p.getFileName().toString().startsWith(id + ".")).forEach(Storage::deleteQuietly);
		}
		catch (IOException ignored) {
		}
	}

	public static void deleteQuietly(Path p) {
		try {
			Files.deleteIfExists(p);
		}
		catch (IOException ignored) {
		}
	}
}
