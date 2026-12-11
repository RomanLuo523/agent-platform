package cn.aip.core.runtime.rag;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 表格行级切片解析（对齐 Coze 表格知识库语义）：首行为表头（列名），
 * 每行数据独立成片（"列名: 值"）——行即完整记录，避免整表文本化破坏表格语义。
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
public final class TableSectionParser {

    private TableSectionParser() {
    }

    /** xlsx 解析：首个工作表，首行为表头。 */
    public static List<String> parseXlsx(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return List.of();
        }
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            if (workbook.getNumberOfSheets() == 0) {
                return List.of();
            }
            Sheet sheet = workbook.getSheetAt(0);
            List<String> headers = new ArrayList<>();
            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null) {
                return List.of();
            }
            for (Cell cell : headerRow) {
                headers.add(cellText(cell));
            }
            List<String> sections = new ArrayList<>();
            for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) {
                    continue;
                }
                String section = rowSection(headers, row);
                if (!section.isBlank()) {
                    sections.add(section);
                }
            }
            return sections;
        } catch (Exception ex) {
            return List.of();
        }
    }

    /** csv 解析（支持引号包裹逗号）。 */
    public static List<String> parseCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        List<List<String>> rows = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < csv.length(); i++) {
            char c = csv.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                current.add(field.toString());
                field = new StringBuilder();
            } else if (c == '\n' || c == '\r') {
                current.add(field.toString());
                field = new StringBuilder();
                if (!(current.size() == 1 && current.get(0).isEmpty())) {
                    rows.add(current);
                }
                current = new ArrayList<>();
                if (c == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') {
                    i++;
                }
            } else {
                field.append(c);
            }
        }
        current.add(field.toString());
        if (!(current.size() == 1 && current.get(0).isEmpty())) {
            rows.add(current);
        }
        if (rows.isEmpty()) {
            return List.of();
        }
        List<String> headers = rows.get(0);
        List<String> sections = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            StringBuilder section = new StringBuilder();
            for (int c = 0; c < row.size() && c < headers.size(); c++) {
                String value = row.get(c).trim();
                if (value.isEmpty()) {
                    continue;
                }
                if (section.length() > 0) {
                    section.append('\n');
                }
                section.append(headers.get(c).trim()).append(": ").append(value);
            }
            if (section.length() > 0) {
                sections.add(section.toString());
            }
        }
        return sections;
    }

    private static String rowSection(List<String> headers, Row row) {
        StringBuilder section = new StringBuilder();
        for (int c = 0; c < headers.size(); c++) {
            String value = cellText(row.getCell(c));
            if (value.isEmpty() || c >= headers.size()) {
                continue;
            }
            if (section.length() > 0) {
                section.append('\n');
            }
            section.append(headers.get(c)).append(": ").append(value);
        }
        return section.toString();
    }

    private static String cellText(Cell cell) {
        if (cell == null) {
            return "";
        }
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                    ? cell.getDateCellValue().toString()
                    : String.valueOf(cell.getNumericCellValue());
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> cell.getCellFormula() == null ? "" : cell.getCellFormula();
            default -> "";
        };
    }
}
