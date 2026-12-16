package es.killobyte.pegatinas.pack;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.stereotype.Component;

import es.killobyte.pegatinas.media.AnimatedWebp;
import es.killobyte.pegatinas.media.Storage;
import es.killobyte.pegatinas.sticker.StickerDto;

/**
 * .wastickers: ZIP con title.txt, author.txt, tray.png (96×96) y los .webp.
 * WhatsApp no deja mezclar tipos en un pack, así que en uno mixto los estáticos van como animados.
 */
@Component
class WaStickers {

	private final Storage storage;

	WaStickers(Storage storage) {
		this.storage = storage;
	}

	void write(String title, String author, StickerDto tray, List<StickerDto> stickers, OutputStream out) throws IOException {
		try (var zip = new ZipOutputStream(out)) {
			zip.setLevel(1);
			text(zip, "title.txt", title);
			text(zip, "author.txt", author);
			file(zip, "tray.png", storage.tray(tray.id()));
			var animated = new ArrayList<Boolean>(stickers.size());
			for (StickerDto s : stickers) {
				animated.add(AnimatedWebp.isAnimated(storage.sticker(s.id())));
			}
			boolean mixed = animated.contains(true) && animated.contains(false);
			for (int i = 0; i < stickers.size(); i++) {
				StickerDto s = stickers.get(i);
				String name = "%02d_%s.webp".formatted(i + 1, s.id());
				if (mixed && !animated.get(i)) {
					zip.putNextEntry(new ZipEntry(name));
					zip.write(AnimatedWebp.fromStatic(Files.readAllBytes(storage.sticker(s.id()))));
					zip.closeEntry();
				}
				else {
					file(zip, name, storage.sticker(s.id()));
				}
			}
		}
	}

	private static void text(ZipOutputStream zip, String name, String value) throws IOException {
		zip.putNextEntry(new ZipEntry(name));
		zip.write(value.getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	private static void file(ZipOutputStream zip, String name, java.nio.file.Path path) throws IOException {
		zip.putNextEntry(new ZipEntry(name));
		Files.copy(path, zip);
		zip.closeEntry();
	}

	static String filename(String name) {
		String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
			.replaceAll("[^A-Za-z0-9 ._-]", "").strip().replaceAll("\\s+", "-");
		return (ascii.isEmpty() ? "pack" : ascii.length() > 60 ? ascii.substring(0, 60) : ascii) + ".wastickers";
	}
}
