package org.delcom.ifs25001proyekpbo2026springboot.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ArchitectureRuleTest {
    private static final Path MAIN_SRC = Path.of("src/main/java/org/delcom/ifs25001proyekpbo2026springboot");
    private static final Pattern IMPORT_PATTERN = Pattern.compile("(?m)^\\s*import\\s+(?:static\\s+)?([a-zA-Z0-9_.*]+);");

    @Test
    void domainHasNoFrameworkOrOuterLayerDependencies() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : javaFilesUnder(MAIN_SRC.resolve("domain"))) {
            String src = Files.readString(file);
            for (String imp : extractImports(src)) {
                if (isForbiddenForCore(imp) || imp.contains(".usecase.") || imp.contains(".adapter.") || imp.contains(".framework.")) {
                    violations.add(MAIN_SRC.relativize(file) + " imports " + imp);
                }
            }
            checkNoSpringAnnotations(file, src, violations);
        }
        assertThat(violations).isEmpty();
    }

    @Test
    void usecaseHasNoAdapterOrFrameworkDependenciesAndRemainsPojo() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : javaFilesUnder(MAIN_SRC.resolve("usecase"))) {
            String src = Files.readString(file);
            for (String imp : extractImports(src)) {
                if (isForbiddenForCore(imp) || imp.contains(".adapter.") || imp.contains(".framework.")) {
                    violations.add(MAIN_SRC.relativize(file) + " imports " + imp);
                }
            }
            checkNoSpringAnnotations(file, src, violations);
        }
        assertThat(violations).isEmpty();
    }

    @Test
    void persistenceAndStorageDoNotDependOnUsecaseOrFramework() throws IOException {
        List<String> violations = new ArrayList<>();
        for (String sub : List.of("adapter/persistence", "adapter/storage")) {
            for (Path file : javaFilesUnder(MAIN_SRC.resolve(sub))) {
                for (String imp : extractImports(Files.readString(file))) {
                    if (imp.contains(".usecase.") || imp.contains(".framework.")) {
                        violations.add(MAIN_SRC.relativize(file) + " imports " + imp);
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    void aiAdapterOnlyImportsSatiPropertiesFromFrameworkAndNeverUsecase() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : javaFilesUnder(MAIN_SRC.resolve("adapter/ai"))) {
            for (String imp : extractImports(Files.readString(file))) {
                if (imp.contains(".usecase.")) {
                    violations.add(MAIN_SRC.relativize(file) + " imports usecase: " + imp);
                }
                if (imp.contains(".framework.")
                        && !imp.equals("org.delcom.ifs25001proyekpbo2026springboot.framework.config.SatiProperties")) {
                    violations.add(MAIN_SRC.relativize(file) + " imports disallowed framework type: " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    void noWeakMessageDigestPasswordHashingInMainSource() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : javaFilesUnder(MAIN_SRC)) {
            String src = Files.readString(file);
            if (src.contains("MessageDigest")) {
                violations.add(MAIN_SRC.relativize(file) + " references MessageDigest");
            }
        }
        assertThat(violations).isEmpty();
    }

    private static boolean isForbiddenForCore(String imp) {
        return imp.startsWith("org.springframework.")
                || imp.startsWith("jakarta.")
                || imp.startsWith("java.sql.")
                || imp.startsWith("java.net.http.")
                || imp.startsWith("tools.jackson.");
    }

    private static void checkNoSpringAnnotations(Path file, String src, List<String> violations) {
        for (String ann : List.of("@Component", "@Service", "@Repository", "@Autowired", "@Bean", "@Configuration", "@Controller", "@RestController")) {
            if (src.contains(ann)) {
                violations.add(MAIN_SRC.relativize(file) + " contains " + ann);
            }
        }
    }

    private static List<String> extractImports(String src) {
        List<String> result = new ArrayList<>();
        Matcher matcher = IMPORT_PATTERN.matcher(src);
        while (matcher.find()) {
            result.add(matcher.group(1));
        }
        return result;
    }

    private static List<Path> javaFilesUnder(Path dir) throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .toList();
        }
    }
}
