package launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * File-system access to the simulator's "simulations" folder.
 * Every path coming from the browser is relative to that folder and is
 * checked so that nothing outside it can be read or written.
 */
final class Workspace {

    /** Files that make up a SNetS simulation case. */
    static final List<String> CASE_FILES = Collections.unmodifiableList(Arrays.asList(
            "network", "physicalLayer", "simulation", "traffic", "others", "qkdPhysicalLayer"));
    static final String ROUTES_FILE = "kRoutesByPar.txt";
    private static final String JSON_EXTENSION = ".json";

    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9_.\\-+=()\\[\\] ]{1,120}");

    private final Settings settings;

    Workspace(Settings settings) {
        this.settings = settings;
    }

    File simulationsDir() {
        return settings.simulationsDir();
    }

    /** Prefix of the paths inside the verification folder (Part 27). */
    static final String VERIF = "@verificacao";

    File verificationDir() {
        return settings.verificationDir();
    }

    static boolean isVerification(String rel) {
        return rel != null && (rel.equals(VERIF) || rel.startsWith(VERIF + "/") || rel.startsWith(VERIF + "\\"));
    }

    /**
     * Resolves a "/"-separated path relative to the simulations folder, refusing escapes. Paths that
     * start with "@verificacao" are relative to the verification folder instead.
     */
    File resolve(String rel) throws IOException {
        File base = simulationsDir().getCanonicalFile();
        if (isVerification(rel)) {
            base = verificationDir().getCanonicalFile();
            rel = rel.length() > VERIF.length() ? rel.substring(VERIF.length() + 1) : "";
        }
        if (rel == null || rel.trim().isEmpty() || rel.equals("/") || rel.equals(".")) {
            return base;
        }
        String cleaned = rel.replace('\\', '/');
        File f = new File(base, cleaned.replace('/', File.separatorChar)).getCanonicalFile();
        String b = base.getPath();
        if (!f.getPath().equals(b) && !f.getPath().startsWith(b + File.separator)) {
            throw new IllegalArgumentException("Caminho fora da pasta simulations: " + rel);
        }
        return f;
    }

    static void checkName(String name) {
        if (name == null || !SAFE_NAME.matcher(name).matches() || name.startsWith(".")
                || name.contains("..")) {
            throw new IllegalArgumentException("Nome inválido: '" + name
                    + "'. Use letras, números, espaço e _ - . + = ( ) [ ]");
        }
    }

    /** Returns the preferred existing representation of a logical config file. */
    private static File existingConfigFile(File dir, String logicalName) {
        File json = new File(dir, logicalName + JSON_EXTENSION);
        if (json.isFile()) return json;
        File legacy = new File(dir, logicalName);
        return legacy.isFile() ? legacy : null;
    }

    /** Existing representation when available; otherwise the new .json standard. */
    private static File configFileForWrite(File dir, String logicalName) {
        File existing = existingConfigFile(dir, logicalName);
        return existing != null ? existing : new File(dir, logicalName + JSON_EXTENSION);
    }

    /** True for network/network.json, traffic/traffic.json, etc. */
    private static boolean isCaseConfigName(String fileName) {
        String base = fileName;
        if (base != null && base.toLowerCase().endsWith(JSON_EXTENSION)) {
            base = base.substring(0, base.length() - JSON_EXTENSION.length());
        }
        return CASE_FILES.contains(base);
    }

    static boolean isCase(File dir) {
        return existingConfigFile(dir, "simulation") != null && existingConfigFile(dir, "network") != null;
    }

    // ------------------------------------------------------------------ tree

    Map<String, Object> tree() throws IOException {
        File base = simulationsDir();
        Map<String, Object> root = node(base, "", 0);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("root", root);
        out.put("simulationsDir", base.getAbsolutePath());
        out.put("exists", base.isDirectory());
        File v = verificationDir();
        out.put("verificationDir", v.getAbsolutePath());
        out.put("verificationExists", v.isDirectory());
        if (v.isDirectory()) {
            Map<String, Object> vr = node(v, VERIF, 0);
            vr.put("name", v.getName());
            out.put("verification", vr);
        }
        return out;
    }

    private Map<String, Object> node(File dir, String rel, int depth) {
        Map<String, Object> n = new LinkedHashMap<String, Object>();
        n.put("name", rel.isEmpty() ? dir.getName() : dir.getName());
        n.put("path", rel);
        boolean isCase = isCase(dir);
        n.put("isCase", isCase);
        if (isCase) {
            int csv = 0;
            long last = 0;
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && isResultCsvName(f.getName())) { // Parte 80: .csv or .csv.gz
                        csv++;
                        last = Math.max(last, f.lastModified());
                    }
                }
            }
            n.put("csvCount", csv);
            n.put("lastResult", last);
            // Parte 69: records of the visualizer (visualizador/*.json), for the page "Visualizador"
            int traces = 0;
            long traceLast = 0;
            File[] tr = new File(dir, "visualizador").listFiles();
            if (tr != null) {
                for (File f : tr) {
                    if (f.isFile() && isTraceName(f.getName())) {
                        traces++;
                        traceLast = Math.max(traceLast, f.lastModified());
                    }
                }
            }
            n.put("traceCount", traces);
            n.put("traceLast", traceLast);
            // Parte 52: progress saved by the simulator (savestate/progresso.json), parsed in the browser
            File progress = new File(new File(dir, "savestate"), "progresso.json");
            if (progress.isFile()) {
                try {
                    n.put("savedProgress", readText(progress));
                } catch (IOException e) {
                    n.put("savedProgress", null);
                }
                Map<String, Object> mt = new LinkedHashMap<String, Object>();
                if (files != null) {
                    for (File f : files) {
                        String nm = f.getName().toLowerCase();
                        if (f.isFile() && !nm.endsWith(".csv") && !nm.endsWith(".csv.gz") && !nm.endsWith(".txt")) {
                            mt.put(f.getName(), f.lastModified());
                        }
                    }
                }
                n.put("savedInputs", mt);
            }
            File simulationConfig = existingConfigFile(dir, "simulation");
            n.put("modified", simulationConfig != null ? simulationConfig.lastModified() : 0L);
        }
        List<Object> children = new ArrayList<Object>();
        if (depth < 7) {
            File[] list = dir.listFiles();
            if (list != null) {
                Arrays.sort(list, new Comparator<File>() {
                    @Override
                    public int compare(File a, File b) {
                        return a.getName().compareToIgnoreCase(b.getName());
                    }
                });
                for (File f : list) {
                    // 1.18.2: the copies of the batch editor are not shown in the list of cases
                    if (f.isDirectory() && !f.getName().startsWith(".")
                            && !(depth == 0 && BATCH_BACKUP_DIR.equals(f.getName()))) {
                        String childRel = rel.isEmpty() ? f.getName() : rel + "/" + f.getName();
                        Map<String, Object> c = node(f, childRel, depth + 1);
                        // keep folders that are cases or contain cases somewhere below
                        if (Boolean.TRUE.equals(c.get("isCase")) || Boolean.TRUE.equals(c.get("hasCases"))
                                || depth == 0) {
                            children.add(c);
                        }
                    }
                }
            }
        }
        n.put("children", children);
        boolean hasCases = false;
        for (Object o : children) {
            @SuppressWarnings("unchecked")
            Map<String, Object> c = (Map<String, Object>) o;
            if (Boolean.TRUE.equals(c.get("isCase")) || Boolean.TRUE.equals(c.get("hasCases"))) {
                hasCases = true;
            }
        }
        n.put("hasCases", hasCases);
        return n;
    }

    /** Parte 52: deletes the progress saved by the simulator (folder savestate of the case). */
    int discardSaved(String rel) throws IOException {
        File dir = new File(resolve(rel), "savestate");
        int n = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && f.delete()) {
                    n++;
                }
            }
        }
        if (dir.isDirectory() && !dir.delete()) {
            throw new IOException("Não foi possível apagar " + dir.getAbsolutePath() + " (arquivo em uso?)");
        }
        return n;
    }

    /** Parte 52: asks a running simulation of this case to save its state and stop (file savestate/STOP). */
    void requestStop(String rel) throws IOException {
        File dir = new File(resolve(rel), "savestate");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Não foi possível criar " + dir.getAbsolutePath());
        }
        java.nio.file.Files.write(new File(dir, "STOP").toPath(), "stop\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ case content

    Map<String, Object> readCase(String rel) throws IOException {
        File dir = resolve(rel);
        if (!dir.isDirectory()) {
            throw new IllegalArgumentException("Caso não encontrado: " + rel);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("path", rel);
        out.put("name", dir.getName());
        out.put("absolutePath", dir.getAbsolutePath());
        Map<String, Object> files = new LinkedHashMap<String, Object>();
        Map<String, Object> mtimes = new LinkedHashMap<String, Object>();
        for (String name : CASE_FILES) {
            File f = existingConfigFile(dir, name);
            files.put(name, f != null ? readText(f) : null);
            mtimes.put(name, f != null ? f.lastModified() : 0L);
        }
        out.put("files", files);
        out.put("mtimes", mtimes);
        File routes = new File(dir, ROUTES_FILE);
        out.put("hasRoutesFile", routes.isFile());
        out.put("routesFileSize", routes.isFile() ? routes.length() : 0L);

        List<Object> csv = new ArrayList<Object>();
        List<Object> other = new ArrayList<Object>();
        // Parte 80: a result saved as <case>_<Metric>.csv.gz is listed as <case>_<Metric>.csv (the pages ask for that
        // name and readCsv opens the compressed file); when both exist, the newer one is listed.
        Map<String, Map<String, Object>> csvByName = new LinkedHashMap<String, Map<String, Object>>();
        File[] list = dir.listFiles();
        if (list != null) {
            Arrays.sort(list);
            for (File f : list) {
                if (!f.isFile()) {
                    continue;
                }
                Map<String, Object> info = new LinkedHashMap<String, Object>();
                info.put("name", f.getName());
                info.put("size", f.length());
                info.put("mtime", f.lastModified());
                if (isResultCsvName(f.getName())) {
                    String shown = csvShownName(f.getName());
                    info.put("name", shown);
                    if (f.getName().toLowerCase().endsWith(".gz")) info.put("gz", Boolean.TRUE);
                    Map<String, Object> prev = csvByName.get(shown.toLowerCase());
                    if (prev == null || ((Long) prev.get("mtime")).longValue() < f.lastModified()) {
                        csvByName.put(shown.toLowerCase(), info);
                    }
                } else if (!isCaseConfigName(f.getName()) && !ROUTES_FILE.equals(f.getName())) {
                    other.add(info);
                }
            }
        }
        csv.addAll(csvByName.values());
        out.put("csv", csv);
        out.put("otherFiles", other);
        return out;
    }

    void writeCaseFile(String rel, String name, String content, long expectedMtime) throws IOException {
        writeCaseFile(rel, name, content, expectedMtime, null);
    }

    /**
     * 1.18.2: folder of the copies kept by the batch editor, one sub-folder per batch:
     * simulations/backup_lote/&lt;batch&gt;/&lt;case path&gt;/&lt;file&gt;.bak (the .bak name keeps the copies out of the
     * list of cases).
     */
    static final String BATCH_BACKUP_DIR = "backup_lote";

    private File batchBackupFile(String batch, String rel, String fileName) throws IOException {
        if (batch == null || !batch.matches("[0-9A-Za-z_-]{1,40}")) {
            throw new IllegalArgumentException("Identificador de lote inválido: " + batch);
        }
        String caseDir = rel.replace('\\', '/').replace("@", "_");
        File dir = new File(new File(new File(simulationsDir(), BATCH_BACKUP_DIR), batch),
                caseDir.replace('/', File.separatorChar));
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Não foi possível criar a pasta de cópias " + dir);
        }
        return new File(dir, fileName + ".bak");
    }

    /** Same as {@link #writeCaseFile(String, String, String, long)}; with a batch id, copies the old file first. */
    void writeCaseFile(String rel, String name, String content, long expectedMtime, String batch) throws IOException {
        if (!CASE_FILES.contains(name)) {
            throw new IllegalArgumentException("Arquivo não editável pelo launcher: " + name);
        }
        File dir = resolve(rel);
        if (!dir.isDirectory()) {
            throw new IllegalArgumentException("Caso não encontrado: " + rel);
        }
        File target = configFileForWrite(dir, name);
        if (expectedMtime > 0 && target.isFile() && target.lastModified() != expectedMtime) {
            throw new IllegalStateException("O arquivo '" + name + "' foi alterado fora do launcher desde que "
                    + "foi aberto. Recarregue o caso antes de salvar para não sobrescrever essa alteração.");
        }
        if (batch != null && target.isFile()) {
            Files.copy(target.toPath(), batchBackupFile(batch, rel, target.getName()).toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        }
        writeAtomically(target, content);
    }

    void deleteRoutesFile(String rel) throws IOException {
        deleteRoutesFile(rel, null);
    }

    /** With a batch id (1.18.2), the routes file is moved to the batch copies instead of deleted. */
    void deleteRoutesFile(String rel, String batch) throws IOException {
        File f = new File(resolve(rel), ROUTES_FILE);
        if (!f.isFile()) {
            return;
        }
        if (batch != null) {
            Files.move(f.toPath(), batchBackupFile(batch, rel, ROUTES_FILE).toPath(), StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        if (!f.delete()) {
            throw new IOException("Não foi possível apagar " + f);
        }
    }

    String readCsv(String rel, String name) throws IOException {
        if (name == null || !name.toLowerCase().endsWith(".csv") || name.contains("/") || name.contains("\\")) {
            throw new IllegalArgumentException("Arquivo CSV inválido: " + name);
        }
        File f = newerResult(new File(resolve(rel), name));
        if (f == null) {
            throw new IllegalArgumentException("CSV não encontrado: " + name);
        }
        return readResultText(f);
    }

    /** Parte 80: result CSVs are &lt;case&gt;_&lt;Metric&gt;.csv or, since simulator Parte 80, .csv.gz. */
    static boolean isResultCsvName(String name) {
        String n = name == null ? "" : name.toLowerCase();
        return n.endsWith(".csv") || n.endsWith(".csv.gz");
    }

    /** Parte 80: the name a result file is shown with (x.csv.gz shows as x.csv). */
    static String csvShownName(String name) {
        return name.toLowerCase().endsWith(".csv.gz") ? name.substring(0, name.length() - 3) : name;
    }

    /** Parte 80: for x.csv, the newer of x.csv and x.csv.gz that exists, or null. */
    static File newerResult(File csv) {
        File gz = new File(csv.getPath() + ".gz");
        boolean a = csv.isFile(), b = gz.isFile();
        if (a && b) return gz.lastModified() >= csv.lastModified() ? gz : csv;
        return a ? csv : (b ? gz : null);
    }

    /** Parte 80: reads a result as text, decompressing it when it is a .gz. */
    static String readResultText(File f) throws IOException {
        if (!f.getName().toLowerCase().endsWith(".gz")) return readText(f);
        try (InputStream in = new java.util.zip.GZIPInputStream(Files.newInputStream(f.toPath()), 1 << 16)) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            String s = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            if (s.startsWith("\uFEFF")) {
                s = s.substring(1);
            }
            return s;
        }
    }

    /** Reads a text result file (csv/txt/json/md) anywhere under the simulations folder. */
    String readTextFile(String rel) throws IOException {
        String lower = rel == null ? "" : rel.toLowerCase();
        if (!(lower.endsWith(".csv") || lower.endsWith(".txt") || lower.endsWith(".json") || lower.endsWith(".md"))) {
            throw new IllegalArgumentException("Apenas arquivos .csv, .txt, .json ou .md podem ser lidos: " + rel);
        }
        File f = resolve(rel);
        if (lower.endsWith(".csv")) {
            File r = newerResult(f); // Parte 80: the result may be saved as .csv.gz
            if (r != null) f = r;
        }
        if (!f.isFile()) {
            throw new IllegalArgumentException("Arquivo não encontrado: " + rel);
        }
        if (f.length() > 16L * 1024 * 1024) {
            throw new IllegalArgumentException("Arquivo grande demais para a interface: " + rel);
        }
        String text = readResultText(f);
        if (text.length() > 64L * 1024 * 1024) {
            throw new IllegalArgumentException("Arquivo grande demais para a interface: " + rel);
        }
        return text;
    }

    /**
     * Parte 68: a record of the visualizer (a .json file in a "visualizador" folder of a case). It is sent as it is,
     * without the 16 MB limit of readTextFile: a record with internal attempts easily passes it.
     */
    /** Parte 71 (1.25.0): records are .json or, since simulator Parte 71, .json.gz. */
    static boolean isTraceName(String name) {
        String n = name == null ? "" : name.toLowerCase();
        return n.endsWith(".json") || n.endsWith(".json.gz");
    }

    File traceFile(String rel) throws IOException {
        if (rel == null || !isTraceName(rel)) {
            throw new IllegalArgumentException("Registro do visualizador inválido: " + rel);
        }
        File f = resolve(rel);
        if (!f.isFile() || f.getParentFile() == null || !"visualizador".equals(f.getParentFile().getName())) {
            throw new IllegalArgumentException("Registro do visualizador não encontrado: " + rel);
        }
        return f;
    }

    /** Lists the files of a folder under simulations (non-recursive). */
    List<Object> listFiles(String rel) throws IOException {
        File dir = resolve(rel);
        List<Object> out = new ArrayList<Object>();
        File[] list = dir.listFiles();
        if (list == null) {
            return out;
        }
        Arrays.sort(list);
        for (File f : list) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("name", f.getName());
            m.put("dir", f.isDirectory());
            m.put("size", f.isFile() ? f.length() : 0L);
            m.put("mtime", f.lastModified());
            out.add(m);
        }
        return out;
    }

    /** Creates a new case folder by copying the configuration (not the results) of another case. */
    String createCase(String parentRel, String name, String fromRel, boolean copyRoutes) throws IOException {
        checkName(name);
        File parent = resolve(parentRel);
        if (!parent.isDirectory()) {
            throw new IllegalArgumentException("Pasta de destino não existe: " + parentRel);
        }
        File dir = new File(parent, name);
        if (dir.exists()) {
            throw new IllegalArgumentException("Já existe uma pasta com esse nome: " + name);
        }
        if (!dir.mkdirs()) {
            throw new IOException("Não foi possível criar " + dir);
        }
        if (fromRel != null && !fromRel.isEmpty()) {
            File src = resolve(fromRel);
            if (!isCase(src)) {
                throw new IllegalArgumentException("Caso de origem inválido: " + fromRel);
            }
            for (String f : CASE_FILES) {
                File s = existingConfigFile(src, f);
                if (s != null) {
                    // Preserve the source case filename style (.json or legacy).
                    Files.copy(s.toPath(), new File(dir, s.getName()).toPath(), StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
            File routes = new File(src, ROUTES_FILE);
            if (copyRoutes && routes.isFile()) {
                Files.copy(routes.toPath(), new File(dir, ROUTES_FILE).toPath());
            }
        } else {
            for (String f : CASE_FILES) {
                InputStream in = Workspace.class.getResourceAsStream("/templates/" + f);
                if (in == null) {
                    continue;
                }
                try {
                    Files.copy(in, new File(dir, f + JSON_EXTENSION).toPath());
                } finally {
                    in.close();
                }
            }
        }
        String parentPath = parentRel == null ? "" : parentRel.replace('\\', '/');
        while (parentPath.endsWith("/")) {
            parentPath = parentPath.substring(0, parentPath.length() - 1);
        }
        return parentPath.isEmpty() ? name : parentPath + "/" + name;
    }

    String createFolder(String parentRel, String name) throws IOException {
        checkName(name);
        File parent = resolve(parentRel);
        File dir = new File(parent, name);
        if (dir.exists()) {
            throw new IllegalArgumentException("Já existe uma pasta com esse nome: " + name);
        }
        if (!dir.mkdirs()) {
            throw new IOException("Não foi possível criar " + dir);
        }
        String parentPath = parentRel == null ? "" : parentRel;
        return parentPath.isEmpty() ? name : parentPath + "/" + name;
    }

    /** Writes a .bat file into the simulations folder (next to the jars, like the existing scripts). */
    String writeScript(String name, String content) throws IOException {
        checkName(name);
        boolean bat = name.toLowerCase().endsWith(".bat");
        boolean sh = name.toLowerCase().endsWith(".sh");
        if (!bat && !sh) {
            throw new IllegalArgumentException("O script deve ter extensão .bat ou .sh");
        }
        File target = new File(simulationsDir(), name);
        String lf = content.replace("\r\n", "\n");
        // Windows cmd expects CRLF line endings; shells expect LF
        writeAtomically(target, bat ? lf.replace("\n", "\r\n") : lf);
        if (sh) {
            target.setExecutable(true, false);
        }
        return target.getAbsolutePath();
    }

    boolean scriptExists(String name) {
        return new File(simulationsDir(), name).exists();
    }

    List<Object> listJars() {
        List<Object> out = new ArrayList<Object>();
        addJars(simulationsDir(), "simulations", out);
        addJars(new File(settings.projectRoot(), "target"), "target", out);
        return out;
    }

    private static void addJars(File dir, String label, List<Object> out) {
        File[] list = dir.listFiles();
        if (list == null) {
            return;
        }
        Arrays.sort(list);
        for (File f : list) {
            if (f.isFile() && f.getName().toLowerCase().endsWith(".jar")) {
                Map<String, Object> j = new LinkedHashMap<String, Object>();
                j.put("name", f.getName());
                j.put("location", label);
                j.put("path", f.getAbsolutePath());
                j.put("size", f.length());
                j.put("mtime", f.lastModified());
                out.add(j);
            }
        }
    }

    // ------------------------------------------------------------------ io helpers

    static String readText(File f) throws IOException {
        byte[] bytes = Files.readAllBytes(f.toPath());
        String s = new String(bytes, StandardCharsets.UTF_8);
        if (s.startsWith("﻿")) {
            s = s.substring(1);
        }
        return s;
    }

    static void writeAtomically(File target, String content) throws IOException {
        File tmp = new File(target.getParentFile(), "." + target.getName() + ".launcher-tmp");
        OutputStream out = new FileOutputStream(tmp);
        try {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        } finally {
            out.close();
        }
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
