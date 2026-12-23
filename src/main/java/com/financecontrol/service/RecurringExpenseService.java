package com.financecontrol.service;

import com.financecontrol.dto.MonthlyExpenseRequest;
import com.financecontrol.dto.RecurringExpenseRequest;
import com.financecontrol.dto.RecurringExpenseResponse;
import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.PaymentStatus;
import com.financecontrol.entity.RecurringExpense;
import com.financecontrol.exception.ResourceNotFoundException;
import com.financecontrol.mapper.MonthlyExpenseMapper;
import com.financecontrol.mapper.RecurringExpenseMapper;
import com.financecontrol.repository.MonthlyExpenseRepository;
import com.financecontrol.repository.RecurringExpenseRepository;
import com.financecontrol.security.AuthenticatedUserAccessor;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecurringExpenseService {

	private static final int MAX_MONTHS_FROM_NOW = 24;

	private final RecurringExpenseRepository recurringExpenseRepository;
	private final MonthlyExpenseRepository monthlyExpenseRepository;
	private final RecurringExpenseMapper recurringExpenseMapper;
	private final AuthenticatedUserAccessor authenticatedUserAccessor;

	public RecurringExpenseService(
			RecurringExpenseRepository recurringExpenseRepository,
			MonthlyExpenseRepository monthlyExpenseRepository,
			RecurringExpenseMapper recurringExpenseMapper,
			AuthenticatedUserAccessor authenticatedUserAccessor) {
		this.recurringExpenseRepository = recurringExpenseRepository;
		this.monthlyExpenseRepository = monthlyExpenseRepository;
		this.recurringExpenseMapper = recurringExpenseMapper;
		this.authenticatedUserAccessor = authenticatedUserAccessor;
	}

	@Transactional(readOnly = true)
	public List<RecurringExpenseResponse> findAll() {
		return recurringExpenseRepository
				.findByUserIdOrderByDueDayAscIdAsc(authenticatedUserAccessor.requireUserId())
				.stream()
				.map(recurringExpenseMapper::toResponse)
				.toList();
	}

	@Transactional
	public RecurringExpenseResponse create(RecurringExpenseRequest request) {
		YearMonth now = YearMonth.now();
		if (request.startMonth().isBefore(now.minusMonths(MAX_MONTHS_FROM_NOW))
				|| request.startMonth().isAfter(now.plusMonths(MAX_MONTHS_FROM_NOW))) {
			throw new IllegalArgumentException("startMonth must be within 24 months of the current month");
		}
		validateEnd(request.startMonth(), request.endMonth());

		RecurringExpense recurring = recurringExpenseMapper.toEntity(request);
		recurring.setUserId(authenticatedUserAccessor.requireUserId());
		return recurringExpenseMapper.toResponse(recurringExpenseRepository.save(recurring));
	}

	/** Moves or removes the end. Pending rows after the new end are deleted; paid ones are kept. */
	@Transactional
	public RecurringExpenseResponse changeEnd(Long id, YearMonth endMonth) {
		RecurringExpense recurring = lockOrThrow(id);
		validateEnd(YearMonth.from(recurring.getStartMonth()), endMonth);
		if (endMonth == null) {
			recurring.setEndMonth(null);
		}
		else {
			endAt(recurring, endMonth.atDay(1));
		}
		return recurringExpenseMapper.toResponse(recurring);
	}

	/** Applies an edit to the bill and to its later months that are still pending. */
	void updateFrom(MonthlyExpense expense, MonthlyExpenseRequest request) {
		RecurringExpense recurring = lockOrThrow(expense.getRecurringExpenseId());
		// Compare days so that editing Feb 28 does not turn a "day 31" bill into "day 28".
		boolean dayChanged = expense.getDueDate().getDayOfMonth() != request.dueDate().getDayOfMonth();
		if (dayChanged) {
			recurring.setDueDay(request.dueDate().getDayOfMonth());
		}
		recurring.setDescription(MonthlyExpenseMapper.normalizeDescription(request.description()));
		recurring.setCategory(request.category());
		recurring.setAmount(request.amount());

		List<MonthlyExpense> later = monthlyExpenseRepository
				.findByRecurringExpenseIdAndReferenceMonthAfterAndPaymentStatus(
						recurring.getId(), expense.getReferenceMonth(), PaymentStatus.PENDING);
		for (MonthlyExpense item : later) {
			item.setDescription(recurring.getDescription());
			item.setCategory(recurring.getCategory());
			item.setAmount(recurring.getAmount());
			if (dayChanged) {
				item.setDueDate(RecurringExpenseGenerator.dueDateFor(
						item.getReferenceMonth(), recurring.getDueDay()));
			}
		}
	}

	/** Ends the bill in the month before the given row. */
	void endBefore(MonthlyExpense expense) {
		RecurringExpense recurring = lockOrThrow(expense.getRecurringExpenseId());
		LocalDate end = expense.getReferenceMonth().minusMonths(1);
		if (end.isBefore(recurring.getStartMonth())) {
			monthlyExpenseRepository.deletePendingAfter(recurring.getId(), end);
			recurringExpenseRepository.delete(recurring);
			return;
		}
		endAt(recurring, end);
	}

	private void endAt(RecurringExpense recurring, LocalDate end) {
		monthlyExpenseRepository.deletePendingAfter(recurring.getId(), end);
		recurring.setEndMonth(end);
		if (recurring.getGeneratedUntil().isAfter(end)) {
			recurring.setGeneratedUntil(end);
		}
	}

	private void validateEnd(YearMonth start, YearMonth end) {
		if (end != null && end.isBefore(start)) {
			throw new IllegalArgumentException("endMonth must be on or after startMonth");
		}
	}

	private RecurringExpense lockOrThrow(Long id) {
		return recurringExpenseRepository.lockByIdAndUserId(id, authenticatedUserAccessor.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Recurring expense not found: " + id));
	}
}
