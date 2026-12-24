package com.financecontrol.repository;

import com.financecontrol.entity.CreditCardTransaction;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreditCardTransactionRepository extends JpaRepository<CreditCardTransaction, Long> {

	@Query("""
			select coalesce(sum(t.amount), 0)
			from CreditCardTransaction t
			where t.importBatch.userId = :userId
			  and t.importBatch.referenceYear = :year
			  and t.importBatch.referenceMonth = :month
			""")
	BigDecimal sumAmountByUserIdAndReferenceYearAndReferenceMonth(
			@Param("userId") Long userId,
			@Param("year") int year,
			@Param("month") int month);

	@Query("""
			select count(t)
			from CreditCardTransaction t
			where t.importBatch.userId = :userId
			  and t.importBatch.referenceYear = :year
			  and t.importBatch.referenceMonth = :month
			""")
	long countByUserIdAndReferenceYearAndReferenceMonth(
			@Param("userId") Long userId,
			@Param("year") int year,
			@Param("month") int month);

	@Query("""
			select coalesce(sum(t.amount), 0)
			from CreditCardTransaction t
			where t.importBatch.id = :importBatchId
			""")
	BigDecimal sumAmountByImportBatchId(@Param("importBatchId") Long importBatchId);

	@Query("""
			select new com.financecontrol.repository.CardSpending(
				b.referenceMonth, b.cardName, t.title, sum(t.amount),
				sum(case when t.amount < 0 then -t.amount else 0bd end), count(t))
			from CreditCardTransaction t
			join t.importBatch b
			where b.userId = :userId
			  and b.referenceYear = :year
			group by b.referenceMonth, b.cardName, t.title
			order by b.referenceMonth, b.cardName, t.title
			""")
	List<CardSpending> findSpendingByUserIdAndReferenceYear(
			@Param("userId") Long userId,
			@Param("year") int year);

	List<CreditCardTransaction> findByImportBatchIdOrderByTransactionDateDescIdDesc(Long importBatchId);
}
