package es.killobyte.pegatinas.common;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

public final class Cursor {

	private static final String SEP = "\u001f";

	private Cursor() {
	}

	public static String encode(String kind, Object... values) {
		var sb = new StringBuilder(kind);
		for (Object v : values) {
			sb.append(SEP).append(v);
		}
		return Base64.getUrlEncoder().withoutPadding().encodeToString(sb.toString().getBytes(StandardCharsets.UTF_8));
	}

	public static List<String> decode(String cursor, String kind, int size) {
		try {
			var parts = List.of(new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split(SEP, -1));
			if (parts.size() != size + 1 || !parts.getFirst().equals(kind)) {
				throw new IllegalArgumentException();
			}
			return parts.subList(1, parts.size());
		}
		catch (IllegalArgumentException e) {
			throw ApiException.badRequest("Cursor no válido para este listado");
		}
	}
}
