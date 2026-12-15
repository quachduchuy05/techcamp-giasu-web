package techcamp.giasu.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Tạo tệp Excel tối giản. Mọi ô là chữ hoặc số thuần nên nội dung người dùng không thể thành công thức. */
public final class Xlsx {
    private static final String NS = "http://schemas.openxmlformats.org/";

    private Xlsx() {}

    public static byte[] write(Map<String, List<List<Object>>> sheets) {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            var names = new ArrayList<>(sheets.keySet());
            var types = new StringBuilder();
            var book = new StringBuilder();
            var rels = new StringBuilder();
            for (int i = 1; i <= names.size(); i++) {
                types.append("<Override PartName='/xl/worksheets/sheet" + i + ".xml' ContentType='application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml'/>");
                book.append("<sheet name='" + escape(names.get(i - 1)) + "' sheetId='" + i + "' r:id='rId" + i + "'/>");
                rels.append("<Relationship Id='rId" + i + "' Type='" + NS + "officeDocument/2006/relationships/worksheet' Target='worksheets/sheet" + i + ".xml'/>");
                var data = new StringBuilder();
                for (List<Object> row : sheets.get(names.get(i - 1))) {
                    data.append("<row>");
                    for (Object cell : row)
                        if (cell instanceof Number n) data.append("<c><v>" + n + "</v></c>");
                        else data.append("<c t='inlineStr'><is><t xml:space='preserve'>" + escape(cell == null ? "" : cell.toString()) + "</t></is></c>");
                    data.append("</row>");
                }
                put(zip, "xl/worksheets/sheet" + i + ".xml", "<worksheet xmlns='" + NS + "spreadsheetml/2006/main'><sheetData>" + data + "</sheetData></worksheet>");
            }
            put(zip, "[Content_Types].xml", "<Types xmlns='" + NS + "package/2006/content-types'>"
                    + "<Default Extension='rels' ContentType='application/vnd.openxmlformats-package.relationships+xml'/><Default Extension='xml' ContentType='application/xml'/>"
                    + "<Override PartName='/xl/workbook.xml' ContentType='application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml'/>" + types + "</Types>");
            put(zip, "_rels/.rels", "<Relationships xmlns='" + NS + "package/2006/relationships'>"
                    + "<Relationship Id='rId1' Type='" + NS + "officeDocument/2006/relationships/officeDocument' Target='xl/workbook.xml'/></Relationships>");
            put(zip, "xl/workbook.xml", "<workbook xmlns='" + NS + "spreadsheetml/2006/main' xmlns:r='" + NS + "officeDocument/2006/relationships'><sheets>" + book + "</sheets></workbook>");
            put(zip, "xl/_rels/workbook.xml.rels", "<Relationships xmlns='" + NS + "package/2006/relationships'>" + rels + "</Relationships>");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(("<?xml version='1.0' encoding='UTF-8'?>" + xml).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String escape(String s) {
        var clean = new StringBuilder();
        // bỏ ký tự điều khiển mà XML không chấp nhận
        s.codePoints().filter(c -> c == 9 || c == 10 || c == 13 || (c >= 32 && !(c >= 0xD800 && c <= 0xDFFF) && c != 0xFFFE && c != 0xFFFF))
                .forEach(clean::appendCodePoint);
        return clean.toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&apos;");
    }
}
