package simulationControl;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Parte 73: large CSVs (SlotUtilization, SlotBlocking, QKDChannelSlotBlocking) are written piece by piece to a
 * temporary file instead of being built as one String. With 15 load points x 10 replications on a 30-node network
 * the String of SlotBlocking passed 180 MB and the copies of the StringBuilder ran out of the 2 GB heap (Java on a
 * machine with 8 GB of RAM). The result field keeps a marker with the path of the temporary file, and
 * SimulationFileManager moves the file to the case folder.
 */
public final class CsvSpool {

    private static final String MARKER = "\u0000snets-spool:";

    /** Receives the writer and writes the CSV; returns false when there is nothing to write. */
    public interface Source {
        boolean write(Writer w) throws IOException;
    }

    private CsvSpool() {
    }

    /** Runs the source into a temporary file; returns the marker, or null when there was nothing to write. */
    public static String spool(String name, Source source) {
        File tmp = null;
        try {
            tmp = File.createTempFile("snets-" + name + "-", ".csv");
            tmp.deleteOnExit();
            boolean any;
            try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 1 << 16)) {
                any = source.write(w);
            }
            if (!any) {
                tmp.delete();
                return null;
            }
            return MARKER + tmp.getAbsolutePath();
        } catch (IOException | RuntimeException e) {
            System.out.println("[snets] nao foi possivel gravar " + name + ": " + e);
            if (tmp != null) tmp.delete();
            return null;
        }
    }

    public static boolean isSpooled(String value) {
        return value != null && value.startsWith(MARKER);
    }

    /** Parte 80: the temporary file of a marker (for SimulationFileManager to compress it). */
    public static File fileOf(String value) {
        return new File(value.substring(MARKER.length()));
    }

    /** Moves the temporary file of a marker to {@code target} (copy and delete when the move is not possible). */
    public static void moveTo(String value, File target) throws IOException {
        File src = new File(value.substring(MARKER.length()));
        try {
            Files.move(src.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.copy(src.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            src.delete();
        }
    }
}
