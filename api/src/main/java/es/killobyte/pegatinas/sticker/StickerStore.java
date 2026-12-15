package es.killobyte.pegatinas.sticker;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import es.killobyte.pegatinas.common.ApiException;
import es.killobyte.pegatinas.common.Cursor;
import es.killobyte.pegatinas.common.Page;
import es.killobyte.pegatinas.common.Urls;
import es.killobyte.pegatinas.user.UserDto;

@Repository
public class StickerStore {

	private static final String SELECT = """
			select s.id, s.name, s.emojis, s.tags, s.animated, s.format, s.created_at, s.uses, s.version,
			       u.id as u_id, u.name as u_name, u.color as u_color
			from sticker s join app_user u on u.id = s.uploader_id
			""";

	private final JdbcClient jdbc;
	private final Urls urls;

	StickerStore(JdbcClient jdbc, Urls urls) {
		this.jdbc = jdbc;
		this.urls = urls;
	}

	record NewSticker(UUID id, String name, List<String> emojis, List<String> tags, boolean animated, String format,
			long sizeBytes, String uploaderId, Instant createdAt) {
	}

	void insert(NewSticker s) {
		jdbc.sql("""
				insert into sticker (id, name, emojis, tags, animated, format, size_bytes, uploader_id, created_at)
				values (:id, :name, :emojis, :tags, :animated, :format, :size, :uploader, :createdAt)
				""")
			.param("id", s.id())
			.param("name", s.name())
			.param("emojis", s.emojis().toArray(String[]::new))
			.param("tags", s.tags().toArray(String[]::new))
			.param("animated", s.animated())
			.param("format", s.format())
			.param("size", (int) s.sizeBytes())
			.param("uploader", s.uploaderId())
			.param("createdAt", ts(s.createdAt()))
			.update();
	}

	public Page<StickerDto> list(StickerQuery q) {
		var where = new ArrayList<String>();
		var params = new LinkedHashMap<String, Object>();
		filters(q, where, params);
		String countSql = "select count(*) from sticker s" + clause(where);
		long total = bind(jdbc.sql(countSql), params).query(Long.class).single();

		String kind = q.popular() ? "popular" : "recent";
		if (q.cursor() != null && !q.cursor().isBlank()) {
			if (q.popular()) {
				var c = Cursor.decode(q.cursor(), kind, 3);
				where.add("(s.uses, s.created_at, s.id) < (:cUses, :cAt, :cId)");
				params.put("cUses", parseInt(c.get(0)));
				params.put("cAt", ts(parseInstant(c.get(1))));
				params.put("cId", parseUuid(c.get(2)));
			}
			else {
				var c = Cursor.decode(q.cursor(), kind, 2);
				where.add("(s.created_at, s.id) < (:cAt, :cId)");
				params.put("cAt", ts(parseInstant(c.get(0))));
				params.put("cId", parseUuid(c.get(1)));
			}
		}
		String order = q.popular() ? " order by s.uses desc, s.created_at desc, s.id desc" : " order by s.created_at desc, s.id desc";
		int size = q.pageSize();
		params.put("limit", size + 1);
		List<StickerDto> rows = bind(jdbc.sql(SELECT + clause(where) + order + " limit :limit"), params).query(this::map).list();

		String next = null;
		if (rows.size() > size) {
			rows = rows.subList(0, size);
			StickerDto last = rows.getLast();
			next = q.popular() ? Cursor.encode(kind, last.uses(), last.createdAt(), last.id())
					: Cursor.encode(kind, last.createdAt(), last.id());
		}
		return new Page<>(List.copyOf(rows), next, total);
	}

