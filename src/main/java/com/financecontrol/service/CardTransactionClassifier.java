package com.financecontrol.service;

import com.financecontrol.entity.ExpenseCategory;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the merchant and the category of a credit card transaction from its title. */
public final class CardTransactionClassifier {

	private static final Pattern REFUND = Pattern.compile(
			"^estorno de \"(.+)\"(?:\\s*\\(.*\\))?$|^estorno de (.+)$",
			Pattern.CASE_INSENSITIVE);

	/** "- Parcela 2/6" (Nubank) or "2/6" (Bradesco) at the end of the title. */
	private static final Pattern INSTALLMENT = Pattern.compile(
			"\\s*(?:-\\s*parcela)?\\s+\\d{1,2}/\\d{1,2}\\s*$",
			Pattern.CASE_INSENSITIVE);

	private record Keywords(ExpenseCategory category, Pattern pattern) {
	}

	/** The first match wins, so specific names come before generic ones. Matched against the merchant key. */
	private static final List<Keywords> KEYWORDS = List.of(
			keywords(ExpenseCategory.FEES, "\\b(iof|anuidade|juros|multa|encargos)\\b"),
			keywords(ExpenseCategory.SUBSCRIPTIONS,
					"uber one|ifood club|totalpass|gympass|wellhub|spotify|netflix|disney|hbo|youtube|"
							+ "globoplay|amazon prime|cursor|openai|chatgpt|icloud|ziyou|flamengo nacao"),
			keywords(ExpenseCategory.PHONE, "nucel|\\b(claro|vivo|tim)\\b"),
			keywords(ExpenseCategory.INTERNET, "nio fibra"),
			keywords(ExpenseCategory.ENERGY, "energia|\\benel\\b|\\blight\\b"),
			keywords(ExpenseCategory.INSURANCE, "segur[oa]"),
			keywords(ExpenseCategory.EDUCATION, "alura|udemy|auto ?escola|faculdade|curso"),
			keywords(ExpenseCategory.TRANSPORT,
					"uber|\\b99 ?ride|99app|99 l2l|onibus|\\bmetro|estacionamento|\\bposto\\b"),
			keywords(ExpenseCategory.FOOD,
					"ifood|\\bifd\\b|restaura|burger|delivery|\\bbar\\b|pastel|padaria|cafe|pizza|lanche|"
							+ "\\bfood\\b|cantina|kebab|churrasc"),
			keywords(ExpenseCategory.SHOPPING,
					"mercadol|amazon|magalu|centauro|shqon|pontofrio|hering|\\blupo\\b|shopee|shein|renner|"
							+ "riachuelo|\\bfila\\b|\\bmoda\\b"),
			keywords(ExpenseCategory.GROCERIES,
					"prezunic|mercado|hortifruti|panificacao|easymarket|carrefour|assai"),
			keywords(ExpenseCategory.HEALTH, "drogari|odonto|farmac|\\botica|clinica|laborator|hospital"),
			keywords(ExpenseCategory.LEISURE,
					"\\bzig|samba|pagode|evento|cinema|sympla|ingresso|steam|clube"));

	private CardTransactionClassifier() {
	}

	/** Same value for every transaction of a merchant, whatever the installment, accents or punctuation. */
	public static String merchantKey(String title) {
		String key = Normalizer.normalize(merchantName(title), Normalizer.Form.NFD)
				.replaceAll("\\p{M}+", "")
				.toLowerCase(Locale.ROOT)
				.replaceAll("[^a-z0-9]+", " ")
				.trim()
				// "IOF de volta de X" refunds "IOF de X".
				.replaceFirst("^iof de volta de ", "iof de ");
		return key.isEmpty() ? title.trim().toLowerCase(Locale.ROOT) : key;
	}

	/** Title without the refund prefix and the installment, to show to the user. */
	public static String merchantName(String title) {
		String name = title.trim();
		Matcher refund = REFUND.matcher(name);
		if (refund.matches()) {
			name = refund.group(1) != null ? refund.group(1) : refund.group(2);
		}
		String withoutInstallment = INSTALLMENT.matcher(name).replaceFirst("");
		return withoutInstallment.isBlank() ? name : withoutInstallment.trim();
	}

	public static ExpenseCategory classify(String merchantKey, Map<String, ExpenseCategory> userRules) {
		ExpenseCategory chosen = userRules.get(merchantKey);
		if (chosen != null) {
			return chosen;
		}
		return KEYWORDS.stream()
				.filter(keywords -> keywords.pattern().matcher(merchantKey).find())
				.map(Keywords::category)
				.findFirst()
				.orElse(ExpenseCategory.OTHER);
	}

	public static boolean isInvestment(String title, Map<String, ExpenseCategory> userRules) {
		return classify(merchantKey(title), userRules) == ExpenseCategory.INVESTMENT;
	}

	private static Keywords keywords(ExpenseCategory category, String regex) {
		return new Keywords(category, Pattern.compile(regex));
	}
}
