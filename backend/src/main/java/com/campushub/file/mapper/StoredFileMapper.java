package com.campushub.file.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campushub.file.entity.StoredFile;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/** 文件元数据表数据访问接口。基础 CRUD 由 BaseMapper 提供。 */
@Mapper
public interface StoredFileMapper extends BaseMapper<StoredFile> {
    @Select("""
            SELECT f.id FROM stored_files f
            WHERE f.id > #{afterId} AND f.created_at < #{cutoff}
              AND NOT EXISTS (SELECT 1 FROM users WHERE avatar_file_id = f.id)
              AND NOT EXISTS (SELECT 1 FROM verification_reviews WHERE material_file_id = f.id)
              AND NOT EXISTS (SELECT 1 FROM pickup_requests WHERE pickup_credential_file_id = f.id)
              AND NOT EXISTS (SELECT 1 FROM pickup_requests WHERE completion_proof_file_id = f.id)
            ORDER BY f.id LIMIT 100
            """)
    List<Long> findUnreferencedIds(long afterId, LocalDateTime cutoff);

    @Select("SELECT EXISTS(SELECT 1 FROM stored_files WHERE storage_path = #{path})")
    boolean hasStoragePath(String path);
}
