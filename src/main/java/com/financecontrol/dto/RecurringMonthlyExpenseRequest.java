package com.financecontrol.dto;

import com.financecontrol.entity.ExpenseCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record RecurringMonthlyExpenseRequest(
		@NotNull(message = "category is required")
		ExpenseCategory category,

		@NotNull(message = "amount is required")
		@DecimalMin(value = "0.01", message = "amount must be greater than zero")
		BigDecimal amount,

		@NotNull(message = "dueDay is required")
		@Min(value = 1, message = "dueDay must be between 1 and 28")
		@Max(value = 28, message = "dueDay must be between 1 and 28")
		Integer dueDay,

		@NotNull(message = "startYear is required")
		@Min(1900)
		@Max(2100)
		Integer startYear,

		@NotNull(message = "startMonth is required")
		@Min(1)
		@Max(12)
		Integer startMonth,

		@NotNull(message = "endYear is required")
		@Min(1900)
		@Max(2100)
		Integer endYear,

		@NotNull(message = "endMonth is required")
		@Min(1)
		@Max(12)
		Integer endMonth
) {
}
