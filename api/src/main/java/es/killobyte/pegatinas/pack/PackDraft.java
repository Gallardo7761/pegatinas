package es.killobyte.pegatinas.pack;

import java.util.List;
import java.util.UUID;

public record PackDraft(String name, String publisher, UUID trayStickerId, List<UUID> stickerIds, Boolean animated) {
}
