package es.killobyte.pegatinas.user;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import es.killobyte.pegatinas.common.ApiException;

@Service
public class UserService {

	// Tonos de la paleta killobyte para los avatares (todos legibles con texto blanco)
	private static final List<String> COLORS = List.of("#2c4b3b", "#e2621a", "#1f6b45", "#8f3d10", "#5b6b61", "#3d6b52", "#b5521a");

	private final JdbcClient jdbc;

	UserService(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public UserDto current(Authentication auth) {
		if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "Inicia sesión para continuar");
		}
		return find(auth.getName()).orElseGet(() -> sync(auth));
	}

	public UserDto sync(Authentication auth) {
		Map<String, Object> claims = auth.getPrincipal() instanceof OidcUser oidc ? oidc.getClaims() : Map.of();
		return upsert(auth.getName(), displayName(auth.getName(), claims), (String) claims.get("email"));
	}

	public UserDto upsert(String id, String name, String email) {
		jdbc.sql("""
				insert into app_user (id, name, email, color) values (:id, :name, :email, :color)
				on conflict (id) do update set name = excluded.name, email = excluded.email, last_login_at = now()
				""")
			.param("id", id)
			.param("name", name)
			.param("email", email)
			.param("color", COLORS.get(Math.floorMod(id.hashCode(), COLORS.size())))
			.update();
		return find(id).orElseThrow();
	}

	public Optional<UserDto> find(String id) {
		return jdbc.sql("select id, name, email, color from app_user where id = ?")
			.param(id)
			.query((rs, i) -> new UserDto(rs.getString("id"), rs.getString("name"), rs.getString("email"), rs.getString("color")))
			.optional();
	}

	private static String displayName(String sub, Map<String, Object> claims) {
		for (String key : List.of("name", "preferred_username", "nickname", "given_name", "email")) {
			if (claims.get(key) instanceof String s && !s.isBlank()) {
				return s.length() > 255 ? s.substring(0, 255) : s;
			}
		}
		return sub;
	}
}
