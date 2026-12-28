package com.otectus.guidetome;

import com.otectus.guidetome.impl.UseSimulator;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ensures common and server-reachable bytecode outside {@code com.otectus.guidetome.client}
 * never references {@code net/minecraft/client/} classes (dedicated-server isolation guard).
 */
class ServerSideIsolationTest {

    private static final byte[] CLIENT_MARKER = "net/minecraft/client/".getBytes(StandardCharsets.US_ASCII);

    @Test
    void nonClientBytecodeHasNoMinecraftClientReferences() throws Exception {
        // Under ModDevGradle unitTest, main and test classes are merged into one module protection
        // domain; scan build/classes/java/main directly so test bytecode (including this test's own
        // string literal) is not mistaken for production server-reachable classes.
        Path mainClasses = TestFixtures.projectPath("build", "classes", "java", "main", "com", "otectus", "guidetome");
        Path base = Files.isDirectory(mainClasses)
                ? mainClasses
                : Path.of(UseSimulator.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                        .resolve("com/otectus/guidetome");
        assertTrue(Files.isDirectory(base), "Expected compiled classes under " + base);

        List<String> offenders = new ArrayList<>();
        try (var stream = Files.walk(base)) {
            List<Path> classFiles = stream.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".class")).sorted().toList();
            assertTrue(classFiles.size() > 10, "Unexpectedly few class files under " + base);
            for (Path cls : classFiles) {
                String rel = base.relativize(cls).toString().replace('\\', '/');
                if (rel.startsWith("client/")) continue;
                byte[] bytes = Files.readAllBytes(cls);
                if (containsSubsequence(bytes, CLIENT_MARKER)) {
                    offenders.add(rel);
                }
            }
        }
        assertTrue(offenders.isEmpty(), "Common/server class(es) reference net/minecraft/client/: " + offenders);
    }

    private static boolean containsSubsequence(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return true;
        }
        return false;
    }
}
