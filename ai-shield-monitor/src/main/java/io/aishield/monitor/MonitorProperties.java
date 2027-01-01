package io.aishield.monitor;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("monitor")
public record MonitorProperties(@DefaultValue List<@Valid App> apps, @Positive int eventRetentionDays,
		@Positive int offlineAfterSeconds, @Positive int blockedAlertThreshold, @Positive int errorRateAlertPercent) {

	public record App(@NotBlank @Size(max = 60) String name, @NotBlank @Size(min = 16) String key) {
	}

}
