package com.financecontrol.repository;

import java.math.BigDecimal;

/**
 * Transactions with the same title, added up by statement month and card.
 *
 * @param amount charges minus refunds
 * @param refunded refunds only, as a positive amount
 */
public record CardSpending(
		int month, String cardName, String title, BigDecimal amount, BigDecimal refunded, long count) {
}
