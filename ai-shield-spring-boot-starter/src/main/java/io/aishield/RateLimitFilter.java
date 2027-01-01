package io.aishield;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Function;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;

import org.springframework.web.filter.OncePerRequestFilter;

/** Contrôle 1. Installé deux fois : par IP avant la sécurité, par compte après. */
class RateLimitFilter extends OncePerRequestFilter {

	private final String rule;

	private final Function<HttpServletRequest, String> key;

	private final Limiter limiter;

	private final boolean block;

	private final ShieldJournal journal;

	private final TrafficStats stats;

	RateLimitFilter(String rule, Function<HttpServletRequest, String> key, int perMinute, boolean block,
			ShieldJournal journal, TrafficStats stats) {
		this.rule = rule;
		this.key = key;
		this.limiter = new Limiter(perMinute, Duration.ofMinutes(1));
		this.block = block;
		this.journal = journal;
		this.stats = stats;
	}

	/** Deux instances coexistent : chacune doit avoir son propre marqueur « déjà filtré ». */
	@Override
	protected String getAlreadyFilteredAttributeName() {
		return RateLimitFilter.class.getName() + "." + this.rule;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (this.stats == null) {
			limit(request, response, chain);
			return;
		}
		long start = System.nanoTime();
		MDC.put(RequestIds.KEY, "req-" + UUID.randomUUID().toString().substring(0, 8));
		boolean failed = true;
		try {
			limit(request, response, chain);
			failed = response.getStatus() >= 500;
		}
		finally {
			MDC.remove(RequestIds.KEY);
			this.stats.add(System.nanoTime() - start, failed);
		}
	}

	private void limit(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String id = this.key.apply(request);
		if (id != null && !this.limiter.tryConsume(id, 1)) {
			this.journal.recordRepeated(id, Control.RATE_LIMIT, this.rule, this.block ? Decision.BLOCKED : Decision.OBSERVED);
			if (this.block) {
				response.setStatus(429);
				response.setHeader("Retry-After", "60");
				response.setContentType("application/json");
				response.getWriter().write("{\"error\":\"too_many_requests\"}");
				return;
			}
		}
		chain.doFilter(request, response);
	}

}
