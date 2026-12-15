package es.killobyte.pegatinas.sticker;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import es.killobyte.pegatinas.common.ApiException;
import es.killobyte.pegatinas.common.Page;
import es.killobyte.pegatinas.config.PegatinasProperties;
import es.killobyte.pegatinas.media.MediaException;
import es.killobyte.pegatinas.media.MediaService;
import es.killobyte.pegatinas.media.Storage;
import es.killobyte.pegatinas.user.UserDto;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class StickerService {

	static final int MAX_TAGS = 10;
	static final int MAX_TAG_LENGTH = 40;
	static final int MAX_EMOJIS = 3;
	static final int MAX_BATCH_DELETE = 200;

	private final StickerStore store;
	private final MediaService media;
	private final Storage storage;
	private final TransactionTemplate tx;
	private final ObjectMapper json;
	private final int maxFiles;

	StickerService(StickerStore store, MediaService media, Storage storage, TransactionTemplate tx, ObjectMapper json,
			PegatinasProperties props) {
		this.store = store;
		this.media = media;
		this.storage = storage;
		this.tx = tx;
		this.json = json;
		this.maxFiles = props.media().maxFiles();
	}

	public Page<StickerDto> list(StickerQuery q) {
		return store.list(q);
	}

	public record Facets(List<StickerStore.TagCount> tags, List<UserDto> uploaders) {
	}

	public Facets facets() {
		return new Facets(store.topTags(14), store.uploaders());
	}

	record Meta(String name, List<String> tags, List<String> emojis, Boolean animated) {
	}

	public List<StickerDto> upload(UserDto user, List<MultipartFile> files, List<String> metas) {
		if (files == null || files.isEmpty()) {
			throw ApiException.badRequest("No has mandado ningún fichero");
		}
		if (files.size() > maxFiles) {
			throw ApiException.badRequest("Como mucho " + maxFiles + " stickers por subida");
		}
		if (metas == null || metas.size() != files.size()) {
			throw ApiException.badRequest("Falta la información (meta) de algún fichero");
		}

		var created = new ArrayList<StickerStore.NewSticker>();
		try {
			Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
			for (int i = 0; i < files.size(); i++) {
				MultipartFile file = files.get(i);
				Meta meta = parse(metas.get(i));
				UUID id = UUID.randomUUID();
				Path tmp = storage.newTemp(".upload");
				try {
					file.transferTo(tmp);
					MediaService.Result r = media.convert(tmp, id);
					created.add(new StickerStore.NewSticker(id, name(meta, file), emojis(meta), tags(meta), r.animated(),
							r.format(), r.sizeBytes(), user.id(), now.minus(i, ChronoUnit.MICROS)));
				}
				catch (MediaException e) {
					throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "«" + label(file, meta) + "»: " + e.getMessage());
				}
				catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				finally {
					Storage.deleteQuietly(tmp);
				}
			}
			tx.executeWithoutResult(s -> created.forEach(store::insert));
		}
		catch (RuntimeException e) {
			created.forEach(s -> storage.delete(s.id()));
			throw e;
		}
		var byId = store.findAll(created.stream().map(StickerStore.NewSticker::id).toList());
		return created.stream().map(c -> byId.stream().filter(s -> s.id().equals(c.id())).findFirst().orElseThrow()).toList();
	}

	public List<StickerStore.TagCount> tags() {
		return store.allTags();
	}

	public StickerDto update(UserDto user, UUID id, String rawMeta, MultipartFile file) {
		StickerStore.Owned current = owned(user, id, "editarlo");
		Meta meta = parse(rawMeta == null ? "{}" : rawMeta);
		String name = meta.name() == null ? "" : meta.name().strip().replaceAll("\\s+", " ");
		if (name.isEmpty()) {
			throw ApiException.badRequest("El nombre no puede quedar vacío");
		}
		String cleanName = name.length() > 128 ? name.substring(0, 128) : name;

		// El fichero nuevo se convierte con otro id y solo pisa al actual si todo va bien
		UUID fresh = UUID.randomUUID();
		try {
			MediaService.Result converted = file == null || file.isEmpty() ? null : convert(file, fresh, cleanName);
			if (converted != null && converted.animated() != current.animated()) {
				List<String> packs = store.packsOfOtherType(id, converted.animated());
				if (!packs.isEmpty()) {
					throw new ApiException(HttpStatus.CONFLICT, "Está en %s «%s», que es %s: WhatsApp no deja mezclar animados y estáticos"
						.formatted(packs.size() == 1 ? "el pack" : "los packs", String.join("», «", packs),
								current.animated() ? "animado" : "estático"));
				}
			}
			tx.executeWithoutResult(s -> {
				store.updateMeta(id, cleanName, emojis(meta), tags(meta));
				if (converted != null) {
					store.updateFile(id, converted.animated(), converted.format(), converted.sizeBytes());
					try {
						storage.replace(fresh, id);
					}
					catch (IOException e) {
						throw new UncheckedIOException(e);
					}
				}
			});
		}
		finally {
			storage.delete(fresh);
		}
		return store.findAll(List.of(id)).getFirst();
	}

	public void delete(UserDto user, UUID id) {
		owned(user, id, "borrarlo");
		delete(user, List.of(id));
	}

	/** Ignora los que no sean de {@code user}. */
	public List<UUID> delete(UserDto user, List<UUID> ids) {
		if (ids == null || ids.stream().anyMatch(java.util.Objects::isNull)) {
			throw ApiException.badRequest("Faltan los stickers a borrar");
		}
		if (ids.size() > MAX_BATCH_DELETE) {
			throw ApiException.badRequest("Como mucho " + MAX_BATCH_DELETE + " stickers de una vez");
		}
		List<UUID> deleted = tx.execute(s -> store.deleteOwned(new LinkedHashSet<>(ids), user.id()));
		deleted.forEach(storage::delete);
		return deleted;
	}

	private StickerStore.Owned owned(UserDto user, UUID id, String action) {
		StickerStore.Owned s = store.owned(id).orElseThrow(() -> ApiException.notFound("Ese sticker no existe"));
		if (!s.uploaderId().equals(user.id())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "Solo quien subió el sticker puede " + action);
		}
		return s;
	}

	private MediaService.Result convert(MultipartFile file, UUID id, String label) {
		Path tmp = storage.newTemp(".upload");
		try {
			file.transferTo(tmp);
			return media.convert(tmp, id);
		}
		catch (MediaException e) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "«" + label + "»: " + e.getMessage());
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		finally {
			Storage.deleteQuietly(tmp);
		}
	}

	private Meta parse(String raw) {
		try {
			Meta m = json.readValue(raw, Meta.class);
			return m == null ? new Meta(null, null, null, null) : m;
		}
		catch (JacksonException e) {
			throw ApiException.badRequest("Información (meta) mal formada");
		}
	}

	private static String name(Meta meta, MultipartFile file) {
		String n = meta.name();
		if (n == null || n.isBlank()) {
			n = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().replaceFirst("\\.[^.]+$", "").replaceAll("[-_]+", " ");
		}
		n = n.strip().replaceAll("\\s+", " ");
		if (n.isEmpty()) {
			n = "Sin nombre";
		}
		return n.length() > 128 ? n.substring(0, 128) : n;
	}

	static List<String> tags(Meta meta) {
		if (meta.tags() == null) {
			return List.of();
		}
		var out = new LinkedHashSet<String>();
		for (String t : meta.tags()) {
			if (t == null) {
				continue;
			}
			String clean = t.strip().replaceFirst("^#+", "").replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
			if (!clean.isEmpty()) {
				out.add(clean.length() > MAX_TAG_LENGTH ? clean.substring(0, MAX_TAG_LENGTH) : clean);
			}
		}
		return out.stream().limit(MAX_TAGS).toList();
	}

	static List<String> emojis(Meta meta) {
		if (meta.emojis() == null) {
			return List.of();
		}
		return meta.emojis().stream().filter(e -> e != null && !e.isBlank() && e.length() <= 32).map(String::strip).distinct()
			.limit(MAX_EMOJIS).toList();
	}

	private static String label(MultipartFile file, Meta meta) {
		if (meta.name() != null && !meta.name().isBlank()) {
			return meta.name().strip();
		}
		return file.getOriginalFilename() == null ? "fichero" : file.getOriginalFilename();
	}
}
