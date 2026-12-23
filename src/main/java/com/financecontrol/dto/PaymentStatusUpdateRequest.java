package com.financecontrol.dto;

import com.financecontrol.entity.PaymentStatus;
import jakarta.validation.constraints.NotNull;

public record PaymentStatusUpdateRequest(
		@NotNull(message = "paymentStatus is required")
		PaymentStatus paymentStatus
) {
}
