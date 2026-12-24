package com.financecontrol.controller;

import com.financecontrol.dto.AnnualSummaryResponse;
import com.financecontrol.service.AnnualSummaryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/annual-summary")
public class AnnualSummaryController {

	private final AnnualSummaryService annualSummaryService;

	public AnnualSummaryController(AnnualSummaryService annualSummaryService) {
		this.annualSummaryService = annualSummaryService;
	}

	@GetMapping
	public ResponseEntity<AnnualSummaryResponse> getSummary(@RequestParam int year) {
		return ResponseEntity.ok(annualSummaryService.getSummary(year));
	}
}
