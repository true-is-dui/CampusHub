package com.campushub.evaluation.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.campushub.evaluation.enums.RatingLevel;
import com.campushub.pickup.enums.PickupParticipantRole;
import java.time.LocalDateTime;
import lombok.Data;

/** 每个参与者对同一代取只能评价一次。 */
@Data
@TableName("evaluations")
public class Evaluation {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 被评价的代取请求 ID */
    private Long pickupId;

    /** 评价者 ID */
    private Long reviewerId;

    /** 被评价者 ID */
    private Long revieweeId;

    /** 被评价者在该代取服务中的角色 */
    private PickupParticipantRole revieweeRole;

    /** 评价等级 */
    private RatingLevel ratingLevel;

    /** 评价内容；差评（BAD）时业务层要求非空 */
    private String content;

    /** 创建时间，插入时自动填充 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间，插入和更新时自动填充 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
