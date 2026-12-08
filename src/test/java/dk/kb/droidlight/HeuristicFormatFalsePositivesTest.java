package dk.kb.droidlight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * False-positive test for the heuristic signatures of this project: CSS (x-fmt/224), JavaScript
 * (x-fmt/423) and JSON (fmt/817). Every file in <code>src/test/resources/heuristic-false-positives</code>
 * is a real, unmodified file that an earlier version of the signatures identified as a format it is not,
 * for example an HTML fragment that starts with a <code>&lt;style&gt;</code> element, or JavaScript with
 * object literals such as <code>{ top: 0, left: 0 }</code> that look like CSS declarations.
 *
 * <h2>The file name rule</h2>
 * A file name starts with <code>not-</code> and the PUID the file must <b>not</b> be identified as, with
 * the <code>/</code> of the PUID written as <code>-</code>, followed by an underscore and anything at all:
 *
 * <pre>
 * not-x-fmt-224_JavaScript_with_top_and_left_object_literals.js   must not be identified as  x-fmt/224
 * </pre>
 *
 * The PUID must not be anywhere in the result list of {@link DroidSignatureVerifier#detect(File)} or
 * {@link DroidSignatureVerifier#detect(InputStream)}. Other results are allowed: the JavaScript files are
 * identified as JavaScript, the HTML page as HTML.
 *
 * <h2>Adding files</h2>
 * Put a correctly named file in the folder and add an entry to <code>MANIFEST.json</code> with its source,
 * licence, the reason it was misidentified, the results before the fix and its SHA-256. This class needs no
 * change. Only real files with a clear licence belong in the folder; data from web archives with restricted
 * access must not be used.
 */
public class HeuristicFormatFalsePositivesTest {

    private static final String SIGNATURE_FILE = "DROID_SignatureFile_V125_experimental.xml";
    private static final String FOLDER = "heuristic-false-positives";
    private static final String MANIFEST = "MANIFEST.json";

    /** "not-", then a PUID scheme such as "x-fmt", a hyphen and the number, then an underscore. */
    private static final Pattern NAME = Pattern.compile("^not-([a-z]+(?:-[a-z]+)*)-(\\d+)_.+");

    /** The PUIDs of the three heuristic formats; only these may be named in a file name. */
    private static final List<String> HEURISTIC_PUIDS = Arrays.asList("x-fmt/224", "x-fmt/423", "fmt/817");

    @TestFactory
    public List<DynamicTest> noFileIsIdentifiedAsTheFormatItIsNot() throws Exception {
        DroidSignatureVerifier verifier = new DroidSignatureVerifier(ProjectPaths.mainResource(SIGNATURE_FILE));
        List<DynamicTest> tests = new ArrayList<>();
        for (File file : files()) {
            String forbidden = forbiddenPuid(file.getName());
            if (forbidden == null) {
                continue; // reported by everyFileNameNamesAHeuristicPuid
            }
            tests.add(dynamicTest(file.getName(), () -> {
                List<String> fromFile = codes(verifier.detect(file));
                List<String> fromStream;
                try (InputStream in = new FileInputStream(file)) {
                    fromStream = codes(verifier.detect(in));
                }
                assertFalse(fromFile.contains(forbidden),
                        file.getName() + " was identified as " + forbidden + "; all results: " + fromFile);
                assertEquals(fromFile, fromStream,
                        file.getName() + ": detect(File) and detect(InputStream) returned different results");
            }));
        }
        assertFalse(tests.isEmpty(), "no files found in " + ProjectPaths.testResource(FOLDER).getAbsolutePath());
        return tests;
    }

    /** Every file name follows the rule and names one of the three heuristic PUIDs. */
    @Test
    public void everyFileNameNamesAHeuristicPuid() {
        List<String> problems = new ArrayList<>();
        for (File file : files()) {
            String puid = forbiddenPuid(file.getName());
            if (puid == null) {
                problems.add(file.getName() + ": does not start with not-<PUID>_");
            } else if (!HEURISTIC_PUIDS.contains(puid)) {
                problems.add(file.getName() + ": " + puid + " is not one of " + HEURISTIC_PUIDS);
            }
        }
        assertTrue(problems.isEmpty(), problems.toString());
    }

    /** Every file has an entry in MANIFEST.json, and every entry names a file that exists. */
    @Test
    public void manifestListsExactlyTheFilesInTheFolder() throws Exception {
        File manifest = new File(ProjectPaths.testResource(FOLDER), MANIFEST);
        String text = new String(Files.readAllBytes(manifest.toPath()), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\"file\":\\s*\"([^\"]+)\"").matcher(text);
        List<String> listed = new ArrayList<>();
        while (m.find()) {
            listed.add(m.group(1));
        }
        List<String> present = files().stream().map(File::getName).collect(Collectors.toList());
        List<String> notListed = present.stream().filter(n -> !listed.contains(n)).collect(Collectors.toList());
        List<String> missing = listed.stream().filter(n -> !present.contains(n)).collect(Collectors.toList());
        assertTrue(notListed.isEmpty(), "files without an entry in " + MANIFEST + ": " + notListed);
        assertTrue(missing.isEmpty(), MANIFEST + " entries without a file: " + missing);
    }

    /** The PUID in a file name, or null if the name does not follow the rule. */
    static String forbiddenPuid(String fileName) {
        Matcher m = NAME.matcher(fileName);
        return m.matches() ? m.group(1) + "/" + m.group(2) : null;
    }

    /** The files in the folder, sorted by name, without MANIFEST.json and hidden files. */
    private static List<File> files() {
        File[] entries = ProjectPaths.testResource(FOLDER).listFiles();
        assertTrue(entries != null, "cannot list " + FOLDER);
        return Arrays.stream(entries)
                .filter(File::isFile)
                .filter(f -> !f.getName().equals(MANIFEST) && !f.getName().startsWith("."))
                .sorted(Comparator.comparing(File::getName))
                .collect(Collectors.toList());
    }

    private static List<String> codes(DetectionResult[] results) {
        List<String> out = new ArrayList<>();
        for (DetectionResult r : results) {
            out.add(r.code);
        }
        return out;
    }
}
