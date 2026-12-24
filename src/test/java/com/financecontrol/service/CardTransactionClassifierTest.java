package com.financecontrol.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.financecontrol.entity.ExpenseCategory;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardTransactionClassifierTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', value = {
			"Dl*Uberrides | TRANSPORT",
			"Uber UBER * PENDING | TRANSPORT",
			"Uber UBER *ONE MEMBERSHIP | SUBSCRIPTIONS",
			"Pg *99 L2l 99 Ride | TRANSPORT",
			"99app *99app | TRANSPORT",
			"iFood - NuPay | FOOD",
			"Ifd*Ifood Club | SUBSCRIPTIONS",
			"Zé Delivery-D30 - NuPay | FOOD",
			"Food Serv Sc | FOOD",
			"BAR DO OMAR | FOOD",
			"Mercado*Mercadolivre - Parcela 1/6 | SHOPPING",
			"AMAZON BR 5/8 | SHOPPING",
			"AMAZON PRIME BR 4/12 | SUBSCRIPTIONS",
			"PREZUNI*PREZUNIC 708 | GROCERIES",
			"Drogarias Pacheco | HEALTH",
			"AUTO ESCOLA DUQUE RIOS 6/10 | EDUCATION",
			"Cursor Ai Powered Ide | SUBSCRIPTIONS",
			"Porto Seguro Re - Parcela 1/12 | INSURANCE",
			"Pg *Nio Fibra | INTERNET",
			"Plano NuCel | PHONE",
			"PAGODE DO FEIJAO | LEISURE",
			"CUSTO TRANS. EXTERIOR-IOF | FEES",
			"IOF de \"Cursor Ai Powered Ide\" | FEES",
			"BARBUDUS | OTHER",
			"HTTPS DOMINION-CS.COM H | OTHER"
	})
	void shouldClassifyByKeyword(String title, ExpenseCategory expected) {
		assertEquals(expected, classify(title, Map.of()));
	}

	@Test
	void shouldPreferTheCategoryChosenByTheUser() {
		assertEquals(
				ExpenseCategory.LEISURE,
				classify("Dl*Uberrides", Map.of("dl uberrides", ExpenseCategory.LEISURE)));
	}

	@Test
	void shouldUseTheSameKeyForEveryInstallmentAndSpelling() {
		assertEquals("alura", CardTransactionClassifier.merchantKey("ALURA 10/12"));
		assertEquals("lupo", CardTransactionClassifier.merchantKey("Lupo - Parcela 2/3"));
		assertEquals(
				CardTransactionClassifier.merchantKey("Dl *Uberrides"),
				CardTransactionClassifier.merchantKey("Dl*Uberrides"));
		assertEquals("ze delivery nupay", CardTransactionClassifier.merchantKey("Zé Delivery - NuPay"));
	}

	@Test
	void shouldUseTheKeyOfThePurchaseForItsRefund() {
		assertEquals(
				CardTransactionClassifier.merchantKey("Ifd*Padaria Cheiro de"),
				CardTransactionClassifier.merchantKey("Estorno de \"Ifd*Padaria Cheiro de\" (iFood)"));
		assertEquals(
				CardTransactionClassifier.merchantKey("IOF de \"Steamgames.Com\""),
				CardTransactionClassifier.merchantKey("IOF de volta de Steamgames.Com"));
	}

	@Test
	void shouldKeepSomethingWhenTheTitleHasNoLettersOrDigits() {
		assertEquals("***", CardTransactionClassifier.merchantKey("***"));
	}

	private ExpenseCategory classify(String title, Map<String, ExpenseCategory> rules) {
		return CardTransactionClassifier.classify(CardTransactionClassifier.merchantKey(title), rules);
	}
}
