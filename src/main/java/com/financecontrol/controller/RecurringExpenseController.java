package com.financecontrol.controller;

import com.financecontrol.dto.RecurringExpenseEndRequest;
import com.financecontrol.dto.RecurringExpenseRequest;
import com.financecontrol.dto.RecurringExpenseResponse;
import com.financecontrol.service.RecurringExpenseService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recurring-expenses")
public class RecurringExpenseController {

	private final RecurringExpenseService recurringExpenseService;

	public RecurringExpenseController(RecurringExpenseService recurringExpenseService) {
		this.recurringExpenseService = recurringExpenseService;
	}

	@GetMapping
	public ResponseEntity<List<RecurringExpenseResponse>> findAll() {
		return ResponseEntity.ok(recurringExpenseService.findAll());
	}

	@PostMapping
	public ResponseEntity<RecurringExpenseResponse> create(@Valid @RequestBody RecurringExpenseRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(recurringExpenseService.create(request));
	}

	@PatchMapping("/{id}/end")
	public ResponseEntity<RecurringExpenseResponse> changeEnd(
			@PathVariable Long id,
			@RequestBody RecurringExpenseEndRequest request) {
		return ResponseEntity.ok(recurringExpenseService.changeEnd(id, request.endMonth()));
	}
}
