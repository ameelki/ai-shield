package shop.orders;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
class AiOrderSummary implements OrderSummary {

	private final ChatClient chat;

	AiOrderSummary(ChatClient chat) {
		this.chat = chat;
	}

	@Override
	public String of(String question) {
		return this.chat.prompt().user(question).call().content();
	}

	@Tool(description = "Lit une commande")
	@PreAuthorize("hasRole('CLIENT')")
	public String lireCommande(Long id) {
		return "Commande " + id;
	}

}
