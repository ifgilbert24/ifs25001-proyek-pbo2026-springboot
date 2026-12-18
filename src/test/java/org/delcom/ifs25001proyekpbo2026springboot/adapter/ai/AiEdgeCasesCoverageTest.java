package org.delcom.ifs25001proyekpbo2026springboot.adapter.ai;

import com.sun.net.httpserver.HttpServer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionKind;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionProposal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.SearchLinkBuilder;
import org.delcom.ifs25001proyekpbo2026springboot.framework.config.SatiProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiEdgeCasesCoverageTest {

    @Test
    void searchLinkBuilderCoversAllKindsAndFallbacks() {
        assertThat(SearchLinkBuilder.buildUrl(SuggestionKind.VIDEO, "rekursi java", "x"))
                .startsWith("https://www.youtube.com/results?search_query=");
        assertThat(SearchLinkBuilder.buildUrl(SuggestionKind.LATIHAN, "stack", "x"))
                .contains("latihan+soal");
        assertThat(SearchLinkBuilder.buildUrl(SuggestionKind.LATIHAN, "latihan stack", "x"))
                .doesNotContain("soal");
        assertThat(SearchLinkBuilder.buildUrl(SuggestionKind.MATERI, " ", "Judul Cadangan"))
                .contains("Judul+Cadangan");
        assertThat(SearchLinkBuilder.buildUrl(SuggestionKind.MATERI, null, null))
                .startsWith("https://www.google.com/search?q=");
    }

    @Test
    void aiJsonParserCoversInvalidAndEdgeInputs() {
        assertThatThrownBy(() -> AiJsonParser.parseGradeResult(" "))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> AiJsonParser.parseGradeResult("{\"skor\":\"tinggi\"}"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> AiJsonParser.parseGradeResult("{ rusak"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> AiJsonParser.parseGradeResult("{\"skor\": 5,}"))
                .isInstanceOf(DomainValidationException.class);

        AiGradeResult res = AiJsonParser.parseGradeResult(
                "{\"skor\":-5,\"keyakinan\":\"  \",\"kriteria\":[1,{\"nama\":\"A\",\"skor\":2.5},"
                        + "{\"skor\":3,\"maks\":10,\"catatan\":\"ok\"}],\"umpan_balik\":\"x\"}");
        assertThat(res.score()).isZero();
        assertThat(res.confidence()).isEqualTo("sedang");
        assertThat(res.breakdown()).contains("A: 2.5").contains("Kriteria: 3 / 10 - ok");
        assertThat(AiJsonParser.parseGradeResult("{\"skor\":50}").breakdown()).isEmpty();

        assertThatThrownBy(() -> AiJsonParser.parseSuggestions(null))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> AiJsonParser.parseSuggestions("tanpa array"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> AiJsonParser.parseSuggestions("[ rusak"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> AiJsonParser.parseSuggestions("[1, {\"judul\":\"\",\"jenis\":\"MATERI\"}, {\"judul\":\"X\",\"jenis\":\"?\"}]"))
                .isInstanceOf(DomainValidationException.class);

        List<SuggestionProposal> list = AiJsonParser.parseSuggestions(
                "[{\"judul\":\"A\",\"jenis\":\"VIDEO\"},{\"judul\":\"a\",\"jenis\":\"VIDEO\"},"
                        + "{\"judul\":\"B\",\"jenis\":\"LATIHAN\",\"soal\":\"satu soal\",\"kunci\":null}]");
        assertThat(list).hasSize(2);
        assertThat(list.get(0).keywords()).isEqualTo("A");
        assertThat(list.get(1).exercise()).isEqualTo("satu soal");

        StringBuilder many = new StringBuilder("[");
        for (int i = 0; i < 15; i++) {
            many.append(i > 0 ? "," : "").append("{\"judul\":\"T").append(i).append("\",\"jenis\":\"MATERI\"}");
        }
        assertThat(AiJsonParser.parseSuggestions(many.append(']').toString())).hasSize(AiJsonParser.MAX_ITEMS);
    }

    @Test
    void fileTextExtractorCoversMissingFilesIgnoredZipEntriesAndBadDocx(@TempDir Path dir) throws Exception {
        assertThatThrownBy(() -> FileTextExtractor.extractText(dir.resolve("tidak-ada.txt")))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> FileTextExtractor.extractText(null))
                .isInstanceOf(DomainValidationException.class);

        Path badDocx = dir.resolve("rusak.docx");
        Files.writeString(badDocx, "bukan zip");
        assertThatThrownBy(() -> FileTextExtractor.extractText(badDocx))
                .isInstanceOf(DomainValidationException.class);

        Path emptyDocx = dir.resolve("kosong.docx");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(emptyDocx))) {
            zos.putNextEntry(new ZipEntry("lain.xml"));
            zos.write("x".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        assertThatThrownBy(() -> FileTextExtractor.extractText(emptyDocx))
                .isInstanceOf(DomainValidationException.class);

        Path badZip = dir.resolve("rusak.zip");
        Files.writeString(badZip, "bukan zip");
        assertThatThrownBy(() -> FileTextExtractor.extractText(badZip))
                .isInstanceOf(DomainValidationException.class);

        Path onlyBinary = dir.resolve("biner.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(onlyBinary))) {
            zos.putNextEntry(new ZipEntry("folder/"));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("__MACOSX/a.txt"));
            zos.write("x".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("gambar.png"));
            zos.write(new byte[]{1, 2});
            zos.closeEntry();
        }
        assertThatThrownBy(() -> FileTextExtractor.extractText(onlyBinary))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("1 berkas dilewati");

        Path mixed = dir.resolve("campur.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(mixed))) {
            zos.putNextEntry(new ZipEntry("Main.java"));
            zos.write("class Main {}".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("logo.png"));
            zos.write(new byte[]{1});
            zos.closeEntry();
        }
        assertThat(FileTextExtractor.extractText(mixed)).contains("class Main").contains("non-teks");
    }

    @Test
    void openAiGatewayCoversErrorStatusesInvalidBodiesAndUnreachableHost() throws Exception {
        AtomicInteger mode = new AtomicInteger();
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            hits.incrementAndGet();
            int m = mode.get();
            byte[] body;
            int code = 200;
            if (m == 0) {
                code = 400;
                body = "{}".getBytes(StandardCharsets.UTF_8);
            } else if (m == 1) {
                code = 500;
                body = "{}".getBytes(StandardCharsets.UTF_8);
            } else if (m == 2) {
                body = "bukan json".getBytes(StandardCharsets.UTF_8);
            } else {
                body = "{\"choices\":[{\"message\":{\"content\":\"   \"}}]}".getBytes(StandardCharsets.UTF_8);
            }
            exchange.sendResponseHeaders(code, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            SatiProperties props = new SatiProperties();
            props.setAiEndpoint("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/");
            props.setAiKey("token-uji-1234");
            OpenAiCompatibleGateway gw = new OpenAiCompatibleGateway(props, new ObjectMapper());

            mode.set(0);
            assertThat(gw.complete("s", "u")).isEmpty();
            assertThat(hits.get()).isEqualTo(1);

            mode.set(1);
            hits.set(0);
            assertThat(gw.complete("s", "u")).isEmpty();
            assertThat(hits.get()).isEqualTo(2);

            mode.set(2);
            assertThat(gw.complete("s", "u")).isEmpty();
            mode.set(3);
            assertThat(gw.complete("s", "u")).isEmpty();
        } finally {
            server.stop(0);
        }

        SatiProperties dead = new SatiProperties();
        dead.setAiEndpoint("http://127.0.0.1:1/v1");
        dead.setAiKey("token-uji-1234");
        Optional<String> none = new OpenAiCompatibleGateway(dead, new ObjectMapper()).complete("s", "u");
        assertThat(none).isEmpty();
    }
}
