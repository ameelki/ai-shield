package shop.stock;

import org.springframework.ai.chat.model.ChatModel;

class ModelHealth {

	private final ChatModel model;

	ModelHealth(ChatModel model) {
		this.model = model;
	}

	String health() {
		return this.model.call("ping");
	}

}
