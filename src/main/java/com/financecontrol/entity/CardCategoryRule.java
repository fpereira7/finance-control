package com.financecontrol.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Read only: rules are written by {@code CardCategoryRuleRepository.upsert}. */
@Entity
@Table(name = "card_category_rules")
public class CardCategoryRule {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "merchant_key", nullable = false, length = 255)
	private String merchantKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 50)
	private ExpenseCategory category;

	protected CardCategoryRule() {
	}

	public CardCategoryRule(Long userId, String merchantKey, ExpenseCategory category) {
		this.userId = userId;
		this.merchantKey = merchantKey;
		this.category = category;
	}

	public Long getId() {
		return id;
	}

	public Long getUserId() {
		return userId;
	}

	public String getMerchantKey() {
		return merchantKey;
	}

	public ExpenseCategory getCategory() {
		return category;
	}
}
