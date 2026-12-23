package com.financecontrol.dto;

import java.time.YearMonth;

/** A null endMonth means the bill has no end. */
public record RecurringExpenseEndRequest(YearMonth endMonth) {
}
