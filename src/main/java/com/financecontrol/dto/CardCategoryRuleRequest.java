package com.financecontrol.dto;

import com.financecontrol.entity.ExpenseCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CardCategoryRuleRequest(
		@NotBlank(message = "merchantKey is required")
		@Size(max = 255, message = "merchantKey must have at most 255 characters")
		String merchantKey,

		@NotNull(message = "category is required")
		ExpenseCategory category
) {
}
