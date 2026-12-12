package es.killobyte.pegatinas.pack;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import es.killobyte.pegatinas.sticker.StickerDto;
import es.killobyte.pegatinas.user.UserDto;

/**
 * @param stickerIds los guardados, en orden (aunque alguno ya no exista)
 * @param stickers   los que siguen existiendo, en ese mismo orden
 */
public record PackDto(UUID id, String name, String publisher, UUID trayStickerId, List<UUID> stickerIds, boolean animated,
		UserDto createdBy, Instant createdAt, int downloads, List<StickerDto> stickers) {
}
