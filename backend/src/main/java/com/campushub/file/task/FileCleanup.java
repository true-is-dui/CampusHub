package com.campushub.file.task;

import com.campushub.config.FileStorageProperties;
import com.campushub.file.enums.FileUsage;
import com.campushub.file.event.ReplacedFile;
import com.campushub.file.mapper.StoredFileMapper;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@RequiredArgsConstructor
@Slf4j
public class FileCleanup {
    private static final Duration GRACE_PERIOD = Duration.ofDays(1);
    private final StoredFileMapper files;
    private final FileStorageProperties storage;
    private final TransactionTemplate transactions;

    @Async("postCommitExecutor")
    @TransactionalEventListener
    public void onFileReplaced(ReplacedFile event) {
        deleteUnreferenced(event.fileId());
    }

    private void deleteUnreferenced(Long id) {
        try {
            Path path = transactions.execute(status -> {
                String storedPath = files.findStoragePath(id);
                if (storedPath == null) return null;
                var target = storage.resolve(storedPath);
                // 真实业务外键阻止删除扫描后又被引用的元数据。
                return files.deleteById(id) == 1 ? target : null;
            });
            if (path != null) Files.deleteIfExists(path);
        } catch (RuntimeException | IOException exception) {
            log.warn("清理文件失败，fileId={}", id, exception);
        }
    }

    @Scheduled(cron = "${file.storage.cleanup-cron:0 0 3 * * *}")
    public void sweep() throws IOException {
        Instant cutoff = Instant.now().minus(GRACE_PERIOD);
        var databaseCutoff = LocalDateTime.ofInstant(cutoff, ZoneId.systemDefault());
        long afterId = 0;
        while (true) {
            var candidates = files.findUnreferencedIds(afterId, databaseCutoff);
            if (candidates.isEmpty()) break;
            candidates.forEach(this::deleteUnreferenced);
            afterId = candidates.get(candidates.size() - 1);
        }
        Path root = storage.resolve("");
        for (FileUsage usage : FileUsage.values()) {
            Path directory = root.resolve(usage.directory());
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) continue;
            Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) throws IOException {
                    if (attrs.isRegularFile() && attrs.lastModifiedTime().toInstant().isBefore(cutoff)
                            && !files.hasStoragePath(root.relativize(path).toString().replace('\\', '/'))) {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException exception) {
                            log.warn("删除无元数据文件失败，path={}", path, exception);
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path path, IOException exception) {
                    log.warn("扫描存储文件失败，path={}", path, exception);
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }
}
