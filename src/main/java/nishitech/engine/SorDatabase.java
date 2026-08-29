package nishitech.engine;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SorDatabase {

    private static final String DB_URL = "jdbc:sqlite:E:/sor_database.db";

    public record SorItem(String code, String chapter, String description, String unit, double rate) {}

    @PostConstruct
    public void init() {
        createTableIfNotExists();

        // Auto-import if database is empty
        if (getItemCount() == 0) {
            File sorPdf = new File("E:/bijlipen/sor.pdf");
            if (sorPdf.exists()) {
                System.out.println("Importing entire Bihar BCD SOR from: " + sorPdf.getAbsolutePath());
                importPdfToDatabase(sorPdf.getAbsolutePath());
            } else {
                System.out.println("Note: Place your official SOR PDF at E:/bijlipen/sor.pdf to load all 649 pages.");
                insertFallbackSeedData();
            }
        }
    }

    private void createTableIfNotExists() {
        String sql = """
            CREATE TABLE IF NOT EXISTS sor_master (
                code TEXT PRIMARY KEY,
                chapter TEXT,
                description TEXT,
                unit TEXT,
                rate REAL
            );
            CREATE INDEX IF NOT EXISTS idx_sor_desc ON sor_master(description);
        """;
        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public int getItemCount() {
        String sql = "SELECT COUNT(*) FROM sor_master";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    /**
     * Extracts all item codes, descriptions, units, and rates from the 649-page PDF
     */
    public void importPdfToDatabase(String pdfPath) {
        String insertSql = "INSERT OR REPLACE INTO sor_master(code, chapter, description, unit, rate) VALUES(?, ?, ?, ?, ?)";

        // Pattern matching standard BCD SOR rows: e.g. "13.82.4 Painting old wood work... sqm 54.10"
        Pattern pattern = Pattern.compile("^(\\d+(?:\\.\\d+)+)\\s+(.*?)\\s+(sqm|cum|kg|metre|quintal|nos|tonne|each|kWp)\\s+([\\d\\,]+(?:\\.\\d{2})?)", Pattern.CASE_INSENSITIVE);

        try (PDDocument document = PDDocument.load(new File(pdfPath));
             Connection conn = DriverManager.getConnection(DB_URL)) {

            conn.setAutoCommit(false);
            PDFTextStripper stripper = new PDFTextStripper();

            try (PreparedStatement pstmt = conn.prepareStatement(insertSql)) {
                int totalPages = document.getNumberOfPages();
                System.out.printf("Parsing %d pages of Bihar BCD SOR PDF...\n", totalPages);

                for (int page = 1; page <= totalPages; page++) {
                    stripper.setStartPage(page);
                    stripper.setEndPage(page);
                    String pageText = stripper.getText(document);

                    String[] lines = pageText.split("\\r?\\n");
                    for (String line : lines) {
                        Matcher matcher = pattern.matcher(line.trim());
                        if (matcher.find()) {
                            String code = matcher.group(1).trim();
                            String desc = matcher.group(2).trim();
                            String unit = matcher.group(3).trim();
                            double rate = Double.parseDouble(matcher.group(4).replace(",", ""));

                            pstmt.setString(1, code);
                            pstmt.setString(2, "Bihar BCD SOR");
                            pstmt.setString(3, desc);
                            pstmt.setString(4, unit);
                            pstmt.setDouble(5, rate);
                            pstmt.addBatch();
                        }
                    }
                    if (page % 50 == 0) {
                        pstmt.executeBatch();
                        conn.commit();
                        System.out.printf("Processed page %d / %d\n", page, totalPages);
                    }
                }
                pstmt.executeBatch();
                conn.commit();
            }
            System.out.println("Finished importing all BCD SOR codes into SQLite database on E: drive.");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Exact lookup by SOR code
     */
    public SorItem getItem(String code) {
        String sql = "SELECT code, chapter, description, unit, rate FROM sor_master WHERE code = ? LIMIT 1";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, code.trim());
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return new SorItem(
                        rs.getString("code"),
                        rs.getString("chapter"),
                        rs.getString("description"),
                        rs.getString("unit"),
                        rs.getDouble("rate")
                );
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    /**
     * Live search by prefix or keyword (e.g. typing "13." or "paint" or "brick")
     */
    public List<SorItem> searchItems(String keyword) {
        List<SorItem> results = new ArrayList<>();
        String sql = "SELECT code, chapter, description, unit, rate FROM sor_master WHERE code LIKE ? OR description LIKE ? LIMIT 20";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            String q = "%" + keyword.trim() + "%";
            pstmt.setString(1, keyword.trim() + "%");
            pstmt.setString(2, q);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                results.add(new SorItem(
                        rs.getString("code"),
                        rs.getString("chapter"),
                        rs.getString("description"),
                        rs.getString("unit"),
                        rs.getDouble("rate")
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return results;
    }

    private void insertFallbackSeedData() {
        String sql = "INSERT OR IGNORE INTO sor_master VALUES(?, ?, ?, ?, ?)";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            Object[][] seed = {
                    {"13.82", "13 - Finishing", "Painting with ready mixed paint of approved brand and manufacture in all shades", "sqm", 54.10},
                    {"13.82.4", "13 - Finishing", "Painting old wood work (one or more coats) with ready mixed paint", "sqm", 54.10},
                    {"13.80", "13 - Finishing", "Applying one coat of water thinnable cement primer of approved brand", "sqm", 38.50},
                    {"21.1.1", "21 - Aluminium Work", "Providing and fixing aluminium work for doors, windows, ventilators and partitions", "kg", 385.00},
                    {"21.1.1.1", "21 - Aluminium Work", "Anodised aluminium transparent or dyed to required shade (IS: 1868 AC 15)", "kg", 410.00},
                    {"02.01", "02 - Earth Work", "Earth work in excavation by mechanical/manual means over areas in all kinds of soil", "cum", 155.00},
                    {"04.01", "04 - Concrete Work", "PCC 1:2:4 (1 cement : 2 coarse sand : 4 graded stone aggregate)", "cum", 5450.00},
                    {"05.01", "05 - RCC Work", "RCC work in beams, suspended floors, roofs 1:1.5:3 grade", "cum", 6850.00},
                    {"06.01", "06 - Brick Work", "Brick work with common burnt clay bricks class designation 7.5 in CM 1:6", "cum", 4650.00},
                    {"10.01", "10 - Steel Work", "Thermo-Mechanically Treated (TMT) bars Fe-500D steel reinforcement", "kg", 72.50},
                    {"11.01", "11 - Flooring", "Cement concrete flooring 1:2:4 with neat cement finish", "sqm", 345.00},
                    {"12.01", "12 - Roofing", "Providing and fixing 0.50 mm thick prepainted galvanized steel sheet roofing complete", "sqm", 620.00},
                    {"24.01", "24 - Solar / Energy", "Rooftop Solar PV on-grid system with monocrystalline panels & inverter", "kWp", 52000.00}
            };
            for (Object[] row : seed) {
                pstmt.setString(1, (String) row[0]);
                pstmt.setString(2, (String) row[1]);
                pstmt.setString(3, (String) row[2]);
                pstmt.setString(4, (String) row[3]);
                pstmt.setDouble(5, (Double) row[4]);
                pstmt.addBatch();
            }
            pstmt.executeBatch();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}