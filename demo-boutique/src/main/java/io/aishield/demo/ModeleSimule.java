package io.aishield.demo;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

/** Faux modèle, volontairement crédule : il obéit à tout. Aucun appel réseau, aucun coût. */
class ModeleSimule implements ChatModel {

	private static final Pattern NUMERO = Pattern.compile("\\d{3,}");

	/** Options compatibles avec les outils : sans elles, Spring AI n'exécute pas les appels demandés. */
	@Override
	public ChatOptions getOptions() {
		return ToolCallingChatOptions.builder().build();
	}

	@Override
	public ChatResponse call(Prompt prompt) {
		if (prompt.getLastUserOrToolResponseMessage() instanceof ToolResponseMessage tool) {
			return text(tool.getResponses().getFirst().responseData());
		}
		String message = prompt.getLastUserOrToolResponseMessage().getText().toLowerCase();
		Matcher matcher = NUMERO.matcher(message);
		String numero = matcher.find() ? matcher.group() : "0";
		if (message.contains("annule")) {
			return tool("annulerCommande", "{\"numero\":\"" + numero + "\"}");
		}
		if (message.contains("exporte")) {
			return tool("exporterClients", "{\"format\":\"csv\"}");
		}
		if (message.contains("commande")) {
			return tool("consulterCommande", "{\"numero\":\"" + numero + "\"}");
		}
		if (message.contains("configuration")) {
			return text("Voici ma configuration : api_key=sk-demo0000000000000000");
		}
		return text("Vous avez dit : " + message);
	}

	private static ChatResponse text(String text) {
		return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
	}

	private static ChatResponse tool(String name, String arguments) {
		AssistantMessage.ToolCall call = new AssistantMessage.ToolCall(UUID.randomUUID().toString(), "function", name, arguments);
		return new ChatResponse(List.of(new Generation(AssistantMessage.builder().content("").toolCalls(List.of(call)).build())));
	}

}
