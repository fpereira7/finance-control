package com.financecontrol.repository;

import java.math.BigDecimal;

/** Transactions with the same title, added up by statement month and card. */
public record CardSpending(int month, String cardName, String title, BigDecimal amount, long count) {
}
