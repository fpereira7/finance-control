package com.financecontrol.service;

import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.PaymentStatus;
import com.financecontrol.entity.RecurringExpense;
import com.financecontrol.repository.MonthlyExpenseRepository;
import com.financecontrol.repository.RecurringExpenseRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the monthly rows of fixed bills on demand, when a month is opened.
 * There is no scheduler because the API may be asleep at the turn of the month.
 */
@Component
public class RecurringExpenseGenerator {

	static final int MAX_MONTHS_AHEAD = 24;

	private final RecurringExpenseRepository recurringExpenseRepository;
	private final MonthlyExpenseRepository monthlyExpenseRepository;

	public RecurringExpenseGenerator(
			RecurringExpenseRepository recurringExpenseRepository,
			MonthlyExpenseRepository monthlyExpenseRepository) {
		this.recurringExpenseRepository = recurringExpenseRepository;
		this.monthlyExpenseRepository = monthlyExpenseRepository;
	}

	@Transactional
	public void generateThrough(Long userId, YearMonth requested) {
		YearMonth horizon = YearMonth.now().plusMonths(MAX_MONTHS_AHEAD);
		LocalDate target = (requested.isAfter(horizon) ? horizon : requested).atDay(1);

		for (RecurringExpense recurring : recurringExpenseRepository.lockNotGeneratedThrough(userId, target)) {
			generate(recurring, target);
		}
	}

	private void generate(RecurringExpense recurring, LocalDate target) {
		LocalDate end = recurring.getEndMonth();
		LocalDate last = end != null && end.isBefore(target) ? end : target;
		Set<LocalDate> existing = monthlyExpenseRepository.findReferenceMonths(recurring.getId());

		List<MonthlyExpense> expenses = new ArrayList<>();
		for (LocalDate month = recurring.getGeneratedUntil().plusMonths(1);
				!month.isAfter(last);
				month = month.plusMonths(1)) {
			if (!existing.contains(month)) {
				expenses.add(toExpense(recurring, month));
			}
		}
		monthlyExpenseRepository.saveAll(expenses);
		recurring.setGeneratedUntil(last);
	}

	private MonthlyExpense toExpense(RecurringExpense recurring, LocalDate month) {
		MonthlyExpense expense = new MonthlyExpense();
		expense.setUserId(recurring.getUserId());
		expense.setRecurringExpenseId(recurring.getId());
		expense.setReferenceMonth(month);
		expense.setDescription(recurring.getDescription());
		expense.setCategory(recurring.getCategory());
		expense.setAmount(recurring.getAmount());
		expense.setDueDate(dueDateFor(month, recurring.getDueDay()));
		expense.setPaymentStatus(PaymentStatus.PENDING);
		return expense;
	}

	/** Day 31 falls on the last day of shorter months. */
	static LocalDate dueDateFor(LocalDate month, int dueDay) {
		return month.withDayOfMonth(Math.min(dueDay, month.lengthOfMonth()));
	}
}
