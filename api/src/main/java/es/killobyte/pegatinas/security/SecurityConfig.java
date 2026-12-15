package es.killobyte.pegatinas.security;

import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * La API es cliente OAuth2 del SSO (patrón BFF): el navegador solo tiene la cookie de sesión,
 * los tokens del SSO se quedan en el servidor. Rutas relativas al context-path (/api).
 */
@Configuration
class SecurityConfig {

	@Bean
	SecurityFilterChain api(HttpSecurity http, LoginHandlers login) throws Exception {
		http
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.GET, "/stickers", "/stickers/facets", "/stickers/tags", "/files/**", "/packs", "/packs/*/download").permitAll()
				.requestMatchers(HttpMethod.POST, "/packs/export").permitAll()
				.requestMatchers("/auth/login", "/actuator/health/**", "/error").permitAll()
				.anyRequest().authenticated())
			.csrf(csrf -> csrf.spa().csrfTokenRepository(csrfCookie()))
			.addFilterAfter(new OncePerRequestFilter() {
				@Override
				protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
						throws ServletException, IOException {
					if (req.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
						token.getToken();
					}
					chain.doFilter(req, res);
				}
			}, CsrfFilter.class)
			.oauth2Login(oauth -> oauth
				.loginPage("/auth/login")
				.successHandler(login::onSuccess)
				.failureHandler(login::onFailure))
			.logout(logout -> logout
				.logoutUrl("/auth/logout")
				.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
			.exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
			.requestCache(cache -> cache.disable());
		return http.build();
	}

	private static CookieCsrfTokenRepository csrfCookie() {
		var repo = CookieCsrfTokenRepository.withHttpOnlyFalse();
		repo.setCookieCustomizer(c -> c.path("/").sameSite("Lax"));
		return repo;
	}
}
