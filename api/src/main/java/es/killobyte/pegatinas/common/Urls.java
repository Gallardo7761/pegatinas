package es.killobyte.pegatinas.common;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class Urls {

	private final String base;

	Urls(@Value("${server.servlet.context-path:}") String contextPath) {
		this.base = contextPath;
	}

	public String sticker(UUID id, int version) {
		return base + "/files/stickers/" + id + ".webp" + (version > 1 ? "?v=" + version : "");
	}
}
