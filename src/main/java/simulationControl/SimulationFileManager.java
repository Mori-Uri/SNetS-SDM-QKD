package simulationControl;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import simulationControl.parsers.*;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.zip.GZIPOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Scanner;
import java.util.regex.Pattern;

/**
 * Represents the SimulationFileManager component.
 */
public class SimulationFileManager {

    /**
     * Reads the simulation.
     * @param path the path.
     * @param name the name.
     * @return the result of the operation.
     */
    private static final String JSON_EXTENSION = ".json";

    private static final String[] CONFIG_FILE_NAMES = {
            "network",
            "simulation",
            "physicalLayer",
            "others",
            "traffic",
            qkd.physical.QKDPhysicalLayerConfig.FILE_NAME
    };

    /**
     * Reads the simulation. Configuration files can use the historical name
     * without an extension (for example {@code network}) or the JSON name
     * (for example {@code network.json}). When both forms exist, the
     * {@code .json} file has priority.
     *
     * @param path the path.
     * @param name the name.
     * @return the result of the operation.
     */
    public SimulationRequest readSimulation(String path, String name) throws FileNotFoundException {
        SimulationRequest sr = new SimulationRequest();
        sr.setName(name);
        sr.setPath(path);

        String separator = System.getProperty("file.separator");
        String filesPath = path + separator + name;

        File folder = new File(filesPath);
        File[] listOfFiles = folder.listFiles();
        if (listOfFiles == null) {
            throw new FileNotFoundException("Simulation directory not found or cannot be read: " + filesPath);
        }

        Gson gson = new GsonBuilder().create();

        File networkFile = resolveConfigFileForRead(folder, "network");
        if (networkFile != null) {
            sr.setNetworkConfig(gson.fromJson(readFile(networkFile), NetworkConfig.class));
        }

        File simulationFile = resolveConfigFileForRead(folder, "simulation");
        if (simulationFile != null) {
            sr.setSimulationConfig(gson.fromJson(readFile(simulationFile), SimulationConfig.class));
        }

        File physicalLayerFile = resolveConfigFileForRead(folder, "physicalLayer");
        if (physicalLayerFile != null) {
            sr.setPhysicalLayerConfig(gson.fromJson(readFile(physicalLayerFile), PhysicalLayerConfig.class));
        }

        File othersFile = resolveConfigFileForRead(folder, "others");
        if (othersFile != null) {
            sr.setOthersConfig(gson.fromJson(readFile(othersFile), OthersConfig.class));
        }

        File trafficFile = resolveConfigFileForRead(folder, "traffic");
        if (trafficFile != null) {
            sr.setTrafficConfig(gson.fromJson(readFile(trafficFile), TrafficConfig.class));
        }

        qkd.physical.QKDPhysicalLayerConfig qkdPhysicalLayer = null;
        File qkdPhysicalLayerFile = resolveConfigFileForRead(
                folder, qkd.physical.QKDPhysicalLayerConfig.FILE_NAME);
        if (qkdPhysicalLayerFile != null) {
            qkdPhysicalLayer = gson.fromJson(readFile(qkdPhysicalLayerFile),
                    qkd.physical.QKDPhysicalLayerConfig.class);
        }

        // Result files keep their original handling. Configuration files are
        // skipped here so network.json, traffic.json, etc. are not interpreted
        // as result files.
        for (int i = 0; i < listOfFiles.length; i++) {
            if (!listOfFiles[i].isFile() || isConfigFileName(listOfFiles[i].getName())) {
                continue;
            }

            String metric = listOfFiles[i].getName();
            String s[] = metric.split("_");
            metric = s[s.length - 1];

            switch (metric) {
                case SimulationRequest.Result.FILE_BITRATE_BLOCKING_PROBABILITY:
                    sr.getResult().bitRateBlockingProbability = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_BLOCKING_PROBABILITY:
                    sr.getResult().blockingProbability = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_CONSUMED_ENERGY:
                    sr.getResult().consumedEnergy = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_EXTERNAL_FRAGMENTATION:
                    sr.getResult().externalFragmentation = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_GROOMING_STATISTICS:
                    sr.getResult().groomingStatistics = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_MODULATION_UTILIZATION:
                    sr.getResult().modulationUtilization = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_RELATIVE_FRAGMENTATION:
                    sr.getResult().relativeFragmentation = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_SPECTRUM_STATISTICS:
                    sr.getResult().spectrumStatistics = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_SPECTRUM_UTILIZATION:
                    sr.getResult().spectrumUtilization = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_TRANSMITTERS_RECEIVERS_REGENERATORS_UTILIZATION:
                    sr.getResult().transmittersReceiversRegeneratorsUtilization = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_DATASET_INFORMATION:
                    sr.getResult().dataSetInformation = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_PHYSICAL_LAYER_STATISTICS:
                    sr.getResult().physicalLayerStatistics = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_QKD_STATISTICS:
                    sr.getResult().qkdStatistics = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_QKD_METRICS:
                    sr.getResult().qkdMetrics = readFile(listOfFiles[i], true);
                    break;
                case SimulationRequest.Result.FILE_BLOCKING_DETAILS:
                    sr.getResult().blockingDetails = readFile(listOfFiles[i], true);
                    break;
            }
        }

        if (qkdPhysicalLayer != null && sr.getPhysicalLayerConfig() != null) {
            sr.getPhysicalLayerConfig().setQkdPhysicalLayer(qkdPhysicalLayer);
            if (sr.getPhysicalLayerConfig().hasLegacyQkdBlocks()) {
                System.out.println("Note: " + qkd.physical.QKDPhysicalLayerConfig.FILE_NAME
                        + " found; the qkdPhysical/qkdReceiver blocks of physicalLayer are ignored.");
            }
        }

        return sr;
    }

