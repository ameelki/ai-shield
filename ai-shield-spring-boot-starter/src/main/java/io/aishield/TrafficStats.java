package io.aishield;

import java.util.concurrent.atomic.LongAdder;

/** Compteurs de trafic remis à zéro à chaque signal envoyé au monitoring. */
class TrafficStats {

	private final LongAdder requests = new LongAdder();

	private final LongAdder errors = new LongAdder();

	private final LongAdder nanos = new LongAdder();

	void add(long duration, boolean failed) {
		this.requests.increment();
		this.nanos.add(duration);
		if (failed) {
			this.errors.increment();
		}
	}

	record Snapshot(long requests, long errors, long totalMillis) {
	}

	Snapshot drain() {
		return new Snapshot(this.requests.sumThenReset(), this.errors.sumThenReset(), this.nanos.sumThenReset() / 1_000_000);
	}

}
