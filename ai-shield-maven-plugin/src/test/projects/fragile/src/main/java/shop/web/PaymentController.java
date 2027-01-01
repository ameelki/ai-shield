package shop.web;

import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentController implements PaymentApi {

	@Override
	public void pay(Payment payment) {
	}

}
