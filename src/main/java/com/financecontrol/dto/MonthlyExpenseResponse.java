package com.financecontrol.dto;

import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record MonthlyExpenseResponse(
		Long id,
		String description,
		ExpenseCategory category,
		BigDecimal amount,
		LocalDate dueDate,
		PaymentStatus paymentStatus,
		UUID recurrenceGroupId,
		Long recurringExpenseId,
		Instant createdAt,
		Instant updatedAt
) {
}
