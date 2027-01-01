package io.aishield;

@FunctionalInterface
public interface CallerResolver {

	Caller current();

}
