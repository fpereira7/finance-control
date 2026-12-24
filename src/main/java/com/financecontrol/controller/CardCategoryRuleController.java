package com.financecontrol.controller;

import com.financecontrol.dto.CardCategoryRuleRequest;
import com.financecontrol.service.CardCategoryRuleService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/card-category-rules")
public class CardCategoryRuleController {

	private final CardCategoryRuleService cardCategoryRuleService;

	public CardCategoryRuleController(CardCategoryRuleService cardCategoryRuleService) {
		this.cardCategoryRuleService = cardCategoryRuleService;
	}

	@PutMapping
	public ResponseEntity<Void> save(@Valid @RequestBody CardCategoryRuleRequest request) {
		cardCategoryRuleService.save(request);
		return ResponseEntity.noContent().build();
	}
}
