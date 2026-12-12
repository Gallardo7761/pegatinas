package es.killobyte.pegatinas.sticker;

public record StickerQuery(String q, String type, String tag, String uploader, String sort, String cursor, Integer limit) {

	static final int DEFAULT_LIMIT = 24;
	static final int MAX_LIMIT = 60;

	int pageSize() {
		return limit == null ? DEFAULT_LIMIT : Math.clamp(limit, 1, MAX_LIMIT);
	}

	boolean popular() {
		return "popular".equals(sort);
	}
}
