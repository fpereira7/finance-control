package com.financecontrol.service;

import com.financecontrol.dto.CardCategoryRuleRequest;
import com.financecontrol.repository.CardCategoryRuleRepository;
import com.financecontrol.security.AuthenticatedUserAccessor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CardCategoryRuleService {

	private final CardCategoryRuleRepository cardCategoryRuleRepository;
	private final AuthenticatedUserAccessor authenticatedUserAccessor;

	public CardCategoryRuleService(
			CardCategoryRuleRepository cardCategoryRuleRepository,
			AuthenticatedUserAccessor authenticatedUserAccessor) {
		this.cardCategoryRuleRepository = cardCategoryRuleRepository;
		this.authenticatedUserAccessor = authenticatedUserAccessor;
	}

	@Transactional
	public void save(CardCategoryRuleRequest request) {
		cardCategoryRuleRepository.upsert(
				authenticatedUserAccessor.requireUserId(),
				request.merchantKey(),
				request.category().name());
	}
}
