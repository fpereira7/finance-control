package com.financecontrol.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.financecontrol.dto.AnnualSummaryResponse;
import com.financecontrol.entity.CardCategoryRule;
import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.Salary;
import com.financecontrol.entity.SalaryType;
import com.financecontrol.repository.CardCategoryRuleRepository;
import com.financecontrol.repository.CardSpending;
import com.financecontrol.repository.CreditCardTransactionRepository;
import com.financecontrol.repository.MonthlyExpenseRepository;
import com.financecontrol.repository.SalaryRepository;
import com.financecontrol.security.AuthenticatedUserAccessor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class AnnualSummaryServiceTest {

	private static final Long USER_ID = 7L;
	private static final YearMonth MARCH = YearMonth.of(2026, 3);

	@Mock
	private SalaryRepository salaryRepository;

	@Mock
	private MonthlyExpenseRepository monthlyExpenseRepository;

	@Mock
	private CreditCardTransactionRepository creditCardTransactionRepository;

	@Mock
	private CardCategoryRuleRepository cardCategoryRuleRepository;

	@Mock
	private AuthenticatedUserAccessor authenticatedUserAccessor;

	@Mock
	private RecurringExpenseGenerator recurringExpenseGenerator;

	@InjectMocks
	private AnnualSummaryService annualSummaryService;

	@BeforeEach
	void setUpUser() {
		lenient().when(authenticatedUserAccessor.requireUserId()).thenReturn(USER_ID);
	}

	@Test
	void shouldLeaveFutureMonthsOutOfTheTotals() {
		givenSalaries(salary(SalaryType.PJ, "Acme", "1000.00", 1), salary(SalaryType.PJ, "Acme", "5000.00", 4));
		givenExpenses(expense("300.00", 3), expense("300.00", 4));
		givenCards(
				cardSpending(1, "Nubank", "iFood - NuPay", "100.00", "0", 2),
				cardSpending(4, "Nubank", "iFood - NuPay", "900.00", "0", 1));

		AnnualSummaryResponse summary = annualSummaryService.getSummary(2026, MARCH);

		assertAmount("1000.00", summary.incomeTotal());
		assertAmount("300.00", summary.fixedExpensesTotal());
		assertAmount("100.00", summary.creditCardTotal());
		assertAmount("400.00", summary.expensesTotal());
		assertAmount("600.00", summary.balance());
		assertAmount("60.0", summary.savingsRate());
		assertEquals(2, summary.monthsWithMovement());
		assertAmount("500.00", summary.averageIncome());
		assertAmount("200.00", summary.averageExpenses());

		assertFalse(summary.months().get(2).forecast());
		assertTrue(summary.months().get(3).forecast());
		assertAmount("5000.00", summary.months().get(3).income());
		assertAmount("1200.00", summary.months().get(3).expenses());
		assertAmount("1000.00", summary.incomeSources().getFirst().total());
		assertAmount("100.00", summary.merchants().getFirst().total());
		assertEquals(2, summary.merchants().getFirst().transactionCount());
		verify(recurringExpenseGenerator).generateThrough(USER_ID, YearMonth.of(2026, 12));
	}

	@Test
	void shouldCountEveryMonthOfAPastYearAndNoneOfAFutureOne() {
		givenSalaries(salary(SalaryType.CLT, "Acme", "1000.00", 12));
		givenExpenses();
		givenCards();

		assertAmount("1000.00", annualSummaryService.getSummary(2026, YearMonth.of(2027, 1)).incomeTotal());

		AnnualSummaryResponse future = annualSummaryService.getSummary(2026, YearMonth.of(2025, 12));
		assertAmount("0", future.incomeTotal());
		assertAmount("0", future.averageIncome());
		assertTrue(future.months().stream().allMatch(AnnualSummaryResponse.Month::forecast));
	}

	@Test
	void shouldHaveNoSavingsRateWithoutIncome() {
		givenSalaries();
		givenExpenses(expense("50.00", 1));
		givenCards();

		AnnualSummaryResponse summary = annualSummaryService.getSummary(2026, MARCH);

		assertNull(summary.savingsRate());
		assertAmount("-50.00", summary.balance());
	}

	@Test
	void shouldGroupIncomeByTypeAndCompanyIgnoringCase() {
		givenSalaries(
				salary(SalaryType.CLT, "Datum", "10.00", 1),
				salary(SalaryType.CLT, "DATUM ", "20.00", 2),
				salary(SalaryType.PJ, "Datum", "5.00", 2),
				salary(SalaryType.FREELANCE, null, "1.00", 3));
		givenExpenses();
		givenCards();

		List<AnnualSummaryResponse.IncomeSource> sources =
				annualSummaryService.getSummary(2026, MARCH).incomeSources();

		assertEquals(3, sources.size());
		assertEquals("Datum", sources.getFirst().description());
		assertAmount("30.00", sources.getFirst().total());
		assertAmount("20.00", sources.getFirst().months().get(1));
		assertEquals(SalaryType.FREELANCE, sources.getLast().type());
		assertEquals("", sources.getLast().description());
	}

	@Test
	void shouldAddFixedExpensesAndCardByCategoryUsingUserRules() {
		givenSalaries();
		givenExpenses(expense("100.00", 1));
		givenCards(
				cardSpending(1, "Bradesco", "ACADEMIA 1/2", "30.00", "0", 1),
				cardSpending(2, "Nubank", "Academia - Parcela 2/2", "30.00", "0", 1),
				cardSpending(2, "Nubank", "Estorno de \"Academia\"", "-10.00", "10.00", 1));
		when(cardCategoryRuleRepository.findByUserId(USER_ID))
				.thenReturn(List.of(new CardCategoryRule(USER_ID, "academia", ExpenseCategory.HEALTH)));

		AnnualSummaryResponse summary = annualSummaryService.getSummary(2026, MARCH);

		assertEquals(List.of("Bradesco", "Nubank"), summary.cardNames());
		assertAmount("20.00", summary.months().get(1).cards().get(1));
		assertEquals(1, summary.merchants().size());
		assertEquals(1, summary.categories().size());
		AnnualSummaryResponse.CategorySpending health = summary.categories().getFirst();
		assertEquals(ExpenseCategory.HEALTH, health.category());
		assertAmount("100.00", health.fixedExpenses());
		assertAmount("50.00", health.creditCard());
		assertAmount("150.00", health.total());
	}

	@Test
	void shouldShowRefundsAlreadySubtractedFromTheMerchantTotal() {
		givenSalaries();
		givenExpenses();
		givenCards(
				cardSpending(1, "Nubank", "Nu Seguro Celular", "59.67", "0", 1),
				cardSpending(2, "Nubank", "Nu Seguro Celular", "-59.67", "59.67", 1),
				// Charged 30.00 and refunded 10.00 in the same statement.
				cardSpending(2, "Nubank", "Padaria", "20.00", "10.00", 2),
				cardSpending(4, "Nubank", "Padaria", "-5.00", "5.00", 1));

		List<AnnualSummaryResponse.MerchantSpending> merchants =
				annualSummaryService.getSummary(2026, MARCH).merchants();

		assertAmount("20.00", merchants.getFirst().total());
		assertAmount("10.00", merchants.getFirst().refunded());
		assertAmount("0", merchants.getLast().total());
		assertAmount("59.67", merchants.getLast().refunded());
		assertEquals(2, merchants.getLast().transactionCount());
	}

	@Test
	void shouldKeepInvestmentsOutOfTheExpenses() {
		givenSalaries(salary(SalaryType.PJ, "Acme", "1000.00", 1));
		MonthlyExpense broker = expense("50.00", 1);
		broker.setCategory(ExpenseCategory.INVESTMENT);
		MonthlyExpense futureBroker = expense("70.00", 4);
		futureBroker.setCategory(ExpenseCategory.INVESTMENT);
		givenExpenses(expense("300.00", 1), broker, futureBroker);
		givenCards(
				cardSpending(1, "Nubank", "Pension Fund", "100.00", "0", 1),
				cardSpending(1, "Nubank", "IOF de \"Pension Fund\"", "4.00", "0", 1),
				cardSpending(2, "Nubank", "Pension Fund", "80.00", "0", 1),
				cardSpending(3, "Nubank", "Estorno de \"Pension Fund\"", "-30.00", "30.00", 1));
		givenInvestmentRule("pension fund");

		AnnualSummaryResponse summary = annualSummaryService.getSummary(2026, MARCH);

		assertAmount("200.00", summary.investedTotal());
		assertAmount("304.00", summary.expensesTotal());
		assertAmount("350.00", summary.fixedExpensesTotal());
		assertAmount("154.00", summary.creditCardTotal());
		assertAmount("496.00", summary.balance());
		assertAmount("69.6", summary.savingsRate());
		// February and March only have investments, and still count as months with movement.
		assertEquals(3, summary.monthsWithMovement());
		assertAmount("0", summary.months().get(1).expenses());
		assertAmount("80.00", summary.months().get(1).invested());
		assertAmount("-80.00", summary.months().get(1).balance());
		assertAmount("0", summary.months().get(2).expenses());
		assertAmount("-30.00", summary.months().get(2).invested());
		assertAmount("70.00", summary.months().get(3).invested());
	}

	@Test
	void shouldRejectInvalidYear() {
		assertThrows(IllegalArgumentException.class, () -> annualSummaryService.getSummary(1800, MARCH));
	}

	private void givenSalaries(Salary... salaries) {
		when(salaryRepository.findAll(any(Specification.class))).thenReturn(List.of(salaries));
	}

	private void givenExpenses(MonthlyExpense... expenses) {
		when(monthlyExpenseRepository.findAll(any(Specification.class))).thenReturn(List.of(expenses));
	}

	private void givenInvestmentRule(String merchantKey) {
		CardCategoryRule rule = new CardCategoryRule(USER_ID, merchantKey, ExpenseCategory.INVESTMENT);
		when(cardCategoryRuleRepository.findByUserId(USER_ID)).thenReturn(List.of(rule));
	}

	private void givenCards(CardSpending... spending) {
		when(creditCardTransactionRepository.findSpendingByUserIdAndReferenceYear(USER_ID, 2026))
				.thenReturn(List.of(spending));
	}

	private CardSpending cardSpending(
			int month, String card, String title, String amount, String refunded, long count) {
		return new CardSpending(month, card, title, new BigDecimal(amount), new BigDecimal(refunded), count);
	}

	private Salary salary(SalaryType type, String description, String amount, int month) {
		Salary salary = new Salary();
		salary.setType(type);
		salary.setDescription(description);
		salary.setAmount(new BigDecimal(amount));
		salary.setPaymentDate(LocalDate.of(2026, month, 5));
		return salary;
	}

	private MonthlyExpense expense(String amount, int month) {
		MonthlyExpense expense = new MonthlyExpense();
		expense.setCategory(ExpenseCategory.HEALTH);
		expense.setAmount(new BigDecimal(amount));
		expense.setDueDate(LocalDate.of(2026, month, 10));
		return expense;
	}

	private void assertAmount(String expected, BigDecimal actual) {
		assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "expected " + expected + " but was " + actual);
	}
}
