package es.killobyte.pegatinas.sticker;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import es.killobyte.pegatinas.user.UserDto;

/** @param format formato original subido; el fichero servido ({@code url}) siempre es WebP. */
public record StickerDto(
		UUID id,
		String name,
		String url,
		String mime,
		List<String> emojis,
		List<String> tags,
		boolean animated,
		String format,
		UserDto uploader,
		Instant createdAt,
		int uses) {
}
