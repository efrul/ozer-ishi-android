package il.ozer.assistant.voice;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** ייבוא מודל ההכתבה מ-zip (לגרסה הקלה): רק ארבעת הקבצים, רק לתוך התיקייה, ובדיקה שהם שלמים. */
public class ModelFilesTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String ENC = Zipformer.ENCODER, DEC = Zipformer.DECODER, JOIN = Zipformer.JOINER, TOK = ModelFiles.TOKENS;

    /** zip מזוגות של שם וגודל; התוכן נקבע לפי שם הקובץ (בלי התיקיות), כדי שאפשר יהיה להשוות. */
    private static byte[] zip(Object... nameAndSize) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bo)) {
            for (int i = 0; i < nameAndSize.length; i += 2) {
                String name = (String) nameAndSize[i];
                z.putNextEntry(new ZipEntry(name));
                if (!name.endsWith("/")) z.write(content(ModelFiles.base(name), (Integer) nameAndSize[i + 1]));
                z.closeEntry();
            }
        }
        return bo.toByteArray();
    }

    private static byte[] content(String name, int size) {
        byte[] b = new byte[size];
        new Random(name.hashCode()).nextBytes(b);   // לא נדחס - כמו המשקלים של מודל
        return b;
    }

    private static byte[] model(String folder) throws IOException {
        return zip(folder + ENC, 1_200_000, folder + DEC, 150_000, folder + JOIN, 120_000, folder + TOK, 2_000);
    }

    private static String extract(byte[] zip, File dir) throws IOException {
        return ModelFiles.extract(new ByteArrayInputStream(zip), dir);
    }

    @Test
    public void extractsTheFourFilesFromAnyFolder() throws IOException {
        byte[] z = zip("ozer13-asr-model/", 0,
                "ozer13-asr-model/" + ENC, 1_200_000, "ozer13-asr-model/" + DEC, 150_000,
                "ozer13-asr-model/" + JOIN, 120_000, "ozer13-asr-model/" + TOK, 2_000,
                "ozer13-asr-model/MODEL-LICENSE.txt", 300, "__MACOSX/ozer13-asr-model/._" + ENC, 200);
        File dir = new File(tmp.getRoot(), "asr");
        assertNull(extract(z, dir));
        assertTrue(ModelFiles.complete(dir));
        String[] names = dir.list();
        Arrays.sort(names);
        String[] want = {ENC, DEC, JOIN, TOK};
        Arrays.sort(want);
        assertArrayEquals("רק ארבעת הקבצים נכתבים", want, names);
        assertArrayEquals(content(ENC, 1_200_000), Files.readAllBytes(new File(dir, ENC).toPath()));
        assertArrayEquals(content(TOK, 2_000), Files.readAllBytes(new File(dir, TOK).toPath()));
    }

    @Test
    public void pathsInsideTheZipNeverLeaveTheFolder() throws IOException {
        byte[] z = zip("../../evil/" + ENC, 1_200_000, "/abs/" + DEC, 150_000, "..\\..\\" + JOIN, 120_000, "a/../../" + TOK, 2_000);
        File dir = new File(tmp.getRoot(), "x/y/asr");
        assertNull(extract(z, dir));
        assertTrue(ModelFiles.complete(dir));
        assertArrayEquals(new String[]{"x"}, tmp.getRoot().list());
        assertArrayEquals(new String[]{"y"}, new File(tmp.getRoot(), "x").list());
        assertArrayEquals(new String[]{"asr"}, new File(tmp.getRoot(), "x/y").list());
    }

    @Test
    public void missingFileIsNamed() throws IOException {
        File dir = tmp.newFolder();
        String err = extract(zip(ENC, 1_200_000, DEC, 150_000, TOK, 2_000), dir);
        assertNotNull(err);
        assertTrue(err, err.contains(JOIN));
        assertFalse(ModelFiles.complete(dir));
    }

    @Test
    public void tooSmallFileIsRejected() throws IOException {
        String err = extract(zip(ENC, 500_000, DEC, 150_000, JOIN, 120_000, TOK, 2_000), tmp.newFolder());
        assertNotNull(err);
        assertTrue(err, err.contains(ENC) && err.contains("קטן מדי"));
    }

    @Test
    public void duplicateIsRejected() throws IOException {
        String err = extract(zip("a/" + ENC, 1_200_000, "b/" + ENC, 1_200_000, DEC, 150_000, JOIN, 120_000, TOK, 2_000), tmp.newFolder());
        assertNotNull(err);
        assertTrue(err, err.contains("פעמיים"));
    }

    @Test
    public void notAZip() throws IOException {
        assertEquals("זה לא קובץ zip", extract("{\"tools\": []}".getBytes("UTF-8"), tmp.newFolder()));
    }

    @Test
    public void truncatedZipNeverSucceeds() throws IOException {
        byte[] good = model("m/");
        File dir = tmp.newFolder();
        String err;
        try {
            err = extract(Arrays.copyOf(good, good.length / 2), dir);
        } catch (IOException e) {
            err = e.toString();
        }
        assertNotNull(err);
        assertFalse(ModelFiles.complete(dir));
    }

    @Test
    public void completeAndDelete() throws IOException {
        File dir = new File(tmp.getRoot(), "asr");
        assertFalse("תיקייה שלא קיימת", ModelFiles.complete(dir));
        assertNull(extract(model(""), dir));
        assertTrue(ModelFiles.complete(dir));
        assertTrue(new File(dir, DEC).delete());
        assertFalse("חסר קובץ", ModelFiles.complete(dir));
        ModelFiles.delete(dir);
        assertFalse(dir.exists());
        ModelFiles.delete(dir);   // שוב - בלי שגיאה
    }
}
