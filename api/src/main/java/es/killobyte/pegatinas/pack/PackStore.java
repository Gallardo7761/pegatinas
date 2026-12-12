package es.killobyte.pegatinas.pack;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import es.killobyte.pegatinas.user.UserDto;

@Repository
class PackStore {

	static final String SELECT = """
			select p.id, p.name, p.publisher, p.tray_sticker_id, p.sticker_ids, p.animated, p.created_at, p.downloads,
			       u.id as u_id, u.name as u_name, u.color as u_color
			from pack p join app_user u on u.id = p.created_by
			""";

	/** Fila sin stickers resueltos. */
	record Row(UUID id, String name, String publisher, UUID trayStickerId, List<UUID> stickerIds, boolean animated,
			UserDto createdBy, Instant createdAt, int downloads) {
	}

	private final JdbcClient jdbc;

	PackStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	void insert(Row p) {
		jdbc.sql("""
				insert into pack (id, name, publisher, tray_sticker_id, sticker_ids, animated, created_by, created_at)
				values (:id, :name, :publisher, :tray, :stickers, :animated, :createdBy, :createdAt)
				""")
			.param("id", p.id())
			.param("name", p.name())
			.param("publisher", p.publisher())
			.param("tray", p.trayStickerId())
			.param("stickers", p.stickerIds().toArray(UUID[]::new))
			.param("animated", p.animated())
			.param("createdBy", p.createdBy().id())
			.param("createdAt", p.createdAt().atOffset(ZoneOffset.UTC))
			.update();
	}

	/** Página de keyset (created_at, id); pide limit + 1 filas para saber si hay más. */
	List<Row> page(Instant afterAt, UUID afterId, int limit) {
		String where = afterAt == null ? "" : " where (p.created_at, p.id) < (:at, :id)";
		var spec = jdbc.sql(SELECT + where + " order by p.created_at desc, p.id desc limit :limit").param("limit", limit + 1);
		if (afterAt != null) {
			spec = spec.param("at", afterAt.atOffset(ZoneOffset.UTC)).param("id", afterId);
		}
		return spec.query(PackStore::map).list();
	}

	long count() {
		return jdbc.sql("select count(*) from pack").query(Long.class).single();
	}

	Optional<Row> find(UUID id) {
		return jdbc.sql(SELECT + " where p.id = ?").param(id).query(PackStore::map).optional();
	}

	void delete(UUID id) {
		jdbc.sql("delete from pack where id = ?").param(id).update();
	}

	void incrementDownloads(UUID id) {
		jdbc.sql("update pack set downloads = downloads + 1 where id = ?").param(id).update();
	}

	private static Row map(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
		return new Row(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("publisher"),
				rs.getObject("tray_sticker_id", UUID.class), Arrays.asList((UUID[]) rs.getArray("sticker_ids").getArray()),
				rs.getBoolean("animated"), new UserDto(rs.getString("u_id"), rs.getString("u_name"), null, rs.getString("u_color")),
				rs.getObject("created_at", OffsetDateTime.class).toInstant(), rs.getInt("downloads"));
	}
}
