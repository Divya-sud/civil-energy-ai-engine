package nishitech.controller;

import nishitech.ai.OllamaService;
import nishitech.dto.EstimationRequest;
import nishitech.dto.EstimationResponse;
import nishitech.engine.CivilEngine;
import nishitech.engine.EnergyEngine;
import nishitech.engine.SorDatabase;
import nishitech.engine.SorDatabase.SorItem;
import nishitech.model.CivilBOQ;
import nishitech.model.EnergyBOQ;
import nishitech.model.ProjectInput;
import nishitech.parser.DocxParser;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
public class EstimationController {

    private final OllamaService aiService;
    private final SorDatabase sorDatabase;

    public EstimationController(OllamaService aiService, SorDatabase sorDatabase) {
        this.aiService = aiService;
        this.sorDatabase = sorDatabase;
    }

    // --- AI & 3D Estimation Endpoints ---

    @PostMapping("/api/estimation/calculate")
    public ResponseEntity<EstimationResponse> calculateManual(@RequestBody EstimationRequest request) {
        ProjectInput input = new ProjectInput(
                request.lengthFeet(),
                request.breadthFeet(),
                request.floors() <= 0 ? 1 : request.floors(),
                request.projectNotes() == null ? "Standard" : request.projectNotes()
        );
        return ResponseEntity.ok(processEstimation(input));
    }

    @PostMapping("/api/estimation/upload-docx")
    public ResponseEntity<EstimationResponse> uploadDocx(@RequestParam("file") MultipartFile file) throws Exception {
        String docxContent = DocxParser.extractText(file.getInputStream());
        ProjectInput input = aiService.extractParametersFromDocxText(docxContent);
        return ResponseEntity.ok(processEstimation(input));
    }

    private EstimationResponse processEstimation(ProjectInput input) {
        CivilBOQ civilBOQ = CivilEngine.calculate(input.lengthFeet(), input.breadthFeet(), input.floors());
        EnergyBOQ energyBOQ = EnergyEngine.calculate(input.lengthFeet(), input.breadthFeet());
        String aiReport = aiService.generateTechnicalReport(input, civilBOQ, energyBOQ);

        // Generate 4 distinct architectural render styles
        Map<String, String> styles = new HashMap<>();
        styles.put("modern", createImageUrl(input, "modern corporate glass facade with rooftop solar arrays, architectural photography, hyper-detailed"));
        styles.put("residential", createImageUrl(input, "sustainable modern residential villa, lush greenery, terrace photovoltaic system, daylight architectural render"));
        styles.put("industrial", createImageUrl(input, "industrial warehouse and energy hub, metal portal frame, high-capacity rooftop solar panels"));
        styles.put("brutalist", createImageUrl(input, "geometric brutalist concrete structure with integrated solar canopies, high aesthetic CAD render"));

        return new EstimationResponse(input, civilBOQ, energyBOQ, aiReport, styles);
    }

    private String createImageUrl(ProjectInput input, String styleDescription) {
        String prompt = String.format(
                "3D CAD architectural model visualization, %d floors, footprint %.0fft x %.0fft, %s, %s, Unreal Engine 5 render, isometric perspective, 8k",
                input.floors(), input.lengthFeet(), input.breadthFeet(), styleDescription, input.projectNotes()
        );
        String encoded = URLEncoder.encode(prompt, StandardCharsets.UTF_8);
        return "https://image.pollinations.ai/prompt/" + encoded + "?width=1024&height=600&nologo=true&seed=" + (int)(Math.random() * 1000);
    }

    // --- Bihar BCD SOR Endpoints ---

    // Live search as user types SOR code or description
    @GetMapping("/api/sor/search")
    public ResponseEntity<List<SorItem>> searchSor(@RequestParam("q") String query) {
        return ResponseEntity.ok(sorDatabase.searchItems(query));
    }

    // Lookup exact SOR code
    @GetMapping("/api/sor/lookup/{code}")
    public ResponseEntity<SorItem> lookupSor(@PathVariable String code) {
        SorItem item = sorDatabase.getItem(code);
        if (item != null) {
            return ResponseEntity.ok(item);
        }
        return ResponseEntity.notFound().build();
    }

    public record MeasurementRow(String slNo, String sorCode, String particular, Double nos, Double l, Double b, Double h, String unit, Double rate) {}

    @PostMapping("/api/sor/export-excel")
    public ResponseEntity<byte[]> exportExcel(@RequestBody List<MeasurementRow> rows) throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("estimate");

            String[] headers = {"Sl. No.", "SOR", "Particulars", "Nos.", "Length", "Breadth", "Height", "Qty", "Unit", "Rate (₹)", "Amount (₹)"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
            }

            int rowIdx = 1;
            for (MeasurementRow r : rows) {
                Row row = sheet.createRow(rowIdx);
                row.createCell(0).setCellValue(r.slNo() != null ? r.slNo() : "");
                row.createCell(1).setCellValue(r.sorCode() != null ? r.sorCode() : "");
                row.createCell(2).setCellValue(r.particular() != null ? r.particular() : "");
                if (r.nos() != null) row.createCell(3).setCellValue(r.nos());
                if (r.l() != null) row.createCell(4).setCellValue(r.l());
                if (r.b() != null) row.createCell(5).setCellValue(r.b());
                if (r.h() != null) row.createCell(6).setCellValue(r.h());

                int rNum = rowIdx + 1;
                Cell qtyCell = row.createCell(7);
                qtyCell.setCellFormula(String.format("IF(D%d=\"\",1,D%d)*IF(E%d=\"\",1,E%d)*IF(F%d=\"\",1,F%d)*IF(G%d=\"\",1,G%d)", rNum, rNum, rNum, rNum, rNum, rNum, rNum, rNum));

                row.createCell(8).setCellValue(r.unit() != null ? r.unit() : "");
                if (r.rate() != null) row.createCell(9).setCellValue(r.rate());

                Cell amtCell = row.createCell(10);
                amtCell.setCellFormula(String.format("H%d*J%d", rNum, rNum));

                rowIdx++;
            }

            wb.write(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Bihar_BCD_SOR_Estimate.xlsx")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(out.toByteArray());
        }
    }
}