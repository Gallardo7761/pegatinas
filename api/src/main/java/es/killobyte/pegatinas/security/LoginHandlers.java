package es.killobyte.pegatinas.security;

import java.io.IOException;
import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import es.killobyte.pegatinas.config.PegatinasProperties;
import es.killobyte.pegatinas.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
class LoginHandlers {

	static final String REDIRECT_ATTR = "pegatinas.redirect";
	private static final Logger log = LoggerFactory.getLogger(LoginHandlers.class);

	private final PegatinasProperties props;
	private final UserService users;

	LoginHandlers(PegatinasProperties props, UserService users) {
		this.props = props;
		this.users = users;
	}

	void onSuccess(HttpServletRequest req, HttpServletResponse res, Authentication auth) throws IOException {
		users.sync(auth);
		var session = req.getSession(false);
		Object target = session == null ? null : session.getAttribute(REDIRECT_ATTR);
		if (session != null) {
			session.removeAttribute(REDIRECT_ATTR);
		}
		res.sendRedirect(target instanceof String s ? s : props.frontendUrl().toString());
	}

	void onFailure(HttpServletRequest req, HttpServletResponse res, AuthenticationException e) throws IOException {
		log.warn("Login con el SSO fallido: {}", e.getMessage());
		res.sendRedirect(UriComponentsBuilder.fromUri(props.frontendUrl()).queryParam("login", "error").toUriString());
	}

	String safeRedirect(String redirect) {
		String fallback = props.frontendUrl().toString();
		if (redirect == null || redirect.isBlank()) {
			return fallback;
		}
		if (redirect.startsWith("/") && !redirect.startsWith("//") && !redirect.startsWith("/\\")) {
			return redirect;
		}
		try {
			URI u = URI.create(redirect);
			URI f = props.frontendUrl();
			if (u.getScheme() != null && u.getScheme().equalsIgnoreCase(f.getScheme())
					&& u.getHost() != null && u.getHost().equalsIgnoreCase(f.getHost())
					&& port(u) == port(f)) {
				return u.toString();
			}
		}
		catch (IllegalArgumentException ignored) {
			// URL rota: al front
		}
		return fallback;
	}

	private static int port(URI u) {
		if (u.getPort() != -1) {
			return u.getPort();
		}
		return "https".equalsIgnoreCase(u.getScheme()) ? 443 : 80;
	}
}
