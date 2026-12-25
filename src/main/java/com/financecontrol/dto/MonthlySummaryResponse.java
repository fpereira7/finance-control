package com.financecontrol.dto;

import java.math.BigDecimal;

/**
 * @param expensesTotal fixed expenses and cards, except what was invested
 * @param investedTotal fixed expenses and card transactions of the investment category
 */
public record MonthlySummaryResponse(
		int year,
		int month,
		BigDecimal salariesTotal,
		BigDecimal salariesReceived,
		BigDecimal salariesPending,
		long salariesReceivedCount,
		long salariesPendingCount,
		BigDecimal fixedExpensesTotal,
		BigDecimal fixedExpensesPaid,
		BigDecimal fixedExpensesPending,
		long fixedExpensesPaidCount,
		long fixedExpensesPendingCount,
		BigDecimal creditCardTotal,
		long creditCardTransactionCount,
		BigDecimal expensesTotal,
		BigDecimal investedTotal,
		BigDecimal balance
) {
}
