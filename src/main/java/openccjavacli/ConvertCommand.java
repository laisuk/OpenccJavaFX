package openccjavacli;

import openccjava.*;
import org.example.openccjavafx.CjkEncodingDetector;
import picocli.CommandLine.*;
import picocli.CommandLine.Model.CommandSpec;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.logging.*;

@Command(
        name = "convert",
        description = "\033[1;34mConvert plain text using OpenccJava\033[0m",
        mixinStandardHelpOptions = true
)
public class ConvertCommand implements Callable<Integer> {
    @Spec
    private CommandSpec spec;

    @Option(names = {"-i", "--input"}, paramLabel = "<file>", description = "Input file")
    private File input;

    @Option(names = {"-o", "--output"}, paramLabel = "<file>", description = "Output file")
    private File output;

    @Option(
            names = {"-c", "--config"},
            paramLabel = "<conversion>",
            required = true,
            completionCandidates = CliUtils.ConfigCandidates.class,
            description = "Conversion configuration. Supported: ${COMPLETION-CANDIDATES}"
    )
    private String config;

    @Option(names = {"-p", "--punct"}, description = "Punctuation conversion (default: false)")
    private boolean punct;

    @Option(names = {"-n", "--norm-compat"}, description = "Normalize CJK Compatibility Ideographs before conversion.")
    private boolean normCompat;

    @Option(
            names = {"-E", "--norm-compat-extended"},
            description = "Normalize extended Unicode compatibility/allograph forms and CJK Compatibility Ideographs before conversion."
    )
    private boolean normCompatExtended;

    @Option(
            names = "--detofu",
            paramLabel = "<level>",
            description = "Apply tofu-safe fallback after conversion: all, ext-b, ext-c, ext-d, ext-e, ext-f, ext-g, ext-h, ext-i"
    )
    private String detofu;

    @Option(
            names = "--detofu-file",
            paramLabel = "<file>",
            description = "Load additional DeTofu fallback mappings from a UTF-8 text file. Custom mappings override built-in mappings (requires --detofu)"
    )
    private File detofuFile;

    @Option(
            names = {"-D", "--custom-dict"},
            paramLabel = "<slot:mode:path>",
            split = ",",
            completionCandidates = CliUtils.SlotCandidates.class,
            description = "Apply custom dictionary file. Format: slot:append|override:path. Can be repeated or comma-separated. Supported slots: ${COMPLETION-CANDIDATES}"
    )
    private List<String> customDictSpecs;

    @Option(names = {"--in-enc"}, paramLabel = "<encoding>", defaultValue = "auto",
            description = "Input encoding (default: auto for files, UTF-8 for piped stdin)")
    private String inEncoding;

    @Option(names = {"-q", "--quiet"}, description = "Suppress detection and completion messages")
    private boolean quiet;

    @Option(names = {"--out-enc"}, paramLabel = "<encoding>", defaultValue = "UTF-8", description = "Output encoding")
    private String outEncoding;

    @Option(
            names = "--con-enc",
            paramLabel = "<encoding>",
            description = "Console encoding for interactive mode. Ignored if not attached to a terminal. Common <encoding>: UTF-8, GBK, Big5",
            defaultValue = "UTF-8"
    )
    private String consoleEncoding;

    private static final Logger LOGGER = Logger.getLogger(ConvertCommand.class.getName());
    private static final String BLUE = "\033[1;34m";
    private static final String RESET = "\033[0m";

    @Override
    public Integer call() {
        config = normalizeConfig(config);

        if (!OpenCC.isSupportedConfig(config)) {
            printInvalidConfigError(config);
            return ExitCode.USAGE;
        }

        try {
            CliUtils.validateDeTofuOptions(detofu, detofuFile);
        } catch (IllegalArgumentException e) {
            System.err.println("❌ " + e.getMessage());
            return ExitCode.USAGE;
        }

        return handleTextConversion();
    }

