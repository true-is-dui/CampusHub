package com.campushub.file.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.campushub.file.enums.FileUsage;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 文件元数据实体，映射 stored_files 表。
 *
 * <p>记录上传者、文件用途与存储信息。业务模块通过文件 ID 维护引用并校验访问权限。
 */
@Data
@TableName("stored_files")
public class StoredFile {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 上传者用户 ID，仅用于上传溯源和审计 */
    private Long uploaderId;

    /** 文件用途标记 */
    private FileUsage fileUsage;

    /** 原始文件名 */
    private String originalFilename;

    /** 本地存储路径或对象存储 key */
    private String storagePath;

    /** MIME 类型，例如 image/jpeg、image/png */
    private String mimeType;

    /** 文件大小，单位字节 */
    private Long fileSize;

    /** 文件内容 SHA-256 哈希，用于排查重复和完整性校验 */
    private String sha256;

    /** 上传时间，插入时自动填充 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间，插入和更新时自动填充 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
