package com.aisecurityloganalyzer.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsApplicationClasspathSql() {
        var loader = new SqlLoader(new DefaultResourceLoader());
        String sql = loader.load("source/lock-by-key.sql");
        assertTrue(sql.contains(":key"));
        assertTrue(sql.contains("FOR NO KEY UPDATE"));
    }

    @Test
    void loadsUtf8FromJarAndCachesByResourcePath() throws IOException {
        String expected = "-- 告警\nSELECT :id";
        Path jar = writeJar("query.sql", expected);
        try (var classes = new URLClassLoader(new URL[]{jar.toUri().toURL()}, null)) {
            var loader = new SqlLoader(new DefaultResourceLoader(classes));
            String first = loader.load("query.sql");
            assertEquals(expected, first);
            assertSame(first, loader.load("query.sql"));
        }
    }

    @Test
    void reportsMissingResourceByPath() {
        var loader = new SqlLoader(new DefaultResourceLoader());
        var error = assertThrows(IllegalStateException.class, () -> loader.load("missing.sql"));
        assertTrue(error.getMessage().contains("classpath:sql/missing.sql"));
    }

    @Test
    void rejectsBlankSql() throws IOException {
        Path jar = writeJar("blank.sql", " \n");
        try (var classes = new URLClassLoader(new URL[]{jar.toUri().toURL()}, null)) {
            var loader = new SqlLoader(new DefaultResourceLoader(classes));
            var error = assertThrows(IllegalStateException.class, () -> loader.load("blank.sql"));
            assertTrue(error.getMessage().contains("SQL resource is blank: classpath:sql/blank.sql"));
        }
    }

    private Path writeJar(String name, String sql) throws IOException {
        Path jar = tempDir.resolve("classpath.jar");
        try (var stream = new JarOutputStream(Files.newOutputStream(jar))) {
            stream.putNextEntry(new JarEntry("sql/" + name));
            stream.write(sql.getBytes(StandardCharsets.UTF_8));
            stream.closeEntry();
        }
        return jar;
    }
}
