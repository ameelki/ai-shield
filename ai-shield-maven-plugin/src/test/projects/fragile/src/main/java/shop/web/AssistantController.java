package shop.web;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import shop.orders.Order;
import shop.orders.OrderRepository;
import shop.orders.OrderService;

@RestController
@RequestMapping("/ai")
class AssistantController {

	private static final Logger log = LoggerFactory.getLogger(AssistantController.class);

	record Question(String text) {
	}

	private final ChatClient chat;

	private final OrderRepository orders;

	private final OrderService service;

	private final JdbcTemplate jdbc;

	AssistantController(ChatClient chat, OrderRepository orders, OrderService service, JdbcTemplate jdbc) {
		this.chat = chat;
		this.orders = orders;
		this.service = service;
		this.jdbc = jdbc;
	}

	@PostMapping(path = "/ask", produces = "text/html")
	String ask(@RequestBody String message) {
		log.info("Message {}", message);
		String token = "x";
		log.info("Jeton {}", token);
		return this.chat.prompt().system("Tu aides les clients. " + message).call().content();
	}

	@PostMapping("/question")
	String question(@RequestBody Question question) {
		return this.service.summary(question.text());
	}

	@GetMapping("/orders")
	List<Order> orders() {
		return this.orders.findAll();
	}

	@GetMapping("/search")
	List<String> search(String name) {
		return this.jdbc.queryForList("select name from orders where name = '" + name + "'", String.class);
	}

}
