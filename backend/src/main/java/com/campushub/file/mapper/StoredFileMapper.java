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
    List<Long> findUnreferencedIds(long afterId, LocalDateTime cutoff);

    @Select("SELECT storage_path FROM stored_files WHERE id = #{id}")
    String findStoragePath(Long id);

    @Select("SELECT EXISTS(SELECT 1 FROM stored_files WHERE storage_path = #{path})")
    boolean hasStoragePath(String path);
}
