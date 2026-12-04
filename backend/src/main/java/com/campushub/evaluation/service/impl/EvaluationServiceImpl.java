package com.campushub.evaluation.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.common.enums.BusinessType;
import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.common.error.FieldValidationException;
import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.common.validation.TextRules;
import com.campushub.evaluation.dto.EvaluationCreateRequest;
import com.campushub.evaluation.dto.EvaluationEligibility;
import com.campushub.evaluation.dto.EvaluationHistorySummary;
import com.campushub.evaluation.dto.EvaluationSubmitResult;
import com.campushub.evaluation.dto.PickupEvaluationItem;
import com.campushub.evaluation.dto.RatingCounts;
import com.campushub.evaluation.dto.RatingRoleSummary;
import com.campushub.evaluation.dto.RatingSummary;
import com.campushub.evaluation.dto.ReceivedEvaluationDetail;
import com.campushub.evaluation.entity.Evaluation;
import com.campushub.evaluation.enums.EvaluationEligibilityReason;
import com.campushub.evaluation.enums.RatingLevel;
import com.campushub.evaluation.mapper.EvaluationMapper;
import com.campushub.evaluation.service.EvaluationService;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.service.NotificationService;
import com.campushub.pickup.dto.PickupEvaluationContext;
import com.campushub.pickup.enums.PickupParticipantRole;
import com.campushub.pickup.enums.PickupStatus;
import com.campushub.pickup.service.PickupService;
import com.campushub.user.dto.UserBrief;
import com.campushub.user.dto.UserSummary;
import com.campushub.user.service.UserService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link EvaluationService} 实现。
 *
 * <p>唯一约束 {@code (pickup_id, reviewer_id)} 保证同一服务中同一评价者只评一次，
 * 应用层先 {@code selectCount} 预检 + 兜底 {@link DuplicateKeyException}（并发下两请求同时通过预检时）。
 *
 * <p>被评价人不信任前端传入：由 {@link PickupService#queryPickupEvaluationContext} 取发布方/接单方/状态，
 * 据当前用户推导（我是发布方→评接单方，反之亦然）。数据库按角色汇总评价等级计数，业务层计算好评率。
 */
@Service
@RequiredArgsConstructor
public class EvaluationServiceImpl implements EvaluationService {


    private final EvaluationMapper evaluationMapper;
    private final PickupService pickupService;
    private final UserService userService;
    private final NotificationService notificationService;

    // ---------------- 评价资格 ----------------

    @Override
    public ReceivedEvaluationDetail receivedEvaluationById(Long userId, Long evaluationId) {
        var record = evaluationMapper.selectById(evaluationId);
        if (record == null || !userId.equals(record.getRevieweeId())) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return ReceivedEvaluationDetail.from(record, loadUserSummary(record.getReviewerId()));
    }

    @Override
    public EvaluationEligibility queryEvaluationEligibility(Long pickupId, Long currentUserId) {
        PickupEvaluationContext ctx = pickupService.queryPickupEvaluationContext(pickupId);

        PickupParticipantRole role = resolveParticipantRole(ctx, currentUserId);
        if (role == null) {
            return ineligible(EvaluationEligibilityReason.NOT_PARTICIPANT);
        }
        if (ctx.getStatus() != PickupStatus.COMPLETED) {
            return ineligible(EvaluationEligibilityReason.NOT_COMPLETED);
        }
        if (alreadyEvaluated(pickupId, currentUserId)) {
            return ineligible(EvaluationEligibilityReason.ALREADY_EVALUATED);
        }

        return EvaluationEligibility.builder()
                .canEvaluate(true)
                .reviewee(loadUserSummary(revieweeId(ctx, role)))
                .reason(null)
                .build();
    }

    // ---------------- 提交评价 ----------------

    @Override
    @Transactional
    public EvaluationSubmitResult submitEvaluation(Long pickupId, Long currentUserId,
                                                   EvaluationCreateRequest request) {
        PickupEvaluationContext ctx = pickupService.queryPickupEvaluationContext(pickupId);

        // 推导被评价人与其在本服务中的角色（我评对手方）。
        PickupParticipantRole role = resolveParticipantRole(ctx, currentUserId);
        if (role == null) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED, "非该代取服务的参与者，不能评价");
        }
        if (ctx.getStatus() != PickupStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.PICKUP_NOT_COMPLETED);
        }
        if (alreadyEvaluated(pickupId, currentUserId)) {
            throw new BusinessException(ErrorCode.ALREADY_EVALUATED);
        }

        // 被评价人是发布方还是接单方，决定其角色统计口径。
        PickupParticipantRole revieweeRole = role == PickupParticipantRole.PUBLISHER
                ? PickupParticipantRole.ACCEPTOR
                : PickupParticipantRole.PUBLISHER;
        Long revieweeId = revieweeId(ctx, role);

        Evaluation evaluation = new Evaluation();
        evaluation.setPickupId(pickupId);
        evaluation.setReviewerId(currentUserId);
        evaluation.setRevieweeId(revieweeId);
        evaluation.setRevieweeRole(revieweeRole);
        evaluation.setRatingLevel(request.getRatingLevel());
        if (TextRules.hasContent(request.getContent())) {
            evaluation.setContent(request.getContent());
        } else if (request.getRatingLevel() == RatingLevel.BAD) {
            throw new FieldValidationException("content", "差评必须填写评价内容");
        }
        try {
            evaluationMapper.insert(evaluation);
        } catch (DuplicateKeyException ex) {
            // 并发下两请求同时通过预检；唯一约束兜底，归同一 409。
            throw new BusinessException(ErrorCode.ALREADY_EVALUATED);
        }

        notificationService.createNotice(revieweeId, NotificationType.EVALUATION,
                "收到一条新评价", "您在一次代取服务中收到了新的评价。",
                BusinessType.EVALUATION, evaluation.getId());

        return EvaluationSubmitResult.builder().evaluationId(evaluation.getId()).build();
    }

    // ---------------- 好评率摘要 ----------------

    @Override
    public RatingSummary queryUserRatingSummary(Long userId) {
        List<RatingCounts> counts = evaluationMapper.selectReceivedRatingCounts(userId);

        return RatingSummary.builder()
                .userId(userId)
                .publisherRoleSummary(summarize(counts, PickupParticipantRole.PUBLISHER))
                .acceptorRoleSummary(summarize(counts, PickupParticipantRole.ACCEPTOR))
                .build();
    }

    // ---------------- 收到的评价列表 ----------------

    @Override
    public PageResult<EvaluationHistorySummary> queryUserEvaluations(Long userId, PageQuery pageQuery) {
        Page<Evaluation> page = evaluationMapper.selectReceivedPage(pageQuery.toMpPage(), userId);
        List<EvaluationHistorySummary> list = page.getRecords().stream()
                .map(EvaluationHistorySummary::from)
                .toList();
        return PageResult.of(page, list);
    }

    @Override
    public ReceivedEvaluationDetail queryReceivedEvaluation(Long pickupId, Long currentUserId) {
        Evaluation evaluation = evaluationMapper.selectReceivedForPickup(pickupId, currentUserId);
        if (evaluation == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "未找到该代取服务中您收到的评价");
        }
        return ReceivedEvaluationDetail.from(evaluation, loadUserSummary(evaluation.getReviewerId()));
    }

    @Override
    public List<PickupEvaluationItem> queryPickupEvaluations(Long pickupId, Long currentUserId) {
        PickupEvaluationContext ctx = pickupService.queryPickupEvaluationContext(pickupId);
        // 仅服务参与者可见双方互评（含评价者身份与完整内容）：与 submit/eligibility 同一参与者推导范式。
        if (resolveParticipantRole(ctx, currentUserId) == null) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
        List<Evaluation> evaluations = evaluationMapper.selectForPickup(pickupId);
        if (evaluations.isEmpty()) {
            return List.of();
        }

        Set<Long> userIds = evaluations.stream()
                .flatMap(e -> List.of(e.getReviewerId(), e.getRevieweeId()).stream())
                .collect(Collectors.toSet());
        Map<Long, UserSummary> userMap = userService.getUserBriefs(List.copyOf(userIds)).stream()
                .map(EvaluationServiceImpl::toUserSummary)
                .collect(Collectors.toMap(UserSummary::getUserId, Function.identity()));

        return evaluations.stream()
                .map(e -> PickupEvaluationItem.from(
                        e,
                        userMap.getOrDefault(e.getReviewerId(), fallbackUserSummary(e.getReviewerId())),
                        userMap.getOrDefault(e.getRevieweeId(), fallbackUserSummary(e.getRevieweeId())),
                        resolveParticipantRole(ctx, e.getReviewerId())))
                .toList();
    }

    // ---------------- 私有辅助 ----------------

    private Long revieweeId(PickupEvaluationContext ctx, PickupParticipantRole role) {
        return role == PickupParticipantRole.PUBLISHER ? ctx.getAcceptorId() : ctx.getPublisherId();
    }

    private boolean alreadyEvaluated(Long pickupId, Long reviewerId) {
        Long count = evaluationMapper.countByReviewer(pickupId, reviewerId);
        return count != null && count > 0;
    }

    private EvaluationEligibility ineligible(EvaluationEligibilityReason reason) {
        return EvaluationEligibility.builder()
                .canEvaluate(false)
                .reviewee(null)
                .reason(reason)
                .build();
    }

    private UserSummary loadUserSummary(Long userId) {
        return userService.getUserBriefs(List.of(userId)).stream().findFirst()
                .map(EvaluationServiceImpl::toUserSummary)
                .orElseGet(() -> fallbackUserSummary(userId));
    }

    /** UserBrief → 评价展示用的 UserSummary（只取 userId/nickname）。 */
    private static UserSummary toUserSummary(UserBrief brief) {
        return UserSummary.builder()
                .userId(brief.getUserId())
                .nickname(brief.getNickname())
                .build();
    }

    /** 查不到用户时的兜底（仅带 userId）。 */
    private static UserSummary fallbackUserSummary(Long userId) {
        return UserSummary.builder().userId(userId).build();
    }

    private PickupParticipantRole resolveParticipantRole(PickupEvaluationContext ctx, Long userId) {
        if (userId != null && userId.equals(ctx.getPublisherId())) {
            return PickupParticipantRole.PUBLISHER;
        }
        if (userId != null && userId.equals(ctx.getAcceptorId())) {
            return PickupParticipantRole.ACCEPTOR;
        }
        return null;
    }

    private RatingRoleSummary summarize(List<RatingCounts> counts, PickupParticipantRole role) {
        RatingCounts count = counts.stream().filter(item -> item.role() == role).findFirst()
                .orElse(new RatingCounts(role, 0, 0, 0));
        int total = count.positiveCount() + count.neutralCount() + count.negativeCount();
        double positiveRate = total == 0 ? 0.0 : (double) count.positiveCount() / total;
        return RatingRoleSummary.builder()
                .revieweeRoleInBusiness(role)
                .positiveCount(count.positiveCount())
                .neutralCount(count.neutralCount())
                .negativeCount(count.negativeCount())
                .totalCount(total)
                .positiveRate(positiveRate)
                .build();
    }
}
