package com.financecontrol.repository;

import com.financecontrol.entity.RecurringExpense;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecurringExpenseRepository extends JpaRepository<RecurringExpense, Long> {

	List<RecurringExpense> findByUserIdOrderByDueDayAscIdAsc(Long userId);

	/** Locked so that two requests opening the same month do not both generate it. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select r
			from RecurringExpense r
			where r.userId = :userId
			  and r.generatedUntil < :month
			  and (r.endMonth is null or r.endMonth > r.generatedUntil)
			order by r.id
			""")
	List<RecurringExpense> lockNotGeneratedThrough(
			@Param("userId") Long userId,
			@Param("month") LocalDate month);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from RecurringExpense r where r.id = :id and r.userId = :userId")
	Optional<RecurringExpense> lockByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);
}
