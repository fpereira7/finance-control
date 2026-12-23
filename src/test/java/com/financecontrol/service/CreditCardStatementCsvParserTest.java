package com.financecontrol.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.financecontrol.exception.CsvImportException;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CreditCardStatementCsvParserTest {

	private final CreditCardStatementCsvParser parser = new CreditCardStatementCsvParser();

	@Test
	void shouldParseValidRowsAndSkipPayment() {
		String csv = """
				date,title,amount
				2026-08-06,Ifd*Padaria Cheiro de,"27,58"
				2026-07-08,Pagamento recebido,"- 579,28"
				2026-07-08,Am Energia Online - Parcela 8/12,"23,67"
				""";

		CreditCardStatementParseResult result = parser.parse(toStream(csv));

		assertEquals(2, result.lines().size());
		assertEquals(1, result.skippedCount());
		assertEquals(LocalDate.of(2026, 8, 6), result.lines().get(0).date());
		assertEquals("Ifd*Padaria Cheiro de", result.lines().get(0).title());
		assertEquals(new BigDecimal("27.58"), result.lines().get(0).amount());
		assertEquals(new BigDecimal("23.67"), result.lines().get(1).amount());
	}

	@Test
	void shouldFailWhenHeaderIsInvalid() {
		String csv = """
				data,descricao,valor
				2026-08-06,Teste,"10,00"
				""";

		CsvImportException ex = assertThrows(CsvImportException.class, () -> parser.parse(toStream(csv)));
		assertTrue(ex.getMessage().contains("date"));
	}

	@Test
	void shouldFailWhenDateIsInvalid() {
		String csv = """
				date,title,amount
				06/08/2026,Teste,"10,00"
				""";

		CsvImportException ex = assertThrows(CsvImportException.class, () -> parser.parse(toStream(csv)));
		assertTrue(ex.getMessage().contains("invalid date"));
	}

	@Test
	void shouldFailWhenOnlyPaymentsRemain() {
		String csv = """
				date,title,amount
				2026-07-08,Pagamento recebido,"- 579,28"
				""";

		CsvImportException ex = assertThrows(CsvImportException.class, () -> parser.parse(toStream(csv)));
		assertTrue(ex.getMessage().contains("no importable transactions"));
	}

	@Test
	void shouldParseCsvWithUtf8Bom() {
		String csv = """
				date,title,amount
				2026-07-27,Uber UBER * PENDING,"11,25"
				2026-07-03,PAG BOLETO BANCARIO,"-8086,88"
				""";
		byte[] bom = new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
		byte[] content = csv.getBytes(StandardCharsets.UTF_8);
		byte[] withBom = new byte[bom.length + content.length];
		System.arraycopy(bom, 0, withBom, 0, bom.length);
		System.arraycopy(content, 0, withBom, bom.length, content.length);

		CreditCardStatementParseResult result = parser.parse(new ByteArrayInputStream(withBom));

		assertEquals(1, result.lines().size());
		assertEquals(1, result.skippedCount());
		assertEquals("Uber UBER * PENDING", result.lines().getFirst().title());
		assertEquals(new BigDecimal("11.25"), result.lines().getFirst().amount());
	}

	@Test
	void shouldKeepRefundsAsNegativeAmounts() {
		String csv = """
				date,title,amount
				2026-10-12,iFood - NuPay,"75,38"
				2026-10-12,iFood - NuPay,"- 12,10"
				2026-10-10,IOF de volta de Cursor Ai Powered Ide,"- 3,83"
				2026-10-08,Pagamento recebido,"- 3.615,10"
				""";

		CreditCardStatementParseResult result = parser.parse(toStream(csv));

		assertEquals(1, result.skippedCount());
		assertEquals(
				List.of(new BigDecimal("75.38"), new BigDecimal("-12.10"), new BigDecimal("-3.83")),
				result.lines().stream().map(CreditCardStatementLine::amount).toList());
	}

	private ByteArrayInputStream toStream(String csv) {
		return new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8));
	}
}
