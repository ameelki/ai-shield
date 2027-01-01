package shop.orders;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import shop.stock.Stock;

@Service
public class OrderService {

	private final ChatClient chat;

	private final OrderRepository orderRepository;

	OrderService(ChatClient chat, OrderRepository orderRepository) {
		this.chat = chat;
		this.orderRepository = orderRepository;
	}

	@Transactional
	public String summary(String text) {
		return this.chat.prompt().user(text).call().content();
	}

	@Tool(description = "Annule une commande")
	public void annulerCommande(Long id) {
		this.orderRepository.deleteById(id);
	}

	@Tool(description = "Lit une commande")
	public String lireCommande(Long id) {
		return "Commande " + id;
	}

	void refresh(List<Long> ids, Stock stock) {
		for (Long id : ids) {
			this.orderRepository.findById(id);
		}
	}

}
