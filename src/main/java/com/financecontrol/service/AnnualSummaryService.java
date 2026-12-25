package com.financecontrol.service;

import com.financecontrol.dto.AnnualSummaryResponse;
import com.financecontrol.dto.AnnualSummaryResponse.CategorySpending;
import com.financecontrol.dto.AnnualSummaryResponse.IncomeSource;
import com.financecontrol.dto.AnnualSummaryResponse.MerchantSpending;
import com.financecontrol.dto.AnnualSummaryResponse.Month;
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
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnnualSummaryService {

	private static final int MONTHS = 12;

	private final SalaryRepository salaryRepository;
	private final MonthlyExpenseRepository monthlyExpenseRepository;
	private final CreditCardTransactionRepository creditCardTransactionRepository;
	private final CardCategoryRuleRepository cardCategoryRuleRepository;
	private final AuthenticatedUserAccessor authenticatedUserAccessor;
	private final RecurringExpenseGenerator recurringExpenseGenerator;

	public AnnualSummaryService(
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
	public AnnualSummaryResponse getSummary(int year) {
		return getSummary(year, YearMonth.now());
	}

	AnnualSummaryResponse getSummary(int year, YearMonth currentMonth) {
		if (year < 1900 || year > 2100) {
			throw new IllegalArgumentException("year must be between 1900 and 2100");
		}
		Long userId = authenticatedUserAccessor.requireUserId();
		recurringExpenseGenerator.generateThrough(userId, YearMonth.of(year, MONTHS));

		List<Salary> salaries = salaryRepository.findAll(
				SalaryRepository.withFilters(userId, null, null, year, null));
		List<MonthlyExpense> fixedExpenses = monthlyExpenseRepository.findAll(
				MonthlyExpenseRepository.withFilters(userId, null, null, year, null));
		List<CardSpending> cardSpending = creditCardTransactionRepository
				.findSpendingByUserIdAndReferenceYear(userId, year);
		Map<String, ExpenseCategory> userRules = cardCategoryRuleRepository.findByUserId(userId).stream()
				.collect(Collectors.toMap(CardCategoryRule::getMerchantKey, CardCategoryRule::getCategory));

		int lastCountedMonth = lastCountedMonth(year, currentMonth);
		Map<String, BigDecimal[]> cards = cardsByName(cardSpending);
		List<Month> months = months(
				salaries, fixedExpenses, cards, invested(fixedExpenses, cardSpending, userRules), lastCountedMonth);
		List<Month> counted = months.subList(0, lastCountedMonth);

		BigDecimal incomeTotal = sum(counted.stream().map(Month::income).toList());
		BigDecimal fixedExpensesTotal = sum(counted.stream().map(Month::fixedExpenses).toList());
		BigDecimal expensesTotal = sum(counted.stream().map(Month::expenses).toList());
		BigDecimal investedTotal = sum(counted.stream().map(Month::invested).toList());
		BigDecimal balance = sum(counted.stream().map(Month::balance).toList());
		int monthsWithMovement = (int) counted.stream()
				.filter(month -> month.income().signum() != 0
						|| month.expenses().signum() != 0
						|| month.invested().signum() != 0)
				.count();

		List<MerchantSpending> merchants = merchants(cardSpending, userRules, lastCountedMonth);
		return new AnnualSummaryResponse(
				year,
				monthsWithMovement,
				incomeTotal,
				fixedExpensesTotal,
				sum(counted.stream().flatMap(month -> month.cards().stream()).toList()),
				expensesTotal,
				investedTotal,
				balance,
				savingsRate(balance.add(investedTotal), incomeTotal),
				average(incomeTotal, monthsWithMovement),
				average(expensesTotal, monthsWithMovement),
				List.copyOf(cards.keySet()),
				months,
				incomeSources(salaries, lastCountedMonth),
				categories(fixedExpenses, merchants, lastCountedMonth),
				merchants);
	}

	/** Zero for a future year, when every month is a forecast. */
	private int lastCountedMonth(int year, YearMonth currentMonth) {
		if (year < currentMonth.getYear()) {
			return MONTHS;
		}
		return year == currentMonth.getYear() ? currentMonth.getMonthValue() : 0;
	}

	private Map<String, BigDecimal[]> cardsByName(List<CardSpending> cardSpending) {
		Map<String, BigDecimal[]> cards = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		for (CardSpending spending : cardSpending) {
			add(cards.computeIfAbsent(spending.cardName(), name -> emptyMonths()),
					spending.month(), spending.amount());
		}
		return cards;
	}

	private BigDecimal[] invested(
			List<MonthlyExpense> fixedExpenses,
			List<CardSpending> cardSpending,
			Map<String, ExpenseCategory> userRules) {
		BigDecimal[] invested = emptyMonths();
		fixedExpenses.stream()
				.filter(expense -> expense.getCategory() == ExpenseCategory.INVESTMENT)
				.forEach(expense -> add(invested, expense.getDueDate().getMonthValue(), expense.getAmount()));
		cardSpending.stream()
				.filter(spending -> CardTransactionClassifier.isInvestment(spending.title(), userRules))
				.forEach(spending -> add(invested, spending.month(), spending.amount()));
		return invested;
	}

	private List<Month> months(
			List<Salary> salaries,
			List<MonthlyExpense> fixedExpenses,
			Map<String, BigDecimal[]> cards,
			BigDecimal[] invested,
			int lastCountedMonth) {
		BigDecimal[] income = emptyMonths();
		salaries.forEach(salary -> add(income, salary.getPaymentDate().getMonthValue(), salary.getAmount()));
		BigDecimal[] fixed = emptyMonths();
		fixedExpenses.forEach(expense -> add(fixed, expense.getDueDate().getMonthValue(), expense.getAmount()));

		List<Month> months = new ArrayList<>();
		for (int index = 0; index < MONTHS; index++) {
			int position = index;
			List<BigDecimal> cardAmounts = cards.values().stream().map(amounts -> amounts[position]).toList();
			BigDecimal expenses = fixed[index].add(sum(cardAmounts)).subtract(invested[index]);
			months.add(new Month(
					index + 1,
					index + 1 > lastCountedMonth,
					income[index],
					fixed[index],
					cardAmounts,
					expenses,
					invested[index],
					income[index].subtract(expenses).subtract(invested[index])));
		}
		return months;
	}

	private List<IncomeSource> incomeSources(List<Salary> salaries, int lastCountedMonth) {
		record Source(SalaryType type, String description) {
		}
		Map<Source, String> names = new LinkedHashMap<>();
		Map<Source, BigDecimal[]> amounts = new LinkedHashMap<>();
		for (Salary salary : salaries) {
			String description = salary.getDescription() == null ? "" : salary.getDescription().trim();
			Source source = new Source(salary.getType(), description.toLowerCase(Locale.ROOT));
			names.putIfAbsent(source, description);
			add(amounts.computeIfAbsent(source, key -> emptyMonths()),
					salary.getPaymentDate().getMonthValue(), salary.getAmount());
		}
		return amounts.entrySet().stream()
				.map(entry -> new IncomeSource(
						entry.getKey().type(),
						names.get(entry.getKey()),
						List.of(entry.getValue()),
						sum(List.of(entry.getValue()).subList(0, lastCountedMonth))))
				.sorted(Comparator.comparing(IncomeSource::total).reversed())
				.toList();
	}

	private List<MerchantSpending> merchants(
			List<CardSpending> cardSpending,
			Map<String, ExpenseCategory> userRules,
			int lastCountedMonth) {
		Map<String, MerchantSpending> merchants = new LinkedHashMap<>();
		for (CardSpending spending : cardSpending) {
			if (spending.month() > lastCountedMonth) {
				continue;
			}
			String key = CardTransactionClassifier.merchantKey(spending.title());
			merchants.merge(
					key,
					new MerchantSpending(
							key,
							CardTransactionClassifier.merchantName(spending.title()),
							CardTransactionClassifier.classify(key, userRules),
							spending.count(),
							spending.refunded(),
							spending.amount()),
					(current, added) -> new MerchantSpending(
							key,
							current.name(),
							current.category(),
							current.transactionCount() + added.transactionCount(),
							current.refunded().add(added.refunded()),
							current.total().add(added.total())));
		}
		return merchants.values().stream()
				.sorted(Comparator.comparing(MerchantSpending::total).reversed())
				.toList();
	}

	private List<CategorySpending> categories(
			List<MonthlyExpense> fixedExpenses,
			List<MerchantSpending> merchants,
			int lastCountedMonth) {
		Map<ExpenseCategory, BigDecimal> fixed = new EnumMap<>(ExpenseCategory.class);
		fixedExpenses.stream()
				.filter(expense -> expense.getDueDate().getMonthValue() <= lastCountedMonth)
				.forEach(expense -> fixed.merge(expense.getCategory(), expense.getAmount(), BigDecimal::add));
		Map<ExpenseCategory, BigDecimal> card = new EnumMap<>(ExpenseCategory.class);
		merchants.forEach(merchant -> card.merge(merchant.category(), merchant.total(), BigDecimal::add));

		return Arrays.stream(ExpenseCategory.values())
				.filter(category -> fixed.containsKey(category) || card.containsKey(category))
				.map(category -> {
					BigDecimal fixedAmount = fixed.getOrDefault(category, BigDecimal.ZERO);
					BigDecimal cardAmount = card.getOrDefault(category, BigDecimal.ZERO);
					return new CategorySpending(
							category, fixedAmount, cardAmount, fixedAmount.add(cardAmount));
				})
				.sorted(Comparator.comparing(CategorySpending::total).reversed())
				.toList();
	}

	private BigDecimal savingsRate(BigDecimal saved, BigDecimal income) {
		return income.signum() == 0
				? null
				: saved.multiply(BigDecimal.valueOf(100)).divide(income, 1, RoundingMode.HALF_UP);
	}

	private BigDecimal average(BigDecimal total, int months) {
		return months == 0
				? BigDecimal.ZERO
				: total.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
	}

	private static BigDecimal[] emptyMonths() {
		BigDecimal[] months = new BigDecimal[MONTHS];
		Arrays.fill(months, BigDecimal.ZERO);
		return months;
	}

	private static void add(BigDecimal[] months, int month, BigDecimal amount) {
		months[month - 1] = months[month - 1].add(amount);
	}

	private static BigDecimal sum(List<BigDecimal> amounts) {
		return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
	}
}
