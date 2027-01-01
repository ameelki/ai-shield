package shop;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@SpringBootApplication
public class ShopApplication {

	static final String KEY = "sk-abcdefghijklmnopqrstuvwxyz";

	static final String USER = "{noop}demo";

	@Bean
	ChatClient chatClient(ChatModel model) {
		return ChatClient.builder(model).build();
	}

	@Bean
	SecurityFilterChain security(HttpSecurity http) throws Exception {
		return http.csrf((csrf) -> csrf.disable())
			.authorizeHttpRequests((auth) -> auth.requestMatchers("/ai/**").permitAll().anyRequest().permitAll())
			.formLogin((form) -> { })
			.build();
	}

}
