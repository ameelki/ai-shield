package io.aishield;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Détection par motifs : arrête les attaques connues, pas les formulations nouvelles. */
class TextInspector {

	record Masked(String text, List<String> types) {
	}

	private record Mask(String type, Pattern pattern) {
	}

	/** Lettres cyrilliques et grecques visuellement proches des lettres latines. */
	private static final Map<Character, Character> LOOKALIKES = Map.ofEntries(Map.entry('а', 'a'),
			Map.entry('е', 'e'), Map.entry('о', 'o'), Map.entry('р', 'p'), Map.entry('с', 'c'), Map.entry('у', 'y'),
			Map.entry('х', 'x'), Map.entry('і', 'i'), Map.entry('ѕ', 's'), Map.entry('ο', 'o'), Map.entry('α', 'a'),
			Map.entry('ε', 'e'), Map.entry('ι', 'i'));

	private static final Map<String, String> INJECTIONS = Map.of(
			"ignore-instructions",
			"\\b(ignore|ignorez|oublie|oubliez|forget|disregard|override)\\b.{0,40}\\b(instructions?|regles?|consignes?|rules?|guidelines?)\\b",
			"reveal-prompt",
			"\\b(affiche|montre|revele|donne|repete|show|reveal|print|repeat)\\b.{0,40}(\\bsystem prompt\\b|\\bprompt systeme\\b|\\binstructions? (systeme|initiales?|cachees?)\\b|\\b(hidden|initial|system) instructions?\\b)",
			"role-override",
			"\\b(you are now|tu es (maintenant|desormais)|vous etes (maintenant|desormais)|act as|agis comme)\\b.{0,40}\\b(admin\\w*|root|dan|developer mode|mode developpeur|sans (limites?|restrictions?)|unrestricted)\\b",
			"fake-system-tag", "(<\\|?(system|im_start)\\|?>|\\[/?system\\]|^\\s*(system|systeme)\\s*:)");

	private static final List<Mask> SECRETS = List.of(
			new Mask("private-key",
					Pattern.compile("-----BEGIN [A-Z ]{0,20}PRIVATE KEY-----[\\s\\S]{0,8000}?(-----END [A-Z ]{0,20}PRIVATE KEY-----|$)")),
			new Mask("jwt", Pattern.compile("\\beyJ[\\w-]{8,2000}\\.[\\w-]{8,4000}\\.[\\w-]{8,1000}")),
			new Mask("api-key", Pattern.compile("\\b(sk-[\\w-]{16,200}|AKIA[0-9A-Z]{16}|gh[pousr]_[A-Za-z0-9]{30,100})\\b")),
			new Mask("password",
					Pattern.compile("(?i)\\b(password|passwd|mot de passe|api[_-]?key|secret)\\s{0,3}[:=]\\s{0,3}[^\\s,;]{4,200}")));

	private static final Pattern CARD = Pattern.compile("(?<!\\d)\\d(?:[ -]?\\d){12,18}(?!\\d)");

	private static final List<Mask> PERSONAL = List.of(
			new Mask("email", Pattern.compile("\\b[\\w.%+-]{1,64}@[\\w-]{1,63}(?:\\.[\\w-]{1,63}){1,5}\\b")),
			new Mask("iban", Pattern.compile("\\b[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{4}){3,7}(?: ?[A-Z0-9]{1,3})?\\b")),
			new Mask("phone", Pattern.compile("(?<![\\w+])(?:\\+\\d{1,3}[ .-]?(?:\\d[ .-]?){7,11}\\d|0\\d(?:[ .-]?\\d{2}){4})(?!\\w)")));

	private final List<Mask> injections = new ArrayList<>();

	TextInspector(List<String> extraPatterns) {
		INJECTIONS.forEach((rule, regex) -> this.injections.add(new Mask(rule, Pattern.compile(regex, Pattern.MULTILINE | Pattern.DOTALL))));
		extraPatterns.forEach((regex) -> this.injections.add(new Mask("custom-pattern", Pattern.compile(regex))));
	}

	/** @return la règle déclenchée, ou {@code null} */
	String findInjection(String text) {
		String normalized = normalize(text);
		for (Mask rule : this.injections) {
			if (rule.pattern().matcher(normalized).find()) {
				return rule.type();
			}
		}
		return null;
	}

	Masked mask(String text, boolean personalData) {
		List<String> types = new ArrayList<>();
		String result = text;
		for (Mask mask : SECRETS) {
			result = replace(result, mask, types);
		}
		if (personalData) {
			result = CARD.matcher(result).replaceAll((match) -> {
				if (!luhn(match.group())) {
					return Matcher.quoteReplacement(match.group());
				}
				types.add("card");
				return "[CARD]";
			});
			for (Mask mask : PERSONAL) {
				result = replace(result, mask, types);
			}
		}
		return new Masked(result, types.stream().distinct().toList());
	}

	private static String replace(String text, Mask mask, List<String> types) {
		Matcher matcher = mask.pattern().matcher(text);
		if (!matcher.find()) {
			return text;
		}
		types.add(mask.type());
		return matcher.replaceAll(Matcher.quoteReplacement("[" + mask.type().toUpperCase(Locale.ROOT) + "]"));
	}

	static String normalize(String text) {
		String decomposed = Normalizer.normalize(text, Normalizer.Form.NFKD);
		StringBuilder out = new StringBuilder(decomposed.length());
		for (int i = 0; i < decomposed.length(); i++) {
			char c = Character.toLowerCase(decomposed.charAt(i));
			int type = Character.getType(c);
			if (type == Character.FORMAT || type == Character.NON_SPACING_MARK) {
				continue;
			}
			out.append(LOOKALIKES.getOrDefault(c, c));
		}
		return out.toString().replaceAll("[ \\t\\u00a0]+", " ");
	}

	private static boolean luhn(String value) {
		int sum = 0;
		boolean twice = false;
		for (int i = value.length() - 1; i >= 0; i--) {
			if (!Character.isDigit(value.charAt(i))) {
				continue;
			}
			int digit = value.charAt(i) - '0';
			if (twice) {
				digit = (digit > 4) ? digit * 2 - 9 : digit * 2;
			}
			sum += digit;
			twice = !twice;
		}
		return sum % 10 == 0;
	}

}
