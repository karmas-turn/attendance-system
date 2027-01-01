package com.university.attendance.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.university.attendance.web.AttendanceDtos.RecordDto;
import com.university.attendance.web.AttendanceDtos.ReportData;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/** CSV and PDF attendance exports. */
@Service
public class ReportService {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'")
            .withZone(ZoneOffset.UTC);
    private static final String[] HEADERS = {
        "Index Number", "Full Name", "Status", "Opening Time", "Opening Distance (m)", "Opening Face Score",
        "Closing Time", "Closing Distance (m)", "Closing Face Score", "Note"
    };

    public byte[] csv(ReportData data) {
        StringBuilder sb = new StringBuilder("\uFEFF"); // BOM so Excel reads UTF-8
        sb.append(String.join(",", HEADERS)).append("\r\n");
        for (String[] row : rows(data.rows())) {
            for (int i = 0; i < row.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(csvCell(row[i]));
            }
            sb.append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] pdf(ReportData data) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 24, 24, 24, 24);
            PdfWriter.getInstance(doc, out);
            doc.open();
            Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font meta = FontFactory.getFont(FontFactory.HELVETICA, 9);
            Font head = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
            Font cell = FontFactory.getFont(FontFactory.HELVETICA, 8);

            var s = data.session();
            doc.add(new Paragraph("Attendance Report: " + s.courseCode() + " " + s.courseTitle(), title));
            doc.add(new Paragraph("Hall: " + s.hallName() + ", " + s.buildingName()
                    + "   Session started: " + fmt(s.createdAt()) + "   Phase: " + s.phase(), meta));
            doc.add(new Paragraph(" ", meta));

            PdfPTable table = new PdfPTable(new float[] {9, 17, 11, 12, 7, 7, 12, 7, 7, 11});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            for (String h : HEADERS) {
                PdfPCell c = new PdfPCell(new Phrase(h, head));
                c.setBackgroundColor(new Color(22, 163, 74));
                c.setHorizontalAlignment(Element.ALIGN_CENTER);
                c.setPadding(4);
                table.addCell(c);
            }
            for (String[] row : rows(data.rows())) {
                for (String v : row) {
                    PdfPCell c = new PdfPCell(new Phrase(v, cell));
                    c.setPadding(3);
                    table.addCell(c);
                }
            }
            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Could not generate PDF", e);
        }
    }

    private static List<String[]> rows(List<RecordDto> list) {
        return list.stream().map(r -> new String[] {
            nz(r.indexNumber()), r.studentName(), r.finalStatus().name(),
            fmt(r.startCheckInTime()), num(r.startDistanceMeters(), 1), num(r.startFaceScore(), 3),
            fmt(r.endCheckInTime()), num(r.endDistanceMeters(), 1), num(r.endFaceScore(), 3),
            nz(r.excuseNote())
        }).toList();
    }

    /** Quotes the cell and neutralises spreadsheet formula injection (=, +, -, @, tab, CR). */
    static String csvCell(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    private static String fmt(Instant t) {
        return t == null ? "" : TS.format(t);
    }

    private static String num(Double d, int decimals) {
        return d == null ? "" : String.format(Locale.ROOT, "%." + decimals + "f", d);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
