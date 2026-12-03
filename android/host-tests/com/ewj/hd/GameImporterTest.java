package com.ewj.hd;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Host tests for GameImporter. Run: see android/host-tests/run.sh */
public final class GameImporterTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        File tmp = Files.createTempDirectory("ewj-import-test").toFile();
        try {
            testRootLayout(tmp);
            testSingleFolderLayout(tmp);
            testReplacesOldInstall(tmp);
            testWrongXexKeepsOldInstall(tmp);
            testMissingXex(tmp);
            testMissingData(tmp);
            testZipSlipRejected(tmp);
            testMacOsJunkIgnored(tmp);
            testNotAZip(tmp);
            testIsInstalled(tmp);
        } finally {
            GameImporter.deleteRecursively(tmp);
        }
        System.out.println("\n" + passed + " ok, " + failed + " fallidos");
        if (failed > 0) System.exit(1);
    }

    // ---- tests -----------------------------------------------------------

    static void testRootLayout(File tmp) throws Exception {
        byte[] xex = bytes(1234, 1);
        File game = new File(tmp, "root/game");
        byte[] zip = zip(entry("default.xex", xex), entry("data0.dat", bytes(50, 2)),
                entry("data/sounds/a.xwb", bytes(10, 3)));
        int[] calls = {0};
        GameImporter.importZip(new ByteArrayInputStream(zip), zip.length, game,
                (r, t, n) -> calls[0]++, xex.length, sha1(xex));
        check("layout en la raíz: default.xex", new File(game, "default.xex").isFile());
        check("layout en la raíz: data0.dat", new File(game, "data0.dat").isFile());
        check("layout en la raíz: subcarpeta data/", new File(game, "data/sounds/a.xwb").isFile());
        check("layout en la raíz: hay progreso", calls[0] > 0);
        check("staging limpio", !new File(tmp, "root/game.import").exists());
        check("no quedó .old", !new File(tmp, "root/game.old").exists());
    }

    static void testSingleFolderLayout(File tmp) throws Exception {
        byte[] xex = bytes(777, 4);
        File game = new File(tmp, "folder/game");
        byte[] zip = zip(entry("Earthworm Jim HD/default.xex", xex),
                entry("Earthworm Jim HD/data1.dat", bytes(20, 5)));
        GameImporter.importZip(new ByteArrayInputStream(zip), zip.length, game, null, xex.length, sha1(xex));
        check("carpeta única: default.xex dentro de game", new File(game, "default.xex").isFile());
        check("carpeta única: data1.dat dentro de game", new File(game, "data1.dat").isFile());
    }

    static void testReplacesOldInstall(File tmp) throws Exception {
        File game = new File(tmp, "replace/game");
        game.mkdirs();
        Files.write(new File(game, "old.txt").toPath(), new byte[]{1});
        byte[] xex = bytes(100, 6);
        byte[] zip = zip(entry("default.xex", xex), entry("data0.dat", bytes(5, 7)));
        GameImporter.importZip(new ByteArrayInputStream(zip), zip.length, game, null, xex.length, sha1(xex));
        check("reemplazo: el archivo viejo desaparece", !new File(game, "old.txt").exists());
        check("reemplazo: el nuevo está", new File(game, "default.xex").isFile());
    }

    static void testWrongXexKeepsOldInstall(File tmp) throws Exception {
        File game = new File(tmp, "keep/game");
        game.mkdirs();
        Files.write(new File(game, "keep.txt").toPath(), new byte[]{9});
        byte[] zip = zip(entry("default.xex", bytes(100, 8)), entry("data0.dat", bytes(5, 9)));
        boolean threw = expectFailure(() -> GameImporter.importZip(new ByteArrayInputStream(zip), zip.length,
                game, null, 100, "0000000000000000000000000000000000000000"));
        check("SHA-1 incorrecto: error", threw);
        check("SHA-1 incorrecto: la instalación anterior se conserva", new File(game, "keep.txt").isFile());
        check("SHA-1 incorrecto: staging borrado", !new File(tmp, "keep/game.import").exists());
    }

    static void testMissingXex(File tmp) throws Exception {
        byte[] zip = zip(entry("data0.dat", bytes(5, 10)));
        File game = new File(tmp, "noxex/game");
        boolean threw = expectFailure(() -> GameImporter.importZip(new ByteArrayInputStream(zip), zip.length, game, null));
        check("sin default.xex: error", threw);
        check("sin default.xex: no crea la carpeta del juego", !game.exists());
    }

    static void testMissingData(File tmp) throws Exception {
        byte[] xex = bytes(100, 11);
        byte[] zip = zip(entry("default.xex", xex));
        File game = new File(tmp, "nodata/game");
        boolean threw = expectFailure(() -> GameImporter.importZip(new ByteArrayInputStream(zip), zip.length,
                game, null, xex.length, sha1(xex)));
        check("sin data*.dat: error", threw);
    }

    static void testZipSlipRejected(File tmp) throws Exception {
        byte[] zip = zip(entry("../escape.txt", bytes(3, 12)), entry("default.xex", bytes(100, 13)));
        File game = new File(tmp, "slip/game");
        boolean threw = expectFailure(() -> GameImporter.importZip(new ByteArrayInputStream(zip), zip.length,
                game, null, 100, "X"));
        check("zip slip: error", threw);
        check("zip slip: no escribe fuera", !new File(tmp, "slip/escape.txt").exists()
                && !new File(tmp, "escape.txt").exists());
    }

    static void testMacOsJunkIgnored(File tmp) throws Exception {
        byte[] xex = bytes(100, 14);
        byte[] zip = zip(entry("__MACOSX/Juego/._default.xex", bytes(4, 15)),
                entry("Juego/default.xex", xex), entry("Juego/._data0.dat", bytes(2, 16)),
                entry("Juego/data0.dat", bytes(5, 17)));
        File game = new File(tmp, "junk/game");
        GameImporter.importZip(new ByteArrayInputStream(zip), zip.length, game, null, xex.length, sha1(xex));
        check("basura de macOS: default.xex válido", new File(game, "default.xex").isFile());
        check("basura de macOS: no copia ._", !new File(game, "._data0.dat").exists());
        check("basura de macOS: data0.dat real", new File(game, "data0.dat").isFile());
    }

    static void testNotAZip(File tmp) throws Exception {
        byte[] junk = "esto no es un zip".getBytes(StandardCharsets.UTF_8);
        File game = new File(tmp, "notzip/game");
        boolean threw = expectFailure(() -> GameImporter.importZip(new ByteArrayInputStream(junk), junk.length, game, null));
        check("no es ZIP: error", threw);
    }

    static void testIsInstalled(File tmp) throws Exception {
        File game = new File(tmp, "installed");
        game.mkdirs();
        check("isInstalled: vacío es false", !GameImporter.isInstalled(game));
        new File(game, "default.xex").createNewFile();
        check("isInstalled: sin datos ni tamaño correcto es false", !GameImporter.isInstalled(game));
    }

    // ---- helpers ---------------------------------------------------------

    interface Action { void run() throws Exception; }

    /** Runs an action that should fail. Returns true if it threw an IOException. */
    static boolean expectFailure(Action a) throws Exception {
        try {
            a.run();
            return false;
        } catch (IOException e) {
            return true;
        }
    }

    static void check(String what, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok   " + what);
        } else {
            failed++;
            System.out.println("  FAIL " + what);
        }
    }

    static byte[] bytes(int n, int seed) {
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) b[i] = (byte) (i * 31 + seed);
        return b;
    }

    static String sha1(byte[] data) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-1").digest(data)) sb.append(String.format("%02X", b));
        return sb.toString();
    }

    static Object[] entry(String name, byte[] data) {
        return new Object[]{name, data};
    }

    static byte[] zip(Object[]... entries) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            for (Object[] e : entries) {
                zos.putNextEntry(new ZipEntry((String) e[0]));
                zos.write((byte[]) e[1]);
                zos.closeEntry();
            }
        }
        return bos.toByteArray();
    }
}