    /**
     * Resolves a configuration file for reading. The explicit JSON form is the
     * preferred representation; the legacy extensionless name remains fully
     * supported for backwards compatibility.
     */
    private File resolveConfigFileForRead(File folder, String baseName) {
        File jsonFile = new File(folder, baseName + JSON_EXTENSION);
        File legacyFile = new File(folder, baseName);

        if (jsonFile.isFile()) {
            if (legacyFile.isFile()) {
                System.out.println("Warning: both '" + baseName + "' and '"
                        + baseName + JSON_EXTENSION + "' exist in " + folder.getPath()
                        + ". Using the .json file.");
            }
            return jsonFile;
        }

        return legacyFile.isFile() ? legacyFile : null;
    }

    /** Returns true when the supplied file is one of the known config files. */
    private boolean isConfigFileName(String fileName) {
        String baseName = removeJsonExtension(fileName);
        for (String configName : CONFIG_FILE_NAMES) {
            if (configName.equals(baseName)) {
                return true;
            }
        }
        return false;
    }

    /** Removes only the optional .json suffix (case-insensitive). */
    private String removeJsonExtension(String fileName) {
        if (fileName != null && fileName.toLowerCase().endsWith(JSON_EXTENSION)) {
            return fileName.substring(0, fileName.length() - JSON_EXTENSION.length());
        }
        return fileName;
    }

    /**
     * Writes the simulation.
     * @param path the path.
     * @param sr the sr.
     */
    public void writeSimulation(String path, SimulationRequest sr) throws IOException {
        // Create a folder with the name and add it to the path
        path = path + System.getProperty("file.separator") + sr.getName();
        Path p = Paths.get(path);
        if (!Files.exists(p)) {
            Files.createDirectories(p);
        }

        saveConfig(path,sr);
        saveResult(path,sr);
    }

    /**
     * Reads the file.
     * @param f the f.
     * @param carriageReturn the carriageReturn.
     * @return the result of the operation.
     */
    private String readFile(File f, boolean carriageReturn) throws FileNotFoundException {
        Scanner scanner = new Scanner(f);
        StringBuilder res = new StringBuilder();

        while (scanner.hasNextLine()) {
            res.append(scanner.nextLine());
            if (carriageReturn) {
            	res.append("\n");
            }
        }
        scanner.close();

        return res.toString();
    }

    /**
     * Reads the file.
     * @param f the f.
     * @return the result of the operation.
     */
    private String readFile(File f) throws FileNotFoundException {
        return readFile(f, false);
    }

    /**
     * Saves the config.
     * @param path the path.
     * @param sr the sr.
     */
    private void saveConfig(String path, SimulationRequest sr) throws IOException {
        Gson gson = new GsonBuilder().create();
        saveConfig(path, "network", gson.toJson(sr.getNetworkConfig()));
        saveConfig(path, "simulation", gson.toJson(sr.getSimulationConfig()));
        saveConfig(path, "physicalLayer", gson.toJson(sr.getPhysicalLayerConfig()));
        saveConfig(path, "others", gson.toJson(sr.getOthersConfig()));
        saveConfig(path, "traffic", gson.toJson(sr.getTrafficConfig()));
        if (sr.getPhysicalLayerConfig() != null && sr.getPhysicalLayerConfig().getQkdPhysicalLayer() != null) {
            saveConfig(path, qkd.physical.QKDPhysicalLayerConfig.FILE_NAME,
                    new GsonBuilder().setPrettyPrinting().create().toJson(sr.getPhysicalLayerConfig().getQkdPhysicalLayer()));
        }
    }

