package com.financecontrol.repository;

import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MonthlyExpenseRepository
		extends JpaRepository<MonthlyExpense, Long>, JpaSpecificationExecutor<MonthlyExpense> {

	Optional<MonthlyExpense> findByIdAndUserId(Long id, Long userId);

	@Query("""
			select coalesce(sum(e.amount), 0)
			from MonthlyExpense e
			where e.userId = :userId
			  and e.dueDate between :startDate and :endDate
			""")
	BigDecimal sumAmountByUserIdAndDueDateBetween(
			@Param("userId") Long userId,
			@Param("startDate") LocalDate startDate,
			@Param("endDate") LocalDate endDate);

	@Query("""
			select coalesce(sum(e.amount), 0)
			from MonthlyExpense e
			where e.userId = :userId
			  and e.dueDate between :startDate and :endDate
			  and e.paymentStatus = :paymentStatus
			""")
	BigDecimal sumAmountByUserIdAndDueDateBetweenAndPaymentStatus(
			@Param("userId") Long userId,
			@Param("startDate") LocalDate startDate,
			@Param("endDate") LocalDate endDate,
			@Param("paymentStatus") PaymentStatus paymentStatus);

	long countByUserIdAndDueDateBetweenAndPaymentStatus(
			Long userId,
			LocalDate startDate,
			LocalDate endDate,
			PaymentStatus paymentStatus);

	@Query("select e.referenceMonth from MonthlyExpense e where e.recurringExpenseId = :recurringExpenseId")
	Set<LocalDate> findReferenceMonths(@Param("recurringExpenseId") Long recurringExpenseId);

	List<MonthlyExpense> findByRecurringExpenseIdAndReferenceMonthAfterAndPaymentStatus(
			Long recurringExpenseId,
			LocalDate referenceMonth,
			PaymentStatus paymentStatus);

	@Modifying(flushAutomatically = true)
	@Query("""
			delete from MonthlyExpense e
			where e.recurringExpenseId = :recurringExpenseId
			  and e.referenceMonth > :referenceMonth
			  and e.paymentStatus = com.financecontrol.entity.PaymentStatus.PENDING
			""")
	void deletePendingAfter(
			@Param("recurringExpenseId") Long recurringExpenseId,
			@Param("referenceMonth") LocalDate referenceMonth);

	static Specification<MonthlyExpense> withFilters(
			Long userId,
			ExpenseCategory category,
			PaymentStatus paymentStatus,
			Integer year,
			Integer month) {
		return (root, query, builder) -> {
			List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
			predicates.add(builder.equal(root.get("userId"), userId));

			if (category != null) {
				predicates.add(builder.equal(root.get("category"), category));
			}
			if (paymentStatus != null) {
				predicates.add(builder.equal(root.get("paymentStatus"), paymentStatus));
			}
			if (year != null && month != null) {
				LocalDate start = LocalDate.of(year, month, 1);
				LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
				predicates.add(builder.between(root.get("dueDate"), start, end));
			}
			else if (year != null) {
				LocalDate start = LocalDate.of(year, 1, 1);
				LocalDate end = LocalDate.of(year, 12, 31);
				predicates.add(builder.between(root.get("dueDate"), start, end));
			}

			query.orderBy(builder.asc(root.get("dueDate")), builder.asc(root.get("id")));
			return builder.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
		};
	}
}
