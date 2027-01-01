package io.aishield.monitor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {

	/** Ingestion : une clé par application, sans session ni cookie. */
	@Bean
	@Order(1)
	SecurityFilterChain ingestSecurity(HttpSecurity http, MonitorProperties properties) throws Exception {
		return http.securityMatcher("/api/ingest/**")
			.csrf((csrf) -> csrf.disable())
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.addFilterBefore(new AppKeyFilter(properties.apps()), UsernamePasswordAuthenticationFilter.class)
			.authorizeHttpRequests((auth) -> auth.anyRequest().hasRole("APP"))
			.exceptionHandling((e) -> e.authenticationEntryPoint((request, response, ex) -> response.setStatus(401)))
			.build();
	}

	@Bean
	@Order(2)
	SecurityFilterChain dashboardSecurity(HttpSecurity http) throws Exception {
		return http.authorizeHttpRequests((auth) -> auth.anyRequest().authenticated())
			.formLogin((form) -> form.defaultSuccessUrl("/", true))
			.logout(Customizer.withDefaults())
			.headers((headers) -> headers.contentSecurityPolicy((csp) -> csp
				.policyDirectives("default-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'")))
			.build();
	}

	static class AppKeyFilter extends OncePerRequestFilter {

		private final List<MonitorProperties.App> apps;

		AppKeyFilter(List<MonitorProperties.App> apps) {
			this.apps = apps;
		}

		@Override
		protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
				throws ServletException, IOException {
			String key = request.getHeader("X-Shield-Key");
			if (key != null) {
				for (MonitorProperties.App app : this.apps) {
					if (MessageDigest.isEqual(app.key().getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
						SecurityContext context = SecurityContextHolder.createEmptyContext();
						context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(app.name(), null,
								List.of(new SimpleGrantedAuthority("ROLE_APP"))));
						SecurityContextHolder.setContext(context);
					}
				}
			}
			chain.doFilter(request, response);
		}

	}

}
