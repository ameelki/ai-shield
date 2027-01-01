package io.aishield;

import java.security.Principal;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(name = "ai-shield.enabled", matchIfMissing = true)
@EnableConfigurationProperties(AiShieldProperties.class)
public class AiShieldAutoConfiguration {

	/** Après le filtre Spring Security (ordre -100), pour connaître le compte. */
	private static final int AFTER_SECURITY = -90;

	@Bean(destroyMethod = "flush")
	ShieldJournal shieldJournal(AiShieldProperties properties) {
		return new ShieldJournal(properties.getHashSecret());
	}

	@Bean
	TrafficStats shieldTrafficStats() {
		return new TrafficStats();
	}

	@Bean
	StartupCheck shieldStartupCheck(Environment environment, AiShieldProperties properties) {
		return new StartupCheck(environment, properties);
	}

	@Bean
	@ConditionalOnMissingBean
	AiShield aiShield(AiShieldProperties properties, CallerResolver callers, ShieldJournal journal,
			ObjectProvider<ToolApproval> approval) {
		return new AiShield(properties, callers, journal, approval.getIfAvailable());
	}

	@Bean(destroyMethod = "destroy")
	@ConditionalOnProperty("ai-shield.monitor.url")
	MonitorClient shieldMonitorClient(AiShieldProperties properties, ShieldJournal journal, TrafficStats stats,
			StartupCheck check) {
		return new MonitorClient(properties, journal, stats, check);
	}

	@Bean
	FilterRegistrationBean<RateLimitFilter> shieldIpFilter(AiShieldProperties properties, ShieldJournal journal,
			TrafficStats stats) {
		return filter("ip-limit", (request) -> "ip:" + request.getRemoteAddr(),
				properties.getRateLimit().getIpRequestsPerMinute(), Ordered.HIGHEST_PRECEDENCE + 50, properties,
				journal, stats);
	}

	@Bean
	FilterRegistrationBean<RateLimitFilter> shieldAccountFilter(AiShieldProperties properties, ShieldJournal journal) {
		return filter("account-limit", AiShieldAutoConfiguration::account,
				properties.getRateLimit().getRequestsPerMinute(), AFTER_SECURITY, properties, journal, null);
	}

	private static String account(HttpServletRequest request) {
		Principal principal = request.getUserPrincipal();
		return (principal != null) ? "user:" + principal.getName() : null;
	}

	private static FilterRegistrationBean<RateLimitFilter> filter(String rule,
			java.util.function.Function<HttpServletRequest, String> key, int perMinute, int order,
			AiShieldProperties properties, ShieldJournal journal, TrafficStats stats) {
		FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(new RateLimitFilter(rule,
				key, perMinute, properties.getMode() == AiShieldProperties.Mode.BLOCK, journal, stats));
		registration.setName("aiShield-" + rule);
		registration.setOrder(order);
		registration.setEnabled(properties.getRateLimit().isEnabled());
		return registration;
	}

	static Caller anonymous() {
		String ip = (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)
				? attributes.getRequest().getRemoteAddr() : "unknown";
		return new Caller("ip:" + ip, Set.of());
	}

	@Configuration(proxyBeanMethods = false)
	@ConditionalOnClass(SecurityContextHolder.class)
	static class WithSpringSecurity {

		@Bean
		@ConditionalOnMissingBean
		CallerResolver shieldCallerResolver() {
			return () -> {
				Authentication auth = SecurityContextHolder.getContext().getAuthentication();
				if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
					return anonymous();
				}
				return new Caller("user:" + auth.getName(), auth.getAuthorities()
					.stream()
					.map((a) -> String.valueOf(a.getAuthority()).replaceFirst("^ROLE_", ""))
					.collect(Collectors.toSet()));
			};
		}

	}

	@Configuration(proxyBeanMethods = false)
	@ConditionalOnMissingClass("org.springframework.security.core.context.SecurityContextHolder")
	static class WithoutSpringSecurity {

		@Bean
		@ConditionalOnMissingBean
		CallerResolver shieldCallerResolver() {
			return AiShieldAutoConfiguration::anonymous;
		}

	}

	@Configuration(proxyBeanMethods = false)
	@ConditionalOnClass(ChatClient.class)
	static class WithSpringAi {

		@Bean
		ShieldAdvisor shieldAdvisor(AiShield shield) {
			return new ShieldAdvisor(shield);
		}

		@Bean
		ShieldTools shieldTools(AiShield shield, StartupCheck check) {
			return new ShieldTools(shield, check);
		}

	}

}
