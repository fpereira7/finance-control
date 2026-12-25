package com.financecontrol.service;

import com.financecontrol.dto.MonthlySummaryResponse;
import com.financecontrol.entity.CardCategoryRule;
import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.PaymentStatus;
import com.financecontrol.entity.SalaryStatus;
import com.financecontrol.repository.CardCategoryRuleRepository;
import com.financecontrol.repository.CardSpending;
import com.financecontrol.repository.CreditCardTransactionRepository;
import com.financecontrol.repository.MonthlyExpenseRepository;
import com.financecontrol.repository.SalaryRepository;
import com.financecontrol.security.AuthenticatedUserAccessor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MonthlySummaryService {

	private final SalaryRepository salaryRepository;
	private final MonthlyExpenseRepository monthlyExpenseRepository;
	private final CreditCardTransactionRepository creditCardTransactionRepository;
	private final CardCategoryRuleRepository cardCategoryRuleRepository;
	private final AuthenticatedUserAccessor authenticatedUserAccessor;
	private final RecurringExpenseGenerator recurringExpenseGenerator;

	public MonthlySummaryService(
			SalaryRepository salaryRepository,
			MonthlyExpenseRepository monthlyExpenseRepository,
			CreditCardTransactionRepository creditCardTransactionRepository,
			CardCategoryRuleRepository cardCategoryRuleRepository,
			AuthenticatedUserAccessor authenticatedUserAccessor,
			RecurringExpenseGenerator recurringExpenseGenerator) {
		this.salaryRepository = salaryRepository;
		this.monthlyExpenseRepository = monthlyExpenseRepository;
		this.creditCardTransactionRepository = creditCardTransactionRepository;
		this.cardCategoryRuleRepository = cardCategoryRuleRepository;
		this.authenticatedUserAccessor = authenticatedUserAccessor;
		this.recurringExpenseGenerator = recurringExpenseGenerator;
	}

	@Transactional
	public MonthlySummaryResponse getSummary(int year, int month) {
		validateYearMonth(year, month);
		Long userId = authenticatedUserAccessor.requireUserId();
		recurringExpenseGenerator.generateThrough(userId, YearMonth.of(year, month));

		LocalDate startDate = LocalDate.of(year, month, 1);
		LocalDate endDate = startDate.withDayOfMonth(startDate.lengthOfMonth());

		BigDecimal salariesTotal = salaryRepository
				.sumAmountByUserIdAndPaymentDateBetween(userId, startDate, endDate);
		BigDecimal salariesReceived = salaryRepository.sumAmountByUserIdAndPaymentDateBetweenAndStatus(
				userId, startDate, endDate, SalaryStatus.RECEIVED);
		BigDecimal salariesPending = salaryRepository.sumAmountByUserIdAndPaymentDateBetweenAndStatus(
				userId, startDate, endDate, SalaryStatus.PENDING);
		long salariesReceivedCount = salaryRepository.countByUserIdAndPaymentDateBetweenAndStatus(
				userId, startDate, endDate, SalaryStatus.RECEIVED);
		long salariesPendingCount = salaryRepository.countByUserIdAndPaymentDateBetweenAndStatus(
				userId, startDate, endDate, SalaryStatus.PENDING);

		BigDecimal fixedExpensesTotal = monthlyExpenseRepository
				.sumAmountByUserIdAndDueDateBetween(userId, startDate, endDate);
		BigDecimal fixedExpensesPaid = monthlyExpenseRepository.sumAmountByUserIdAndDueDateBetweenAndPaymentStatus(
				userId, startDate, endDate, PaymentStatus.PAID);
		BigDecimal fixedExpensesPending = monthlyExpenseRepository.sumAmountByUserIdAndDueDateBetweenAndPaymentStatus(
				userId, startDate, endDate, PaymentStatus.PENDING);
		long fixedExpensesPaidCount = monthlyExpenseRepository.countByUserIdAndDueDateBetweenAndPaymentStatus(
				userId, startDate, endDate, PaymentStatus.PAID);
		long fixedExpensesPendingCount = monthlyExpenseRepository.countByUserIdAndDueDateBetweenAndPaymentStatus(
				userId, startDate, endDate, PaymentStatus.PENDING);

		BigDecimal creditCardTotal = creditCardTransactionRepository
				.sumAmountByUserIdAndReferenceYearAndReferenceMonth(userId, year, month);
		long creditCardTransactionCount = creditCardTransactionRepository
				.countByUserIdAndReferenceYearAndReferenceMonth(userId, year, month);

		BigDecimal investedTotal = invested(userId, year, month);
		BigDecimal expensesTotal = fixedExpensesTotal.add(creditCardTotal).subtract(investedTotal);
		BigDecimal balance = salariesTotal.subtract(expensesTotal).subtract(investedTotal);

		return new MonthlySummaryResponse(
				year,
				month,
				salariesTotal,
				salariesReceived,
				salariesPending,
				salariesReceivedCount,
				salariesPendingCount,
				fixedExpensesTotal,
				fixedExpensesPaid,
				fixedExpensesPending,
				fixedExpensesPaidCount,
				fixedExpensesPendingCount,
				creditCardTotal,
				creditCardTransactionCount,
				expensesTotal,
				investedTotal,
				balance
		);
	}

	private BigDecimal invested(Long userId, int year, int month) {
		Stream<BigDecimal> fixedExpenses = monthlyExpenseRepository.findAll(
						MonthlyExpenseRepository.withFilters(userId, ExpenseCategory.INVESTMENT, null, year, month))
				.stream()
				.map(MonthlyExpense::getAmount);
		Map<String, ExpenseCategory> userRules = cardCategoryRuleRepository.findByUserId(userId).stream()
				.collect(Collectors.toMap(CardCategoryRule::getMerchantKey, CardCategoryRule::getCategory));
		Stream<BigDecimal> cards = creditCardTransactionRepository
				.findSpendingByUserIdAndReferenceYear(userId, year).stream()
				.filter(spending -> spending.month() == month)
				.filter(spending -> CardTransactionClassifier.isInvestment(spending.title(), userRules))
				.map(CardSpending::amount);
		return Stream.concat(fixedExpenses, cards).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private void validateYearMonth(int year, int month) {
		if (year < 1900 || year > 2100) {
			throw new IllegalArgumentException("year must be between 1900 and 2100");
		}
		if (month < 1 || month > 12) {
			throw new IllegalArgumentException("month must be between 1 and 12");
		}
	}
}
