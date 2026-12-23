package com.financecontrol.dto;

import com.financecontrol.entity.ExpenseCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.YearMonth;

public record RecurringExpenseRequest(
		@Size(max = 255, message = "description must have at most 255 characters")
		String description,

		@NotNull(message = "category is required")
		ExpenseCategory category,

		@NotNull(message = "amount is required")
		@DecimalMin(value = "0.01", message = "amount must be greater than zero")
		BigDecimal amount,

		@NotNull(message = "dueDay is required")
		@Min(value = 1, message = "dueDay must be between 1 and 31")
		@Max(value = 31, message = "dueDay must be between 1 and 31")
		Integer dueDay,

		@NotNull(message = "startMonth is required")
		YearMonth startMonth,

		YearMonth endMonth
) {
}
