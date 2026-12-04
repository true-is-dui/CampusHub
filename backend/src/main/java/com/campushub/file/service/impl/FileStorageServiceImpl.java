package com.campushub.file.service.impl;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.config.FileStorageProperties;
import com.campushub.file.dto.StoredFileContent;
import com.campushub.file.entity.StoredFile;
import com.campushub.file.enums.FileBusinessType;
import com.campushub.file.enums.FileUsage;
import com.campushub.file.event.ReplacedFile;
import com.campushub.file.mapper.StoredFileMapper;
import com.campushub.file.service.FileStorageService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * 保存已通过入口校验的图片及其元数据。
 * 元数据插入失败或外层事务回滚时，删除本次新建的磁盘文件。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FileStorageServiceImpl implements FileStorageService {

    private final StoredFileMapper storedFileMapper;
    private final FileStorageProperties properties;
    private final ApplicationEventPublisher events;

    @Override
    public Long uploadImage(MultipartFile file, Long uploaderId, FileUsage fileUsage,
                            FileBusinessType businessType, Long businessId) {
        String filename = StringUtils.cleanPath(file.getOriginalFilename());
        String extension = StringUtils.getFilenameExtension(filename).toLowerCase(Locale.ROOT);
        String relativePath = buildRelativePath(fileUsage, extension);
        Path target = properties.resolve(relativePath);

        byte[] bytes = readBytes(file);
        writeFile(target, bytes);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        deleteQuietly(target);
                    }
                }
            });
        }

        StoredFile storedFile = new StoredFile();
        storedFile.setUploaderId(uploaderId);
        storedFile.setFileUsage(fileUsage);
        storedFile.setOriginalFilename(filename);
        storedFile.setStoragePath(relativePath);
        storedFile.setMimeType(file.getContentType());
        storedFile.setFileSize(file.getSize());
        storedFile.setSha256(sha256(bytes));
        storedFile.setBusinessType(businessType);
        storedFile.setBusinessId(businessId);

        try {
            int inserted = storedFileMapper.insert(storedFile);
            if (inserted != 1) {
                throw new IllegalStateException("文件元数据保存失败");
            }
            return storedFile.getId();
        } catch (RuntimeException ex) {
            deleteQuietly(target);
            throw ex;
        }
    }

    @Override
    public StoredFileContent loadFile(Long fileId) {
        StoredFile storedFile = storedFileMapper.selectById(fileId);
        if (storedFile == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "文件不存在");
        }
        Path path = properties.resolve(storedFile.getStoragePath());
        if (!Files.isRegularFile(path)) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "文件不存在");
        }
        return new StoredFileContent(new FileSystemResource(path), storedFile.getMimeType(),
                storedFile.getFileSize());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteAfterCommit(Long fileId) {
        events.publishEvent(new ReplacedFile(fileId));
    }

    @Override
    public void updateBusinessTrace(Long fileId, FileBusinessType businessType, Long businessId) {
        StoredFile update = new StoredFile();
        update.setId(fileId);
        update.setBusinessType(businessType);
        update.setBusinessId(businessId);
        storedFileMapper.updateById(update);
    }

    private String buildRelativePath(FileUsage fileUsage, String extension) {
        LocalDate now = LocalDate.now();
        return fileUsage.directory() + "/" + now.getYear() + "/" + "%02d".formatted(now.getMonthValue())
                + "/" + UUID.randomUUID() + "." + extension;
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("读取上传文件失败", ex);
        }
    }

    private void writeFile(Path target, byte[] bytes) {
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException ex) {
            deleteQuietly(target);
            throw new IllegalStateException("保存上传文件失败", ex);
        }
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("计算文件哈希失败", ex);
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.warn("删除存储文件失败: {}", path, ex);
        }
    }
}
