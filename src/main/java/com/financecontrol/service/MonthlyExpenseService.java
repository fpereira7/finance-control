package com.financecontrol.service;

import com.financecontrol.dto.MonthlyExpenseRequest;
import com.financecontrol.dto.MonthlyExpenseResponse;
import com.financecontrol.dto.RecurrenceScope;
import com.financecontrol.dto.RecurringMonthlyExpenseRequest;
import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.PaymentStatus;
import com.financecontrol.exception.ResourceNotFoundException;
import com.financecontrol.mapper.MonthlyExpenseMapper;
import com.financecontrol.repository.MonthlyExpenseRepository;
import com.financecontrol.security.AuthenticatedUserAccessor;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MonthlyExpenseService {

	private final MonthlyExpenseRepository monthlyExpenseRepository;
	private final MonthlyExpenseMapper monthlyExpenseMapper;
	private final AuthenticatedUserAccessor authenticatedUserAccessor;
	private final RecurringExpenseGenerator recurringExpenseGenerator;
	private final RecurringExpenseService recurringExpenseService;

	public MonthlyExpenseService(
			MonthlyExpenseRepository monthlyExpenseRepository,
			MonthlyExpenseMapper monthlyExpenseMapper,
			AuthenticatedUserAccessor authenticatedUserAccessor,
			RecurringExpenseGenerator recurringExpenseGenerator,
			RecurringExpenseService recurringExpenseService) {
		this.monthlyExpenseRepository = monthlyExpenseRepository;
		this.monthlyExpenseMapper = monthlyExpenseMapper;
		this.authenticatedUserAccessor = authenticatedUserAccessor;
		this.recurringExpenseGenerator = recurringExpenseGenerator;
		this.recurringExpenseService = recurringExpenseService;
	}

	@Transactional
	public List<MonthlyExpenseResponse> findAll(
			ExpenseCategory category,
			PaymentStatus paymentStatus,
			Integer year,
			Integer month) {
		validateYearMonth(year, month);
		Long userId = authenticatedUserAccessor.requireUserId();
		recurringExpenseGenerator.generateThrough(userId, lastRequestedMonth(year, month));

		return monthlyExpenseRepository
				.findAll(MonthlyExpenseRepository.withFilters(userId, category, paymentStatus, year, month))
				.stream()
				.map(monthlyExpenseMapper::toResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public MonthlyExpenseResponse findById(Long id) {
		return monthlyExpenseMapper.toResponse(getOrThrow(id));
	}

	@Transactional
	public MonthlyExpenseResponse create(MonthlyExpenseRequest request) {
		Long userId = authenticatedUserAccessor.requireUserId();
		MonthlyExpense expense = monthlyExpenseMapper.toEntity(request);
		expense.setUserId(userId);
		MonthlyExpense saved = monthlyExpenseRepository.save(expense);
		return monthlyExpenseMapper.toResponse(saved);
	}

	@Transactional
	public List<MonthlyExpenseResponse> createRecurring(RecurringMonthlyExpenseRequest request) {
		YearMonth start = YearMonth.of(request.startYear(), request.startMonth());
		YearMonth end = YearMonth.of(request.endYear(), request.endMonth());
		if (end.isBefore(start)) {
			throw new IllegalArgumentException("end period must be on or after start period");
		}

		long monthCount = ChronoUnit.MONTHS.between(start, end) + 1;
		if (monthCount > 24) {
			throw new IllegalArgumentException("recurring period cannot exceed 24 months");
		}

		Long userId = authenticatedUserAccessor.requireUserId();
		UUID groupId = UUID.randomUUID();
		List<MonthlyExpense> expenses = new ArrayList<>();
		for (YearMonth current = start; !current.isAfter(end); current = current.plusMonths(1)) {
			MonthlyExpense expense = new MonthlyExpense();
			expense.setUserId(userId);
			expense.setCategory(request.category());
			expense.setAmount(request.amount());
			expense.setDueDate(dueDateFor(current, request.dueDay()));
			expense.setPaymentStatus(PaymentStatus.PENDING);
			expense.setRecurrenceGroupId(groupId);
			expenses.add(expense);
		}

		return monthlyExpenseRepository.saveAll(expenses).stream()
				.map(monthlyExpenseMapper::toResponse)
				.toList();
	}

	@Transactional
	public MonthlyExpenseResponse update(Long id, MonthlyExpenseRequest request, RecurrenceScope scope) {
		MonthlyExpense expense = getOrThrow(id);
		if (scope == RecurrenceScope.THIS_AND_FUTURE) {
			requireRecurring(expense);
			recurringExpenseService.updateFrom(expense, request);
		}
		monthlyExpenseMapper.updateEntity(expense, request);
		return monthlyExpenseMapper.toResponse(expense);
	}

	@Transactional
	public MonthlyExpenseResponse updatePaymentStatus(Long id, PaymentStatus paymentStatus) {
		MonthlyExpense expense = getOrThrow(id);
		expense.setPaymentStatus(paymentStatus);
		return monthlyExpenseMapper.toResponse(expense);
	}

	@Transactional
	public void delete(Long id, RecurrenceScope scope) {
		MonthlyExpense expense = getOrThrow(id);
		monthlyExpenseRepository.delete(expense);
		if (scope == RecurrenceScope.THIS_AND_FUTURE) {
			requireRecurring(expense);
			recurringExpenseService.endBefore(expense);
		}
	}

	private void requireRecurring(MonthlyExpense expense) {
		if (expense.getRecurringExpenseId() == null) {
			throw new IllegalArgumentException("expense does not belong to a recurring expense");
		}
	}

	private YearMonth lastRequestedMonth(Integer year, Integer month) {
		if (year == null) {
			return YearMonth.now();
		}
		return YearMonth.of(year, month == null ? 12 : month);
	}

	private MonthlyExpense getOrThrow(Long id) {
		Long userId = authenticatedUserAccessor.requireUserId();
		return monthlyExpenseRepository.findByIdAndUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Monthly expense not found: " + id));
	}

	private void validateYearMonth(Integer year, Integer month) {
		if (month != null && year == null) {
			throw new IllegalArgumentException("year is required when month is provided");
		}
		if (year != null && (year < 1900 || year > 2100)) {
			throw new IllegalArgumentException("year must be between 1900 and 2100");
		}
		if (month != null && (month < 1 || month > 12)) {
			throw new IllegalArgumentException("month must be between 1 and 12");
		}
	}

	private LocalDate dueDateFor(YearMonth month, int dueDay) {
		int day = Math.min(dueDay, month.lengthOfMonth());
		return month.atDay(day);
	}
}
