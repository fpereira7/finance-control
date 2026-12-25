package com.financecontrol.dto;

import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.SalaryType;
import java.math.BigDecimal;
import java.util.List;

/**
 * Every total leaves out the months after the current one, which come marked as forecast.
 *
 * @param monthsWithMovement months used as the divisor of the averages
 * @param expensesTotal fixed expenses and cards, except what was invested
 * @param investedTotal fixed expenses and card transactions of the investment category
 * @param savingsRate percentage of the income that was not spent, investments included, or null without income
 * @param cardNames order of {@link Month#cards()}
 */
public record AnnualSummaryResponse(
		int year,
		int monthsWithMovement,
		BigDecimal incomeTotal,
		BigDecimal fixedExpensesTotal,
		BigDecimal creditCardTotal,
		BigDecimal expensesTotal,
		BigDecimal investedTotal,
		BigDecimal balance,
		BigDecimal savingsRate,
		BigDecimal averageIncome,
		BigDecimal averageExpenses,
		List<String> cardNames,
		List<Month> months,
		List<IncomeSource> incomeSources,
		List<CategorySpending> categories,
		List<MerchantSpending> merchants
) {

	public record Month(
			int month,
			boolean forecast,
			BigDecimal income,
			BigDecimal fixedExpenses,
			List<BigDecimal> cards,
			BigDecimal expenses,
			BigDecimal invested,
			BigDecimal balance
	) {
	}

	/** @param months income of each month, from January to December, forecasts included */
	public record IncomeSource(
			SalaryType type,
			String description,
			List<BigDecimal> months,
			BigDecimal total
	) {
	}

	public record CategorySpending(
			ExpenseCategory category,
			BigDecimal fixedExpenses,
			BigDecimal creditCard,
			BigDecimal total
	) {
	}

	/**
	 * @param merchantKey identifies the merchant when changing its category
	 * @param refunded amount given back, already subtracted from the total
	 */
	public record MerchantSpending(
			String merchantKey,
			String name,
			ExpenseCategory category,
			long transactionCount,
			BigDecimal refunded,
			BigDecimal total
	) {
	}
}
