package es.killobyte.pegatinas.pack;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import es.killobyte.pegatinas.common.ApiException;
import es.killobyte.pegatinas.common.Cursor;
import es.killobyte.pegatinas.common.Page;
import es.killobyte.pegatinas.sticker.StickerDto;
import es.killobyte.pegatinas.sticker.StickerStore;
import es.killobyte.pegatinas.user.UserDto;

@Service
public class PackService {

	// Reglas de WhatsApp
	static final int MIN = 3;
	static final int MAX = 30;
	static final int MAX_TEXT = 128;

	static final int DEFAULT_LIMIT = 12;
	static final int MAX_LIMIT = 50;

	private final PackStore packs;
	private final StickerStore stickers;
	private final TransactionTemplate tx;

	PackService(PackStore packs, StickerStore stickers, TransactionTemplate tx) {
		this.packs = packs;
		this.stickers = stickers;
		this.tx = tx;
	}

	public Page<PackDto> list(String cursor, Integer limit) {
		int size = limit == null ? DEFAULT_LIMIT : Math.clamp(limit, 1, MAX_LIMIT);
		Instant at = null;
		UUID id = null;
		if (cursor != null && !cursor.isBlank()) {
			var c = Cursor.decode(cursor, "packs", 2);
			try {
				at = Instant.parse(c.get(0));
				id = UUID.fromString(c.get(1));
			}
			catch (RuntimeException e) {
				throw ApiException.badRequest("Cursor no válido");
			}
		}
		List<PackStore.Row> rows = packs.page(at, id, size);
		String next = null;
		if (rows.size() > size) {
			rows = rows.subList(0, size);
			next = Cursor.encode("packs", rows.getLast().createdAt(), rows.getLast().id());
		}
		return new Page<>(resolve(rows), next, packs.count());
	}

	public PackDto create(UserDto user, PackDraft draft) {
		Valid v = validate(draft);
		var row = new PackStore.Row(UUID.randomUUID(), v.name(), v.publisher(), v.tray().id(),
				v.stickers().stream().map(StickerDto::id).toList(), v.animated(), user,
				Instant.now().truncatedTo(ChronoUnit.MICROS), 0);
		packs.insert(row);
		return resolve(List.of(row)).getFirst();
	}

	public void delete(UserDto user, UUID id) {
		PackStore.Row row = packs.find(id).orElseThrow(() -> ApiException.notFound("Ese pack no existe"));
		if (!row.createdBy().id().equals(user.id())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "Solo quien creó el pack puede borrarlo");
		}
		packs.delete(id);
	}

	public record Export(String name, String publisher, StickerDto tray, List<StickerDto> stickers) {
	}

	public Export download(UUID id) {
		PackStore.Row row = packs.find(id).orElseThrow(() -> ApiException.notFound("Ese pack no existe"));
		PackDto pack = resolve(List.of(row)).getFirst();
		if (pack.stickers().size() < MIN) {
			throw new ApiException(HttpStatus.CONFLICT,
					"A este pack le quedan %d stickers (se han borrado de la biblioteca) y WhatsApp pide al menos %d"
						.formatted(pack.stickers().size(), MIN));
		}
		StickerDto tray = pack.stickers().stream().filter(s -> s.id().equals(row.trayStickerId())).findFirst()
			.orElse(pack.stickers().getFirst());
		tx.executeWithoutResult(s -> {
			packs.incrementDownloads(id);
			stickers.incrementUses(pack.stickers().stream().map(StickerDto::id).toList());
		});
		return new Export(pack.name(), pack.publisher(), tray, pack.stickers());
	}

	public Export export(PackDraft draft) {
		Valid v = validate(draft);
		stickers.incrementUses(v.stickers().stream().map(StickerDto::id).toList());
		return new Export(v.name(), v.publisher(), v.tray(), v.stickers());
	}

	private record Valid(String name, String publisher, StickerDto tray, List<StickerDto> stickers, boolean animated) {
	}

	private Valid validate(PackDraft d) {
		if (d == null) {
			throw ApiException.badRequest("Falta el pack");
		}
		String name = text(d.name(), "nombre");
		String publisher = text(d.publisher(), "autor");
		if (d.stickerIds() == null || d.stickerIds().contains(null)) {
			throw ApiException.badRequest("Faltan los stickers del pack");
		}
		var ids = new LinkedHashSet<>(d.stickerIds());
		if (ids.size() < MIN || ids.size() > MAX) {
			throw ApiException.badRequest("Un pack lleva entre %d y %d stickers (tiene %d)".formatted(MIN, MAX, ids.size()));
		}
		Map<UUID, StickerDto> found = stickers.findAll(ids).stream().collect(Collectors.toMap(StickerDto::id, Function.identity()));
		if (found.size() != ids.size()) {
			throw ApiException.badRequest("Algún sticker ya no existe en la biblioteca; quítalo del pack");
		}
		var ordered = new ArrayList<StickerDto>(ids.size());
		ids.forEach(id -> ordered.add(found.get(id)));
		boolean animated = ordered.getFirst().animated();
		if (ordered.stream().anyMatch(s -> s.animated() != animated)) {
			throw ApiException.badRequest("WhatsApp no deja mezclar stickers animados y estáticos en un pack");
		}
		if (d.animated() != null && d.animated() != animated) {
			throw ApiException.badRequest("El pack dice ser " + (d.animated() ? "animado" : "estático") + " pero sus stickers no");
		}
		StickerDto tray = d.trayStickerId() == null ? ordered.getFirst() : found.get(d.trayStickerId());
		if (tray == null) {
			throw ApiException.badRequest("El icono del pack tiene que ser uno de sus stickers");
		}
		return new Valid(name, publisher, tray, List.copyOf(ordered), animated);
	}

	private static String text(String value, String field) {
		String v = value == null ? "" : value.strip().replaceAll("\\s+", " ");
		if (v.isEmpty()) {
			throw ApiException.badRequest("Falta el " + field + " del pack");
		}
		if (v.codePointCount(0, v.length()) > MAX_TEXT) {
			throw ApiException.badRequest("El " + field + " del pack no puede pasar de " + MAX_TEXT + " caracteres");
		}
		return v;
	}

	private List<PackDto> resolve(List<PackStore.Row> rows) {
		var all = rows.stream().flatMap(r -> r.stickerIds().stream()).collect(Collectors.toSet());
		Map<UUID, StickerDto> byId = stickers.findAll(all).stream().collect(Collectors.toMap(StickerDto::id, Function.identity()));
		return rows.stream()
			.map(r -> new PackDto(r.id(), r.name(), r.publisher(), r.trayStickerId(), r.stickerIds(), r.animated(), r.createdBy(),
					r.createdAt(), r.downloads(), r.stickerIds().stream().map(byId::get).filter(s -> s != null).toList()))
			.toList();
	}
}
