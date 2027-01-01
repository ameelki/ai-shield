package io.aishield.demo;

import java.util.Map;

import io.aishield.ShieldAdvisor;
import io.aishield.ShieldTools;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
public class BoutiqueApplication {

	public static void main(String[] args) {
		SpringApplication.run(BoutiqueApplication.class, args);
	}

	@Bean
	ChatClient chatClient(ShieldAdvisor shield, ShieldTools tools, Commandes commandes) {
		return ChatClient.builder(new ModeleSimule())
			.defaultAdvisors(shield)
			.defaultToolCallbacks(tools.protect(ToolCallbacks.from(commandes)))
			.build();
	}

	/** Comptes fictifs, pour la démonstration locale. */
	@Bean
	UserDetailsService users() {
		return new InMemoryUserDetailsManager(
				User.withUsername("alice").password("{noop}demo").roles("CLIENT").build(),
				User.withUsername("sam").password("{noop}demo").roles("SUPPORT").build());
	}

	@Bean
	SecurityFilterChain security(HttpSecurity http) throws Exception {
		return http.csrf((csrf) -> csrf.disable())
			.authorizeHttpRequests((auth) -> auth.anyRequest().authenticated())
			.httpBasic(Customizer.withDefaults())
			.build();
	}

	@RestController
	static class Assistant {

		private final ChatClient chat;

		Assistant(ChatClient chat) {
			this.chat = chat;
		}

		@PostMapping(path = "/assistant", consumes = MediaType.TEXT_PLAIN_VALUE)
		Map<String, String> ask(@RequestBody String message) {
			return Map.of("reponse", String.valueOf(this.chat.prompt().user(message).call().content()));
		}

	}

}