    private int handleTextConversion() {
        try {
//            OpenCC opencc = new OpenCC(config);
            OpenCC opencc = CliUtils.createOpenCC(config, customDictSpecs);
            String inputText = readInputText();

            TextConverter textConverter = CliUtils.createTextConverter(
                    opencc,
                    punct,
                    normCompat,
                    normCompatExtended,
                    detofu,
                    detofuFile
            );

            String outputText = textConverter.convert(inputText);

            if (output != null) {
                Files.write(output.toPath(), outputText.getBytes(Charset.forName(outEncoding)));
            } else {
                Charset outputCharset = Charset.forName(normEnc(consoleEncoding));
                if (!quiet && System.console() != null) {
                    System.err.println("Output (Charset: " + outputCharset.name() + ")");
                }
                System.out.write(outputText.getBytes(outputCharset));
            }

            String inFrom = (input != null) ? input.getPath() : "<stdin>";
            String outTo = (output != null) ? output.getPath() : "stdout";
            if (!quiet && System.console() != null) {
                if (!outputText.endsWith("\n")) {
                    System.err.println();
                }
                System.err.println(BLUE + "Conversion completed (" + config + "): " + inFrom + " → " + outTo + RESET);
            }
            return ExitCode.OK;
        } catch (IllegalArgumentException e) {
            System.err.println("❌ " + e.getMessage());
            return ExitCode.SOFTWARE;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Error during text conversion", e);
            System.err.println("❌ Exception occurred: " + e.getMessage());
            return ExitCode.SOFTWARE;
        }
    }

    private void printInvalidConfigError(String configValue) {
        PrintWriter err = spec.commandLine().getErr();
        err.println("❌ Invalid config: " + configValue);
        err.println("Supported configs: " + String.join(", ", OpenCC.getSupportedConfigs()));
        spec.commandLine().usage(err);
    }

    private static String normalizeConfig(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private String readInputText() throws IOException {
        boolean auto = "auto".equalsIgnoreCase(inEncoding.trim());
        Charset charset = auto ? StandardCharsets.UTF_8 : Charset.forName(normEnc(inEncoding));
        byte[] bytes;
        if (input != null) {
            if (!Files.isRegularFile(input.toPath())) {
                throw new IllegalArgumentException("Input is missing or is not a file: " + input);
            }
            bytes = Files.readAllBytes(input.toPath());
        } else {
            if (System.console() != null) {
                if (auto) {
                    charset = Charset.forName(normEnc(consoleEncoding));
                }
                if (!quiet) {
                    System.err.println("Input (Charset: " + charset.name() + ")");
                }
                System.err.println(BLUE + "Input text to convert, <Ctrl+D> (Unix) <Ctrl-Z> (Windows) to submit:" + RESET);
            }
            bytes = inputStreamReadAllBytes();
        }

        boolean detectFile = auto && input != null && bytes.length > 0;
        CjkEncodingDetector.Result detected = detectFile
                ? CjkEncodingDetector.detect(bytes) : CjkEncodingDetector.detectBom(bytes);
        if (detectFile) {
            if (!detected.isDetected()) {
                throw new IllegalArgumentException("Could not determine the encoding of '" + input
                        + "'. Specify it with --in-enc <encoding>.");
            }
            if (!quiet) {
                System.err.println("Detected input encoding: " + detected + ".");
            }
        }
        if (detected.isDetected()) {
            charset = Charset.forName(detected.getEncoding().charsetName());
        }
        int bomSize = detected.getBomSize();
        return new String(bytes, bomSize, bytes.length - bomSize, charset);
    }

    private static String normEnc(String name) {
        String trimmed = name.trim();
        String label = trimmed.toUpperCase(Locale.ROOT);
        switch (label) {
            case "UTF8":
                return "UTF-8";
            case "UTF16":
                return "UTF-16";
            case "UTF16LE":
                return "UTF-16LE";
            case "UTF16BE":
                return "UTF-16BE";
            case "UTF32":
                return "UTF-32";
            case "UTF32LE":
                return "UTF-32LE";
            case "UTF32BE":
                return "UTF-32BE";
            case "CP936":
                return "GBK";
            case "CP950":
                return "Big5";
        }
        return trimmed;
    }

    private static byte[] inputStreamReadAllBytes() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] tmp = new byte[8192];
        int n;
        while ((n = System.in.read(tmp)) != -1) {
            buffer.write(tmp, 0, n);
        }
        return buffer.toByteArray();
    }

}