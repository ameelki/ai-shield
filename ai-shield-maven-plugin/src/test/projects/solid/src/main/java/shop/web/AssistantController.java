package shop.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import shop.orders.OrderSummary;

@RestController
class AssistantController {

	record Question(@NotBlank @Size(max = 500) String text) {
	}

	record Answer(String text) {
	}

	private final OrderSummary summary;

	AssistantController(OrderSummary summary) {
		this.summary = summary;
	}

	@PostMapping("/ai/question")
	Answer question(@Valid @RequestBody Question question) {
		return new Answer(this.summary.of(question.text()));
	}

	@RestControllerAdvice
	static class Errors {

		@ExceptionHandler
		ProblemDetail invalid(IllegalArgumentException ex) {
			return ProblemDetail.forStatus(400);
		}

	}

}
