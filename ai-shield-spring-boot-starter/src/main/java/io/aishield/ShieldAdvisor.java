package io.aishield;

import java.util.ArrayList;
import java.util.List;

import reactor.core.publisher.Flux;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.GuardrailRefusal;
import org.springframework.core.Ordered;

/** Gardes d'entrée et de sortie pour {@code ChatClient}. */
public class ShieldAdvisor implements CallAdvisor, StreamAdvisor {

	static final String REFUSAL = "Cette demande a été bloquée par la politique de sécurité.";

	private final AiShield shield;

	public ShieldAdvisor(AiShield shield) {
		this.shield = shield;
	}

	@Override
	public String getName() {
		return "AiShield";
	}

	/** En premier, pour que la mémoire de conversation ne reçoive que du texte contrôlé. */
	@Override
	public int getOrder() {
		return Ordered.HIGHEST_PRECEDENCE + 100;
	}

	@Override
	public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
		ChatClientRequest checked = check(request);
		return (checked != null) ? clean(chain.nextCall(checked)) : refusal(request);
	}

	/** La réponse est regroupée avant contrôle : un secret coupé entre deux morceaux serait sinon invisible. */
	@Override
	public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
		ChatClientRequest checked = check(request);
		if (checked == null) {
			return Flux.just(refusal(request));
		}
		return chain.nextStream(checked).collectList().flatMapMany((parts) -> {
			StringBuilder text = new StringBuilder();
			for (ChatClientResponse part : parts) {
				if (part.chatResponse() != null && part.chatResponse().getResult() != null
						&& part.chatResponse().getResult().getOutput().getText() != null) {
					text.append(part.chatResponse().getResult().getOutput().getText());
				}
			}
			ChatResponse response = new ChatResponse(
					List.of(new Generation(new AssistantMessage(this.shield.inspectOutput(text.toString())))));
			return Flux.just(new ChatClientResponse(response, request.context()));
		});
	}

	private ChatClientRequest check(ChatClientRequest request) {
		List<Message> messages = new ArrayList<>(request.prompt().getInstructions());
		int last = -1;
		for (int i = 0; i < messages.size(); i++) {
			if (messages.get(i) instanceof UserMessage) {
				last = i;
			}
		}
		for (int i = 0; i < messages.size(); i++) {
			if (messages.get(i) instanceof UserMessage user) {
				String text;
				if (i == last) {
					AiShield.Verdict verdict = this.shield.inspectInput(user.getText());
					if (verdict.blocked()) {
						return null;
					}
					text = verdict.text();
				}
				else {
					text = this.shield.maskHistory(user.getText());
				}
				messages.set(i, user.mutate().text(text).build());
			}
		}
		return request.mutate().prompt(request.prompt().mutate().messages(messages).build()).build();
	}

	private ChatClientResponse clean(ChatClientResponse response) {
		if (response.chatResponse() == null) {
			return response;
		}
		List<Generation> generations = response.chatResponse()
			.getResults()
			.stream()
			.map((g) -> new Generation(
					g.getOutput().mutate().content(this.shield.inspectOutput(g.getOutput().getText())).build(),
					g.getMetadata()))
			.toList();
		return new ChatClientResponse(new ChatResponse(generations, response.chatResponse().getMetadata()),
				response.context());
	}

	private ChatClientResponse refusal(ChatClientRequest request) {
		return new ChatClientResponse(new ChatResponse(List.of(GuardrailRefusal.generation(REFUSAL))), request.context());
	}

}
