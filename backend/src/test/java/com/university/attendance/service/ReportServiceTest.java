package com.university.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReportServiceTest {

    @Test
    void quotesAndEscapesCells() {
        assertThat(ReportService.csvCell("Ada \"Ace\" Lovelace")).isEqualTo("\"Ada \"\"Ace\"\" Lovelace\"");
        assertThat(ReportService.csvCell(null)).isEqualTo("\"\"");
    }

    @Test
    void neutralisesSpreadsheetFormulas() {
        assertThat(ReportService.csvCell("=HYPERLINK(\"http://evil\")")).startsWith("\"'=");
        assertThat(ReportService.csvCell("+1")).isEqualTo("\"'+1\"");
        assertThat(ReportService.csvCell("-1")).isEqualTo("\"'-1\"");
        assertThat(ReportService.csvCell("@SUM(A1)")).isEqualTo("\"'@SUM(A1)\"");
    }
}
