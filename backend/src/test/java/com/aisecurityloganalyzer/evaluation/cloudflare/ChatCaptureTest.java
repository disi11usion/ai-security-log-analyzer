package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ChatCaptureTest {
    @TempDir Path root;
    private final UUID id = UUID.randomUUID();
    private final String version = Scenario.ANALYSIS.prompt;
    private static final String GOOD = """
            {"summary":"失败","suspectedThreatType":"登录异常","assessedSeverity":"LOW","evidenceAlias":"E2",
             "evidenceReason":"失败记录","alternativeExplanation":"正常维护","falsePositiveConsideration":"核实时间",
             "investigationStep":"查阅会话","mitigation":"人工确认","hypothesis":"尚待排查"}
            """;

    private Path directory() { return root.resolve(".local/ai-debug/cloudflare").resolve(id.toString()); }
    private ChatCapture capture() { return new ChatCapture(new CaptureFiles(root), List.of("dummy-secret","dummy-password")); }
    private ChatCapture.Metadata meta(String prompt, int status) {
        return new ChatCapture.Metadata(id, UUID.randomUUID(), Scenario.GLM, prompt, status, null, null, 13,
                "MODEL", "TEST", List.of(), 0, false);
    }

    private byte[] reply(String content) {
        return ChatCapture.JSON.writeValueAsBytes(Map.of("model", Scenario.GLM, "choices", List.of(
                Map.of("finish_reason","stop","message",Map.of("role","assistant","content",content)))));
    }

    @Test
    void offByDefaultAndDeniedForWebCiTraversalOrEmbeddings() {
        var env = new StandardEnvironment();
        env.getPropertySources().remove("systemEnvironment");
        env.getPropertySources().remove("systemProperties");
        var props = new java.util.HashMap<String,Object>();
        env.getPropertySources().addFirst(new MapPropertySource("test",props));
        assertSame(ChatCapture.OFF, ChatCapture.local(env, Scenario.ANALYSIS));
        ChatCapture.OFF.save(meta(version,200), reply(GOOD));
        assertFalse(Files.exists(directory()));
        env.setActiveProfiles("local");
        props.put("AI_DEBUG_CAPTURE_ENABLED","true");
        assertThrows(IllegalStateException.class, () -> ChatCapture.local(env, Scenario.ANALYSIS));
        props.putAll(Map.of("AI_PROVIDER","cloudflare","AI_CLOUD_ENABLED","true",
                "spring.main.web-application-type","none","ai.smoke","ANALYSIS",
                "ai.approval",id.toString(),"AI_DEBUG_CAPTURE_DIR","../../unsafe"));
        assertThrows(IllegalStateException.class, () -> ChatCapture.local(env, Scenario.ANALYSIS));
        props.put("AI_DEBUG_CAPTURE_DIR", CaptureFiles.DIR);
        env.setActiveProfiles("prod");
        assertThrows(IllegalStateException.class, () -> ChatCapture.local(env, Scenario.ANALYSIS));
        env.setActiveProfiles("local");
        props.put("CI","true");
        assertThrows(IllegalStateException.class, () -> ChatCapture.local(env, Scenario.ANALYSIS));
        assertThrows(IllegalStateException.class, () -> ChatCapture.local(env, Scenario.BATCH));
    }

    @Test
    void savesExactBytesPrivatelyOnceAndReplaysOffline() throws IOException {
        byte[] bytes = reply(GOOD);
        capture().save(meta(version,200), bytes);
        capture().save(meta(version,500), reply("overwrite"));
        assertArrayEquals(bytes, Files.readAllBytes(directory().resolve("response.json")));
        assertEquals(GOOD, Files.readString(directory().resolve("content.txt")));
        assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(directory())));
        for (String name : List.of("metadata.json","content.txt","response.json")) {
            var file = directory().resolve(name);
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
            assertFalse(Files.readString(file).contains("dummy-"));
        }
        var files = new CaptureFiles(root);
        assertEquals(0, ChatReplay.run(files, id.toString()));
        assertEquals(2, ChatReplay.run(files, "../"+id));
        assertThrows(FileAlreadyExistsException.class, () -> files.save(id, bytes, bytes, bytes));
    }

    @Test
    void failsClosedForEchoedSecretsAndOversizeResponses() {
        for (String value : List.of("dummy-secret", "dummy-password", "Authorization: Bearer synthetic")) {
            capture().save(meta(version,200), reply(value));
        }
        capture().save(meta(version,200), new byte[CloudflareTransport.MAX_RESPONSE + 1]);
        assertFalse(Files.exists(directory()));
    }

    @Test
    void rejectsSymlinkParentsAndFiles() throws IOException {
        var outside = Files.createDirectory(root.resolve("outside"));
        Files.createSymbolicLink(root.resolve(".local"), outside);
        capture().save(meta(version,200), reply(GOOD));
        assertFalse(Files.exists(outside.resolve("ai-debug")));
        var files = new CaptureFiles(outside);
        files.save(id, reply(GOOD), new byte[0], new byte[0]);
        var folder = outside.resolve(".local/ai-debug/cloudflare").resolve(id.toString());
        Files.move(folder.resolve("response.json"), folder.resolve("original"));
        Files.createSymbolicLink(folder.resolve("response.json"), folder.resolve("original"));
        assertThrows(IOException.class, () -> files.load(id));
    }

    @Test
    void oldContractNeverPassesAsV3() {
        capture().save(meta("glm-ssh-template-v2",200), reply(GOOD));
        var files = new CaptureFiles(root);
        assertEquals(1, ChatReplay.run(files, id.toString()));
        assertEquals(2, ChatReplay.run(files, id.toString(), "--diagnose-v3"));
    }

    @Test
    void preservesHttpFailuresAndMalformedResponses() throws IOException {
        byte[] error = "{\"errors\":[{\"code\":3040}]}".getBytes();
        capture().save(meta(version,429), error);
        assertArrayEquals(error, new CaptureFiles(root).load(id).response());
        assertEquals(1, ChatReplay.run(new CaptureFiles(root), id.toString()));
        var files = new CaptureFiles(Files.createDirectory(root.resolve("malformed")));
        new ChatCapture(files, List.of()).save(meta(version,200), "{".getBytes());
        assertEquals(1, ChatReplay.run(files, id.toString()));
    }

    @Test
    void replaysInvalidAssessmentsWithoutAcceptingRepairs() throws IOException {
        for (String bad : List.of("{", "{}", "{\"template\":"+GOOD+"}", GOOD.replace("E2","E9"),
                GOOD.replace("\"LOW\"","1"), GOOD.replace("{","{\"extra\":1,"))) {
            var files = new CaptureFiles(Files.createTempDirectory(root, "case"));
            new ChatCapture(files,List.of()).save(meta(version,200),reply(bad));
            assertEquals(1, ChatReplay.run(files,id.toString()));
        }
    }
}
