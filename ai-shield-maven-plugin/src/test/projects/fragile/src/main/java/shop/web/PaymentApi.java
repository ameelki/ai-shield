package shop.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

interface PaymentApi {

	record Payment(String card) {
	}

	@PostMapping("/payments")
	void pay(@RequestBody Payment payment);

}
