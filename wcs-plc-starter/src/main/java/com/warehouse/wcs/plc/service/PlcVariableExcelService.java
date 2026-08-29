package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.mapper.PlcVariableMapper;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 变量点表 Excel 导入/导出服务（字段与 PlcVariableEntity 对齐）
 */
@Service
public class PlcVariableExcelService {

    private final PlcVariableMapper variableMapper;

    public PlcVariableExcelService(PlcVariableMapper variableMapper) {
        this.variableMapper = variableMapper;
    }

    /**
     * 导出设备点表为 Excel
     */
    public byte[] exportVariables(String deviceCode) throws Exception {
        List<PlcVariableEntity> variables = getVariables(deviceCode);
        return buildWorkbook("点表_" + deviceCode, variables);
    }

    /**
     * 导出全部设备点表为 Excel（单 sheet，含设备编码列）
     */
    public byte[] exportAllVariables() throws Exception {
        List<PlcVariableEntity> variables = variableMapper.selectList(null);
        return buildWorkbook("全部设备点表", variables);
    }

    private byte[] buildWorkbook(String sheetName, List<PlcVariableEntity> variables) throws Exception {
        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet(sheetName);

        CellStyle headerStyle = createHeaderStyle(workbook);

        boolean includeDevice = variables.stream().anyMatch(v -> v.getDeviceCode() != null && !v.getDeviceCode().isEmpty())
                && !variables.isEmpty() && variables.stream().map(PlcVariableEntity::getDeviceCode).distinct().count() > 1;
        List<String> headers = new ArrayList<>();
        if (includeDevice) {
            headers.add("设备编码");
        }
        headers.addAll(java.util.Arrays.asList("变量名", "PLC地址", "数据类型", "读写方向", "是否轮询",
                "轮询间隔(ms)", "写后校验", "字符串长度", "备注"));
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < headers.size(); i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers.get(i));
            cell.setCellStyle(headerStyle);
            sheet.setColumnWidth(i, 20 * 256);
        }

        int rowIndex = 1;
        for (PlcVariableEntity var : variables) {
            Row row = sheet.createRow(rowIndex++);
            int c = 0;
            if (includeDevice) {
                row.createCell(c++).setCellValue(nvl(var.getDeviceCode()));
            }
            row.createCell(c++).setCellValue(nvl(var.getVarName()));
            row.createCell(c++).setCellValue(nvl(var.getVarAddress()));
            row.createCell(c++).setCellValue(nvl(var.getDataType()));
            row.createCell(c++).setCellValue(nvl(var.getReadWrite()));
            row.createCell(c++).setCellValue(var.getPollEnable() != null && var.getPollEnable() ? "是" : "否");
            row.createCell(c++).setCellValue(var.getPollInterval() == null ? 500 : var.getPollInterval());
            row.createCell(c++).setCellValue(var.getWriteVerify() != null && var.getWriteVerify() ? "是" : "否");
            row.createCell(c++).setCellValue(var.getStrLength() == null ? 0 : var.getStrLength());
            row.createCell(c++).setCellValue(nvl(var.getRemark()));
        }

        sheet.createFreezePane(0, 1);

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        workbook.write(bos);
        workbook.close();
        return bos.toByteArray();
    }

    /**
     * 下载 Excel 导入模板（含说明页）
     */
    public byte[] downloadTemplate() throws Exception {
        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet("变量点表模板");

        CellStyle headerStyle = createHeaderStyle(workbook);

        String[] headers = {"变量名*", "PLC地址*", "数据类型*", "读写方向", "是否轮询",
                           "轮询间隔(ms)", "写后校验", "字符串长度", "备注"};
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(headerStyle);
            sheet.setColumnWidth(i, 20 * 256);
        }

        // S7 示例
        Row exampleRow1 = sheet.createRow(1);
        int c = 0;
        exampleRow1.createCell(c++).setCellValue("motor_speed");
        exampleRow1.createCell(c++).setCellValue("DB1.DBD4");
        exampleRow1.createCell(c++).setCellValue("REAL");
        exampleRow1.createCell(c++).setCellValue("READ");
        exampleRow1.createCell(c++).setCellValue("是");
        exampleRow1.createCell(c++).setCellValue(500);
        exampleRow1.createCell(c++).setCellValue("否");
        exampleRow1.createCell(c++).setCellValue(0);
        exampleRow1.createCell(c++).setCellValue("电机转速");

        // Modbus 示例
        Row exampleRow2 = sheet.createRow(2);
        int c2 = 0;
        exampleRow2.createCell(c2++).setCellValue("temp_avg");
        exampleRow2.createCell(c2++).setCellValue("40001");
        exampleRow2.createCell(c2++).setCellValue("INT");
        exampleRow2.createCell(c2++).setCellValue("READ");
        exampleRow2.createCell(c2++).setCellValue("是");
        exampleRow2.createCell(c2++).setCellValue(1000);
        exampleRow2.createCell(c2++).setCellValue("否");
        exampleRow2.createCell(c2++).setCellValue(0);
        exampleRow2.createCell(c2++).setCellValue("平均温度");

        sheet.createFreezePane(0, 1);

        // 说明 sheet
        Sheet guideSheet = workbook.createSheet("填写说明");
        String[][] guideData = {
            {"字段", "说明", "示例/可选值"},
            {"变量名*", "英文字母+数字+下划线, 唯一标识", "motor_speed, agv_arrived"},
            {"PLC地址*", "S7格式: DB1.DBD4; Modbus: 40001", "DB1.DBX0.0 / 40001"},
            {"数据类型*", "PLC支持的数值类型", "BOOL/INT/UINT/DINT/REAL/BYTE/STRING"},
            {"读写方向", "默认 READ", "READ / WRITE / READ_WRITE"},
            {"是否轮询", "默认 是", "是 / 否"},
            {"轮询间隔(ms)", "默认 500", "500 ~ 10000"},
            {"写后校验", "写入后回读比对, 默认 否", "是 / 否"},
            {"字符串长度", "STRING类型需填写, 默认0", "如 32"},
            {"备注", "可选", "电机运行频率"}
        };
        for (int i = 0; i < guideData.length; i++) {
            Row row = guideSheet.createRow(i);
            for (int j = 0; j < guideData[i].length; j++) {
                row.createCell(j).setCellValue(guideData[i][j]);
            }
        }
        guideSheet.setColumnWidth(0, 20 * 256);
        guideSheet.setColumnWidth(1, 40 * 256);
        guideSheet.setColumnWidth(2, 50 * 256);

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        workbook.write(bos);
        workbook.close();
        return bos.toByteArray();
    }

    /**
     * 导入 Excel 点表到指定设备
     * @return {successCount, failCount, errors: [{row, message}]}
     */
    public Map<String, Object> importVariables(String deviceCode, MultipartFile file) throws Exception {
        Map<String, Object> result = new HashMap<>();
        List<Map<String, String>> errors = new ArrayList<Map<String, String>>();
        int successCount = 0;
        int failCount = 0;

        InputStream is = file.getInputStream();
        Workbook workbook = WorkbookFactory.create(is);
        Sheet sheet = workbook.getSheetAt(0);

        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) continue;

            try {
                String varName = getCellString(row, 0);
                if (varName == null || varName.trim().isEmpty()) {
                    continue;
                }
                varName = varName.trim();

                PlcVariableEntity entity = new PlcVariableEntity();
                entity.setDeviceCode(deviceCode);
                entity.setVarName(varName);
                entity.setVarAddress(getCellString(row, 1));
                entity.setDataType(getCellString(row, 2));
                entity.setReadWrite(getCellString(row, 3));
                entity.setPollEnable("是".equals(getCellString(row, 4)));
                entity.setPollInterval(getCellInt(row, 5));
                entity.setWriteVerify("是".equals(getCellString(row, 6)));
                entity.setStrLength(getCellInt(row, 7));
                entity.setRemark(getCellString(row, 8));

                // 必填校验
                if (entity.getVarName() == null || entity.getVarName().isEmpty()) {
                    throw new RuntimeException("变量名不能为空");
                }
                if (entity.getVarAddress() == null || entity.getVarAddress().isEmpty()) {
                    throw new RuntimeException("PLC地址不能为空");
                }
                if (entity.getDataType() == null || entity.getDataType().isEmpty()) {
                    throw new RuntimeException("数据类型不能为空");
                }

                // 默认值
                if (entity.getReadWrite() == null || entity.getReadWrite().isEmpty()) {
                    entity.setReadWrite("READ");
                }
                if (entity.getPollInterval() == null || entity.getPollInterval() == 0) {
                    entity.setPollInterval(500);
                }

                variableMapper.insert(entity);
                successCount++;
            } catch (Exception e) {
                failCount++;
                Map<String, String> error = new HashMap<String, String>();
                error.put("row", String.valueOf(rowIndex + 1));
                error.put("message", e.getMessage());
                errors.add(error);
            }
        }

        workbook.close();
        is.close();

        result.put("successCount", successCount);
        result.put("failCount", failCount);
        result.put("errors", errors);
        return result;
    }

    private List<PlcVariableEntity> getVariables(String deviceCode) {
        LambdaQueryWrapper<PlcVariableEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcVariableEntity::getDeviceCode, deviceCode);
        List<PlcVariableEntity> list = variableMapper.selectList(wrapper);
        return list != null ? list : new ArrayList<PlcVariableEntity>();
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 11);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    private String nvl(String s) {
        return s == null ? "" : s;
    }

    private String getCellString(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) return null;
        cell.setCellType(CellType.STRING);
        String value = cell.getStringCellValue();
        return (value == null || value.trim().isEmpty()) ? null : value.trim();
    }

    private Integer getCellInt(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) return null;
        if (cell.getCellType() == CellType.NUMERIC) {
            return (int) cell.getNumericCellValue();
        }
        try {
            return Integer.parseInt(cell.getStringCellValue().trim());
        } catch (Exception e) {
            return null;
        }
    }
}