	private static void filters(StickerQuery q, List<String> where, Map<String, Object> params) {
		if ("animated".equals(q.type()) || "static".equals(q.type())) {
			where.add("s.animated = :animated");
			params.put("animated", "animated".equals(q.type()));
		}
		if (q.tag() != null && !q.tag().isBlank()) {
			where.add(":tag = any(s.tags)");
			params.put("tag", q.tag().trim().toLowerCase());
		}
		if (q.uploader() != null && !q.uploader().isBlank()) {
			where.add("s.uploader_id = :uploader");
			params.put("uploader", q.uploader());
		}
		if (q.q() != null && !q.q().isBlank()) {
			String needle = q.q().trim();
			// Nombre o etiqueta que contenga el texto, o sticker cuyo emoji aparezca en lo buscado
			where.add("""
					(s.name ilike :like or exists (select 1 from unnest(s.tags) t where t ilike :like)
					 or exists (select 1 from unnest(s.emojis) e where strpos(:needle, e) > 0))""");
			params.put("like", "%" + needle.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
			params.put("needle", needle);
		}
	}

	public List<StickerDto> findAll(Collection<UUID> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return jdbc.sql(SELECT + " where s.id = any(:ids)").param("ids", ids.toArray(UUID[]::new)).query(this::map).list();
	}

	public record TagCount(String tag, long count) {
	}

	List<TagCount> topTags(int limit) {
		return jdbc.sql("select t, count(*) as n from sticker, unnest(tags) t group by t order by n desc, t limit ?")
			.param(limit)
			.query((rs, i) -> new TagCount(rs.getString("t"), rs.getLong("n")))
			.list();
	}

	List<UserDto> uploaders() {
		return jdbc.sql("select u.id, u.name, u.color from app_user u where exists (select 1 from sticker s where s.uploader_id = u.id) order by u.name")
			.query((rs, i) -> new UserDto(rs.getString("id"), rs.getString("name"), null, rs.getString("color")))
			.list();
	}

	record Owned(UUID id, String uploaderId, boolean animated) {
	}

	Optional<Owned> owned(UUID id) {
		return jdbc.sql("select id, uploader_id, animated from sticker where id = ?")
			.param(id)
			.query((rs, i) -> new Owned(rs.getObject("id", UUID.class), rs.getString("uploader_id"), rs.getBoolean("animated")))
			.optional();
	}

	void updateMeta(UUID id, String name, List<String> emojis, List<String> tags) {
		jdbc.sql("update sticker set name = :name, emojis = :emojis, tags = :tags where id = :id")
			.param("id", id)
			.param("name", name)
			.param("emojis", emojis.toArray(String[]::new))
			.param("tags", tags.toArray(String[]::new))
			.update();
	}

	void updateFile(UUID id, boolean animated, String format, long sizeBytes) {
		jdbc.sql("update sticker set animated = :animated, format = :format, size_bytes = :size, version = version + 1 where id = :id")
			.param("id", id)
			.param("animated", animated)
			.param("format", format)
			.param("size", (int) sizeBytes)
			.update();
	}

	List<String> packsOfOtherType(UUID id, boolean animated) {
		return jdbc.sql("select name from pack where :id = any(sticker_ids) and animated <> :animated order by created_at")
			.param("id", id)
			.param("animated", animated)
			.query(String.class)
			.list();
	}

	List<UUID> deleteOwned(Collection<UUID> ids, String uploaderId) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("delete from sticker where id = any(:ids) and uploader_id = :uploader returning id")
			.param("ids", ids.toArray(UUID[]::new))
			.param("uploader", uploaderId)
			.query(UUID.class)
			.list();
	}

	List<TagCount> allTags() {
		return jdbc.sql("select t, count(*) as n from sticker, unnest(tags) t group by t order by n desc, t")
			.query((rs, i) -> new TagCount(rs.getString("t"), rs.getLong("n")))
			.list();
	}

	public void incrementUses(Collection<UUID> ids) {
		if (!ids.isEmpty()) {
			jdbc.sql("update sticker set uses = uses + 1 where id = any(:ids)").param("ids", ids.toArray(UUID[]::new)).update();
		}
	}

	private StickerDto map(ResultSet rs, int i) throws SQLException {
		UUID id = rs.getObject("id", UUID.class);
		return new StickerDto(id, rs.getString("name"), urls.sticker(id, rs.getInt("version")), "image/webp",
				List.of((String[]) rs.getArray("emojis").getArray()), List.of((String[]) rs.getArray("tags").getArray()),
				rs.getBoolean("animated"), rs.getString("format"),
				new UserDto(rs.getString("u_id"), rs.getString("u_name"), null, rs.getString("u_color")),
				rs.getObject("created_at", OffsetDateTime.class).toInstant(), rs.getInt("uses"));
	}

	private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec spec, Map<String, Object> params) {
		return spec.params(params);
	}

	private static String clause(List<String> where) {
		return where.isEmpty() ? "" : " where " + String.join(" and ", where);
	}

	static OffsetDateTime ts(Instant i) {
		return i.atOffset(ZoneOffset.UTC);
	}

	private static Instant parseInstant(String s) {
		try {
			return Instant.parse(s);
		}
		catch (RuntimeException e) {
			throw ApiException.badRequest("Cursor no válido");
		}
	}

	private static UUID parseUuid(String s) {
		try {
			return UUID.fromString(s);
		}
		catch (RuntimeException e) {
			throw ApiException.badRequest("Cursor no válido");
		}
	}

	private static int parseInt(String s) {
		try {
			return Integer.parseInt(s);
		}
		catch (RuntimeException e) {
			throw ApiException.badRequest("Cursor no válido");
		}
	}
}