    /**
     * Saves the result.
     * @param path the path.
     * @param sr the sr.
     */
    private void saveResult(String path, SimulationRequest sr) throws IOException {
        gzipResults = sr.getSimulationConfig().isResultsGzip(); // Parte 80
        if(sr.getSimulationConfig().getActiveMetrics().BlockingProbability){
            saveResult(path, SimulationRequest.Result.FILE_BLOCKING_PROBABILITY,sr.getResult().blockingProbability);
        }
        if(sr.getSimulationConfig().getActiveMetrics().BitRateBlockingProbability){
            saveResult(path, SimulationRequest.Result.FILE_BITRATE_BLOCKING_PROBABILITY,sr.getResult().bitRateBlockingProbability);
        }
        if(sr.getSimulationConfig().getActiveMetrics().ExternalFragmentation){
            saveResult(path, SimulationRequest.Result.FILE_EXTERNAL_FRAGMENTATION,sr.getResult().externalFragmentation);
        }
        if(sr.getSimulationConfig().getActiveMetrics().RelativeFragmentation){
            saveResult(path, SimulationRequest.Result.FILE_RELATIVE_FRAGMENTATION,sr.getResult().relativeFragmentation);
        }
        if(sr.getSimulationConfig().getActiveMetrics().SpectrumUtilization){
            saveResult(path, SimulationRequest.Result.FILE_SPECTRUM_UTILIZATION,sr.getResult().spectrumUtilization);
        }
        if(sr.getSimulationConfig().getActiveMetrics().SpectrumSizeStatistics){
            saveResult(path, SimulationRequest.Result.FILE_SPECTRUM_STATISTICS,sr.getResult().spectrumStatistics);
        }
        if(sr.getSimulationConfig().getActiveMetrics().ModulationUtilization){
            saveResult(path, SimulationRequest.Result.FILE_MODULATION_UTILIZATION,sr.getResult().modulationUtilization);
        }
        if(sr.getSimulationConfig().getActiveMetrics().ConsumedEnergy){
            saveResult(path, SimulationRequest.Result.FILE_CONSUMED_ENERGY,sr.getResult().consumedEnergy);
        }
        if(sr.getSimulationConfig().getActiveMetrics().GroomingStatistics){
            saveResult(path, SimulationRequest.Result.FILE_GROOMING_STATISTICS,sr.getResult().groomingStatistics);
        }
        if(sr.getSimulationConfig().getActiveMetrics().TransmittersReceiversRegeneratorsUtilization){
            saveResult(path, SimulationRequest.Result.FILE_TRANSMITTERS_RECEIVERS_REGENERATORS_UTILIZATION,sr.getResult().transmittersReceiversRegeneratorsUtilization);
        }
        if(sr.getSimulationConfig().getActiveMetrics().DataSetInformation){
            saveResult(path, SimulationRequest.Result.FILE_DATASET_INFORMATION,sr.getResult().dataSetInformation);
        }
        if(sr.getSimulationConfig().getActiveMetrics().PhysicalLayerStatistics){
            saveResult(path, SimulationRequest.Result.FILE_PHYSICAL_LAYER_STATISTICS,sr.getResult().physicalLayerStatistics);
        }
        if(sr.getResult().algorithmCost != null && sr.getSimulationConfig().getActiveMetrics().AlgorithmCost){ // Parte 45
            saveResult(path, SimulationRequest.Result.FILE_ALGORITHM_COST,sr.getResult().algorithmCost);
        }
        if(sr.getResult().qkdStatistics != null){
            saveResult(path, SimulationRequest.Result.FILE_QKD_STATISTICS,sr.getResult().qkdStatistics);
        }
        if(sr.getResult().qkdMetrics != null && sr.getSimulationConfig().getActiveMetrics().QKDMetrics){
            saveResult(path, SimulationRequest.Result.FILE_QKD_METRICS,sr.getResult().qkdMetrics);
        }
        if(sr.getResult().blockingDetails != null && sr.getSimulationConfig().getActiveMetrics().BlockingProbability){
            saveResult(path, SimulationRequest.Result.FILE_BLOCKING_DETAILS,sr.getResult().blockingDetails);
        }
        if(sr.getResult().slotUtilization != null && sr.getSimulationConfig().getActiveMetrics().SpectrumUtilization
                && sr.getSimulationConfig().getActiveMetrics().SlotUtilization){
            saveResult(path, SimulationRequest.Result.FILE_SLOT_UTILIZATION,sr.getResult().slotUtilization);
        }
        if(sr.getResult().slotBlocking != null && sr.getSimulationConfig().getActiveMetrics().BlockingProbability
                && sr.getSimulationConfig().getActiveMetrics().SlotBlocking){
            saveResult(path, SimulationRequest.Result.FILE_SLOT_BLOCKING,sr.getResult().slotBlocking);
        }
        // Parte 39: channel that failed in the blocked QKD-protected requests
        if(sr.getResult().qkdChannelBlocking != null && sr.getSimulationConfig().getActiveMetrics().BlockingProbability){
            saveResult(path, SimulationRequest.Result.FILE_QKD_CHANNEL_BLOCKING,sr.getResult().qkdChannelBlocking);
        }
        if(sr.getResult().qkdChannelSlotBlocking != null && sr.getSimulationConfig().getActiveMetrics().BlockingProbability
                && sr.getSimulationConfig().getActiveMetrics().SlotBlocking){
            saveResult(path, SimulationRequest.Result.FILE_QKD_CHANNEL_SLOT_BLOCKING,sr.getResult().qkdChannelSlotBlocking);
        }
    }

