package com.financecontrol.mapper;

import com.financecontrol.dto.RecurringExpenseRequest;
import com.financecontrol.dto.RecurringExpenseResponse;
import com.financecontrol.entity.RecurringExpense;
import java.time.YearMonth;
import org.springframework.stereotype.Component;

@Component
public class RecurringExpenseMapper {

	public RecurringExpense toEntity(RecurringExpenseRequest request) {
		RecurringExpense recurring = new RecurringExpense();
		recurring.setDescription(MonthlyExpenseMapper.normalizeDescription(request.description()));
		recurring.setCategory(request.category());
		recurring.setAmount(request.amount());
		recurring.setDueDay(request.dueDay());
		recurring.setStartMonth(request.startMonth().atDay(1));
		recurring.setEndMonth(request.endMonth() == null ? null : request.endMonth().atDay(1));
		recurring.setGeneratedUntil(request.startMonth().minusMonths(1).atDay(1));
		return recurring;
	}

	public RecurringExpenseResponse toResponse(RecurringExpense recurring) {
		return new RecurringExpenseResponse(
				recurring.getId(),
				recurring.getDescription(),
				recurring.getCategory(),
				recurring.getAmount(),
				recurring.getDueDay(),
				YearMonth.from(recurring.getStartMonth()),
				recurring.getEndMonth() == null ? null : YearMonth.from(recurring.getEndMonth())
		);
	}
}
