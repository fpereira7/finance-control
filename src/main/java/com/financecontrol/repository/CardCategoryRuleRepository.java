package com.financecontrol.repository;

import com.financecontrol.entity.CardCategoryRule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CardCategoryRuleRepository extends JpaRepository<CardCategoryRule, Long> {

	List<CardCategoryRule> findByUserId(Long userId);

	@Modifying(clearAutomatically = true)
	@Query(nativeQuery = true, value = """
			insert into card_category_rules (user_id, merchant_key, category)
			values (:userId, :merchantKey, :category)
			on conflict (user_id, merchant_key)
			do update set category = excluded.category, updated_at = now()
			""")
	void upsert(
			@Param("userId") Long userId,
			@Param("merchantKey") String merchantKey,
			@Param("category") String category);
}
