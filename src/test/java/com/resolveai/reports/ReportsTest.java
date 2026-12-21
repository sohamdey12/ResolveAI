package com.resolveai.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ReportsTest {
  @Test
  void escapesSpreadsheetFormulasAndQuotes() {
    assertEquals("\"'  =1+2\"", Reports.cell("  =1+2"));
    assertEquals("\"a,\"\"b\"\"\"", Reports.cell("a,\"b\""));
    assertEquals("\"\"", Reports.cell(null));
  }
}
