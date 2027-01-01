package io.aishield;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;

/** Compteurs en mémoire, bornés. Ils sont propres à chaque instance de l'application. */
class Limiter {

	private final Cache<String, Bucket> buckets;

	private final long capacity;

	private final Duration period;

	Limiter(long capacity, Duration period) {
		this.capacity = capacity;
		this.period = period;
		this.buckets = Caffeine.newBuilder().maximumSize(100_000).expireAfterAccess(period).build();
	}

	boolean tryConsume(String key, long amount) {
		if (amount > this.capacity) {
			return false;
		}
		return this.buckets
			.get(key, (k) -> Bucket.builder()
				.addLimit((limit) -> limit.capacity(this.capacity).refillGreedy(this.capacity, this.period))
				.build())
			.tryConsume(Math.max(1, amount));
	}

}
