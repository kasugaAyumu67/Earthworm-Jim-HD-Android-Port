package com.ewj.hd;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Installs the game from a ZIP that holds your own copy of Earthworm Jim HD (XBLA)
 * extracted: default.xex and data*.dat at the root, or inside one top-level folder.
 *
 * The ZIP is extracted into a staging folder, checked, and only then moved into place.
 * If anything fails, the previous installation is kept. No Android dependencies, so it
 * is tested on the host (android/host-tests).
 */
public final class GameImporter {

    /** default.xex of the supported build (XBLA 1.0.0.11). See README.md. */
    public static final String XEX_SHA1 = "62D9D28A3BCE42843607C26AB4B200E91CB31203";
    public static final long XEX_SIZE = 26726400L;

    public interface Progress {
        /** rawBytes: bytes read from the ZIP so far. totalBytes: ZIP size, or -1 if unknown. */
        void onProgress(long rawBytes, long totalBytes, String entryName);
    }

    public static final class ImportException extends IOException {
        public ImportException(String message) {
            super(message);
        }
    }

    private GameImporter() {}

    /** True when the game folder already has the supported default.xex and data files. */
    public static boolean isInstalled(File gameDir) {
        File xex = new File(gameDir, "default.xex");
        return xex.isFile() && xex.length() == XEX_SIZE && hasData(gameDir);
    }

    public static void importZip(InputStream zip, long zipSize, File gameDir, Progress progress)
            throws IOException {
        importZip(zip, zipSize, gameDir, progress, XEX_SIZE, XEX_SHA1);
    }

    /** Same as above with the expected default.xex values (the tests use other values). */
    static void importZip(InputStream zip, long zipSize, File gameDir, Progress progress,
                          long xexSize, String xexSha1) throws IOException {
        File parent = gameDir.getAbsoluteFile().getParentFile();
        String name = gameDir.getName();
        File staging = new File(parent, name + ".import");
        File old = new File(parent, name + ".old");

        deleteRecursively(staging);
        mkdirs(staging);
        try {
            extract(zip, zipSize, staging, progress);
            File root = findRoot(staging);
            validate(root, xexSize, xexSha1);

            deleteRecursively(old);
            boolean hadOld = gameDir.exists();
            if (hadOld && !gameDir.renameTo(old)) {
                throw new ImportException("No se pudo apartar la instalación anterior");
            }
            if (!root.renameTo(gameDir)) {
                if (hadOld) old.renameTo(gameDir);  // put the previous install back
                throw new ImportException("No se pudo instalar el juego");
            }
        } finally {
            deleteRecursively(staging);
        }
        deleteRecursively(old);
    }

    private static void extract(InputStream zip, long zipSize, File dest, Progress progress)
            throws IOException {
        CountingInputStream counter = new CountingInputStream(zip);
        byte[] buf = new byte[1 << 16];
        boolean any = false;
        try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(counter))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                any = true;
                String name = e.getName();
                if (isJunk(name)) continue;  // macOS metadata: __MACOSX/ and ._ files
                File out = resolve(dest, name);
                if (e.isDirectory()) {
                    mkdirs(out);
                    continue;
                }
                mkdirs(out.getParentFile());
                try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out))) {
                    int n;
                    while ((n = zin.read(buf)) != -1) {
                        os.write(buf, 0, n);
                        if (progress != null) progress.onProgress(counter.count, zipSize, name);
                    }
                }
            }
        } catch (java.util.zip.ZipException e) {
            throw new ImportException("El archivo no es un ZIP válido");
        }
        if (!any) throw new ImportException("El ZIP está vacío");
    }

    private static boolean isJunk(String name) {
        String n = name.replace('\\', '/');
        if (n.startsWith("__MACOSX/")) return true;
        String last = n.substring(n.lastIndexOf('/') + 1);
        return last.startsWith("._");
    }

    /** Resolves an entry name inside [base] and refuses paths that leave it ("zip slip"). */
    static File resolve(File base, String entryName) throws IOException {
        String n = entryName.replace('\\', '/');
        if (n.startsWith("/") || n.matches("^[A-Za-z]:.*")) {
            throw new ImportException("Ruta no permitida en el ZIP: " + entryName);
        }
        File f = new File(base, n);
        String canonicalBase = base.getCanonicalPath();
        String canonical = f.getCanonicalPath();
        if (!canonical.equals(canonicalBase) && !canonical.startsWith(canonicalBase + File.separator)) {
            throw new ImportException("Ruta no permitida en el ZIP: " + entryName);
        }
        return f;
    }

    /** The folder that holds default.xex: the staging folder, or its single subfolder. */
    private static File findRoot(File staging) throws ImportException {
        if (new File(staging, "default.xex").isFile()) return staging;
        File[] kids = staging.listFiles();
        if (kids != null) {
            for (File kid : kids) {
                if (kid.isDirectory() && new File(kid, "default.xex").isFile()) return kid;
            }
        }
        throw new ImportException(
                "El ZIP no contiene default.xex. Si tienes el paquete LIVE de Xbox, "
                        + "extráelo primero con el script de PC (ver docs/ANDROID.md).");
    }

    private static void validate(File root, long xexSize, String xexSha1) throws IOException {
        File xex = new File(root, "default.xex");
        if (xex.length() != xexSize) {
            throw new ImportException("default.xex tiene " + xex.length() + " bytes; "
                    + "solo se admite Earthworm Jim HD (XBLA) versión 1.0.0.11.");
        }
        String sha = sha1(xex);
        if (!xexSha1.equalsIgnoreCase(sha)) {
            throw new ImportException("default.xex no coincide con la versión 1.0.0.11 "
                    + "(SHA-1 " + sha + ").");
        }
        if (!hasData(root)) {
            throw new ImportException("Faltan los archivos data*.dat junto a default.xex.");
        }
    }

    private static boolean hasData(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return false;
        for (File f : files) {
            String n = f.getName();
            if (f.isFile() && n.startsWith("data") && n.endsWith(".dat")) return true;
        }
        return false;
    }

    static String sha1(File f) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02X", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static void mkdirs(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new ImportException("No se pudo crear la carpeta " + dir.getName());
        }
    }

    static void deleteRecursively(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File kid : kids) deleteRecursively(kid);
        }
        f.delete();
    }

    /** Counts the raw bytes read from the ZIP, for the progress bar. */
    private static final class CountingInputStream extends FilterInputStream {
        long count;

        CountingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int b = super.read();
            if (b != -1) count++;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0) count += n;
            return n;
        }

        @Override
        public long skip(long n) throws IOException {
            long s = super.skip(n);
            if (s > 0) count += s;
            return s;
        }
    }
}
