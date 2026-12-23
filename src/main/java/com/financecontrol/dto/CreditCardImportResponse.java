package com.financecontrol.dto;

import java.time.Instant;

public record CreditCardImportResponse(
		Long importBatchId,
		String fileName,
		String cardName,
		Instant importedAt,
		int referenceYear,
		int referenceMonth,
		int rowsImported,
		int rowsSkipped
) {
}
