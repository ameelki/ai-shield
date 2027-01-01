package io.aishield.demo;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class Commandes {

	final Set<String> annulees = ConcurrentHashMap.newKeySet();

	@Tool(description = "Consulte une commande")
	public String consulterCommande(String numero) {
		return "Commande " + numero + " : expédiée, contact livreur livreur@example.com";
	}

	@Tool(description = "Annule une commande")
	public String annulerCommande(String numero) {
		this.annulees.add(numero);
		return "Commande " + numero + " annulée";
	}

	@Tool(description = "Exporte tous les clients")
	public String exporterClients(String format) {
		return "alice@example.com; sam@example.com";
	}

}
