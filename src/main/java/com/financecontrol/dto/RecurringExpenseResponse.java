package com.financecontrol.dto;

import com.financecontrol.entity.ExpenseCategory;
import java.math.BigDecimal;
import java.time.YearMonth;

public record RecurringExpenseResponse(
		Long id,
		String description,
		ExpenseCategory category,
		BigDecimal amount,
		int dueDay,
		YearMonth startMonth,
		YearMonth endMonth
) {
}
