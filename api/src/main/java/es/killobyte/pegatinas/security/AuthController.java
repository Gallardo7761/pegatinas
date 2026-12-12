package es.killobyte.pegatinas.security;

import java.io.IOException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.killobyte.pegatinas.config.PegatinasProperties;
import es.killobyte.pegatinas.user.UserDto;
import es.killobyte.pegatinas.user.UserService;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/auth")
class AuthController {

	private static final Logger log = LoggerFactory.getLogger(AuthController.class);

	private final PegatinasProperties props;
	private final LoginHandlers login;
	private final UserService users;
	private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

	AuthController(PegatinasProperties props, LoginHandlers login, UserService users) {
		this.props = props;
		this.login = login;
		this.users = users;
	}

	@PostConstruct
	void warnDevLogin() {
		if (props.devLogin()) {
			log.warn("pegatinas.dev-login ACTIVO: /auth/login entra sin SSO. No lo uses en producción.");
		}
	}

	@GetMapping("/login")
	void login(@RequestParam(required = false) String redirect, HttpServletRequest req, HttpServletResponse res) throws IOException {
		String target = login.safeRedirect(redirect);
		if (props.devLogin()) {
			devLogin(req, res);
			res.sendRedirect(target);
			return;
		}
		req.getSession().setAttribute(LoginHandlers.REDIRECT_ATTR, target);
		res.sendRedirect(req.getContextPath() + "/oauth2/authorization/sso");
	}

	@GetMapping("/me")
	UserDto me(Authentication auth) {
		return users.current(auth);
	}

	private void devLogin(HttpServletRequest req, HttpServletResponse res) {
		users.upsert("dev", "Dev", "dev@localhost");
		if (req.getSession(false) != null) {
			req.changeSessionId();
		}
		var auth = UsernamePasswordAuthenticationToken.authenticated("dev", null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
		var context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(auth);
		SecurityContextHolder.setContext(context);
		contexts.saveContext(context, req, res);
	}
}
