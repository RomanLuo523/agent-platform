package cn.aip.core.runtime.rag;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 表格行级切片自检：xlsx（POI）/ csv，每行一条记录、列名作字段。 */
class TableSectionParserTest {

    @Test
    void parsesXlsxRowsAsRecordSections() throws Exception {
        XSSFWorkbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet("退款政策");
        Row header = sheet.createRow(0);
        header.createCell(0).setCellValue("订单状态");
        header.createCell(1).setCellValue("处理方式");
        Row r1 = sheet.createRow(1);
        r1.createCell(0).setCellValue("已发货");
        r1.createCell(1).setCellValue("联系客服拦截");
        Row r2 = sheet.createRow(2);
        r2.createCell(0).setCellValue("未发货");
        r2.createCell(1).setCellValue("直接退款");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        workbook.close();

        List<String> sections = TableSectionParser.parseXlsx(out.toByteArray());
        assertThat(sections).hasSize(2);
        assertThat(sections.get(0)).contains("订单状态: 已发货").contains("处理方式: 联系客服拦截");
        assertThat(sections.get(1)).contains("未发货").contains("直接退款");
    }

    @Test
    void parsesCsvWithHeader() {
        String csv = "问题,答案\n怎么退款,订单页申请\n怎么发票,订单详情开具";
        List<String> sections = TableSectionParser.parseCsv(csv);
        assertThat(sections).hasSize(2);
        assertThat(sections.get(0)).contains("问题: 怎么退款").contains("答案: 订单页申请");
    }

    @Test
    void csvHandlesQuotedComma() {
        String csv = "name,remark\n\"a,b\",value2";
        List<String> sections = TableSectionParser.parseCsv(csv);
        assertThat(sections.get(0)).contains("name: a,b").contains("remark: value2");
    }

    @Test
    void emptyOrHeaderOnlyYieldsEmpty() {
        assertThat(TableSectionParser.parseCsv("")).isEmpty();
        assertThat(TableSectionParser.parseCsv("a,b\n")).isEmpty();
        assertThat(TableSectionParser.parseXlsx(new byte[0])).isEmpty();
    }
}
