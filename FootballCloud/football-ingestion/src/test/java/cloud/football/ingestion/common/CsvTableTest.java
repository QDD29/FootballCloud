package cloud.football.ingestion.common;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class CsvTableTest {
    @Test public void keepsQuotedCommaNewlineAndEmptyValueWithLogicalRows() throws Exception {
        String csv="\uFEFFid,name,note,score\r\n1,\"A, B\",\"line 1\nline 2\",\r\n2,\"a\"\"b\",plain,0\r\n";
        List<CsvTable.Row> rows=new ArrayList<CsvTable.Row>();
        assertEquals(2,CsvTable.read(new StringReader(csv),rows::add));
        assertEquals(2,rows.get(0).number);
        assertEquals("A, B",rows.get(0).get("name"));
        assertEquals("line 1\nline 2",rows.get(0).get("note"));
        assertEquals("",rows.get(0).get("score"));
        assertEquals("a\"b",rows.get(1).get("name"));
        assertEquals("0",rows.get(1).get("score"));
    }
    @Test(expected=java.io.IOException.class) public void rejectsRaggedRows() throws Exception {
        CsvTable.read(new StringReader("a,b\n1\n"),r->{});
    }
}
