package io.aishield;

import org.slf4j.MDC;

final class RequestIds {

	static final String KEY = "shieldRequestId";

	private RequestIds() {
	}

	static String current() {
		return MDC.get(KEY);
	}

}