    /**
     * Saves the file.
     * @param path the path.
     * @param value the value.
     */
    private void saveFile(String path, String value) throws IOException {
        if(value==null) return;
        if (CsvSpool.isSpooled(value)) { // Parte 73: large CSV already written to a temporary file
            CsvSpool.moveTo(value, new File(path));
            return;
        }

        FileWriter fw;

        fw = new FileWriter(new File(path));
        fw.write(value);
        fw.close();
    }

    /**
     * Saves the result.
     * @param path the path.
     * @param metric the metric.
     * @param resultCsv the resultCsv.
     */
    private void saveResult(String path, String metric, String resultCsv) throws IOException {
        String separador = System.getProperty("file.separator");
        String aux[] = path.split(Pattern.quote(separador));
        String nomePasta = aux[aux.length - 1];
        String p = path + separador + nomePasta +"_"+ metric;
        if (resultCsv == null) return;
        if (gzipResults) {
            saveGzip(p + ".gz", resultCsv);
            new File(p).delete(); // Parte 80: the plain .csv of an earlier run of the case would be stale
        } else {
            saveFile(p, resultCsv);
            new File(p + ".gz").delete(); // Parte 80: the .csv.gz of an earlier run of the case would be stale
        }
    }

    /** Parte 80: result CSVs written as .csv.gz (simulation.resultsGzip = true) or plain .csv (default). */
    private boolean gzipResults;

    /**
     * Parte 80: writes a result CSV gzip-compressed. The bytes inside are the ones the plain .csv would have (the
     * spooled CSVs of Parte 73 are copied as they are; the others in the default charset, as FileWriter did).
     */
    private void saveGzip(String path, String value) throws IOException {
        File target = new File(path);
        File tmp = new File(path + ".tmp");
        try (OutputStream out = new GZIPOutputStream(new java.io.BufferedOutputStream(
                new java.io.FileOutputStream(tmp), 1 << 16), 1 << 16)) {
            if (CsvSpool.isSpooled(value)) {
                File src = CsvSpool.fileOf(value);
                try (InputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(src), 1 << 16)) {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                src.delete();
            } else {
                Writer w = new OutputStreamWriter(out, java.nio.charset.Charset.defaultCharset());
                w.write(value);
                w.flush();
            }
        }
        Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Saves the config.
     * @param path the path.
     * @param config the config.
     * @param value the value.
     */
    private void saveConfig(String path, String config, String value) throws IOException {
        File target = resolveConfigFileForWrite(new File(path), config);
        saveFile(target.getPath(), value);
    }

    /**
     * Keeps the filename style of an existing case. If both variants exist, the
     * .json file is updated because it is also the read priority. New files use
     * the explicit .json extension.
     */
    private File resolveConfigFileForWrite(File folder, String baseName) {
        File jsonFile = new File(folder, baseName + JSON_EXTENSION);
        if (jsonFile.isFile()) {
            return jsonFile;
        }

        File legacyFile = new File(folder, baseName);
        if (legacyFile.isFile()) {
            return legacyFile;
        }

        return jsonFile;
    }

}
