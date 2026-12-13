package com.aisecurityloganalyzer.evaluation.cloudflare;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;
import java.util.UUID;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.*;

/** Fixed paths only. Fail closed on file systems without private POSIX permissions. */
final class CaptureFiles {
    static final String DIR = ".local/ai-debug";
    private static final String[] PARENTS = {".local", "ai-debug", "cloudflare"};
    private final Path workingDirectory;

    CaptureFiles(Path workingDirectory) {
        this.workingDirectory = workingDirectory.toAbsolutePath().normalize();
    }

    private SecureDirectoryStream<Path> attempt(UUID id, boolean create) throws IOException {
        Path parent = workingDirectory.toRealPath();
        var owner = Files.getOwner(parent);
        for (String name : PARENTS) {
            parent = parent.resolve(name);
            if (create) {
                try { createPrivate(parent); }
                catch (FileAlreadyExistsException exists) { /* Validate existing parents below. */ }
            }
            privateDirectory(parent, owner);
        }
        Path attempt = parent.resolve(id.toString());
        if (create) createPrivate(attempt);
        privateDirectory(attempt, owner);
        // Reopen each path component without following links. File IO stays relative
        // to the directory handle even if a parent name is subsequently replaced.
        try (var base = Files.newDirectoryStream(workingDirectory.toRealPath())) {
            if (!(base instanceof SecureDirectoryStream<Path> secure)) throw new IOException("No secure directory support");
            return descend(secure, 0, id);
        }
    }

    private SecureDirectoryStream<Path> descend(SecureDirectoryStream<Path> parent, int depth, UUID id) throws IOException {
        if (depth == PARENTS.length) return parent.newDirectoryStream(Path.of(id.toString()), NOFOLLOW_LINKS);
        try (var child = parent.newDirectoryStream(Path.of(PARENTS[depth]), NOFOLLOW_LINKS)) {
            return descend(child, depth + 1, id);
        }
    }

    private static void privateDirectory(Path path, java.nio.file.attribute.UserPrincipal owner) throws IOException {
        if (!Files.isDirectory(path, NOFOLLOW_LINKS) || !Files.getOwner(path, NOFOLLOW_LINKS).equals(owner)
                || !Files.getPosixFilePermissions(path, NOFOLLOW_LINKS).equals(PosixFilePermissions.fromString("rwx------"))) {
            throw new IOException("Unsafe capture directory");
        }
    }

    private static void createPrivate(Path dir) throws IOException {
        Files.createDirectory(dir, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
    }

    void save(UUID id, byte[] response, byte[] content, byte[] metadata) throws IOException {
        limit(response.length);
        limit(content.length);
        limit(metadata.length);
        try (var dir = attempt(id, true)) {
            write(dir, "response.json", response);
            write(dir, "content.txt", content);
            write(dir, "metadata.json", metadata); // completion marker
        }
    }

    private static void write(SecureDirectoryStream<Path> dir, String file, byte[] data) throws IOException {
        try (var channel = dir.newByteChannel(Path.of(file), Set.of(WRITE, CREATE_NEW, NOFOLLOW_LINKS),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))) {
            var buffer = ByteBuffer.wrap(data);
            while (buffer.hasRemaining()) channel.write(buffer);
        }
    }

    record Saved(byte[] metadata, byte[] response) {}

    Saved load(UUID id) throws IOException {
        try (var dir = attempt(id, false)) {
            return new Saved(read(dir, "metadata.json"), read(dir, "response.json"));
        }
    }

    private static byte[] read(SecureDirectoryStream<Path> dir, String file) throws IOException {
        var path = Path.of(file);
        var attributes = dir.getFileAttributeView(path, BasicFileAttributeView.class, NOFOLLOW_LINKS).readAttributes();
        if (!attributes.isRegularFile()) throw new IOException("Invalid capture file");
        try (var stream = Channels.newInputStream(dir.newByteChannel(path, Set.of(READ, NOFOLLOW_LINKS)))) {
            byte[] data = stream.readNBytes(CloudflareTransport.MAX_RESPONSE + 1);
            limit(data.length);
            return data;
        }
    }

    private static void limit(int length) throws IOException {
        if (length > CloudflareTransport.MAX_RESPONSE) throw new IOException("Oversized capture");
    }
}
