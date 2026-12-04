package com.campushub.evaluation.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.common.enums.BusinessType;
import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.evaluation.dto.EvaluationCreateRequest;
import com.campushub.evaluation.dto.EvaluationEligibility;
import com.campushub.evaluation.dto.EvaluationSubmitResult;
import com.campushub.evaluation.dto.PickupEvaluationItem;
import com.campushub.evaluation.dto.RatingCounts;
import com.campushub.evaluation.dto.RatingSummary;
import com.campushub.evaluation.dto.ReceivedEvaluationDetail;
import com.campushub.evaluation.entity.Evaluation;
import com.campushub.evaluation.enums.EvaluationEligibilityReason;
import com.campushub.evaluation.enums.RatingLevel;
import com.campushub.evaluation.mapper.EvaluationMapper;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.service.NotificationService;
import com.campushub.pickup.dto.PickupEvaluationContext;
import com.campushub.pickup.enums.PickupParticipantRole;
import com.campushub.pickup.enums.PickupStatus;
import com.campushub.pickup.service.PickupService;
import com.campushub.user.dto.UserBrief;
import com.campushub.user.service.UserService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link EvaluationServiceImpl} 单元测试：mock mapper / PickupService / UserService / NotificationService，
 * 验证评价资格分支、提交校验（参与者 / 已完成 / 重复）、被评价人推导、唯一约束兜底与好评率聚合，
 * 不连数据库。
 *
 * <p>约定：发布方 = 7L，接单方 = 8L，pickupId = 5L；COMPLETED 状态为可评价基线。
 */
@ExtendWith(MockitoExtension.class)
class EvaluationServiceImplTest {

    @Mock
    private EvaluationMapper evaluationMapper;
    @Mock
    private PickupService pickupService;
    @Mock
    private UserService userService;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private EvaluationServiceImpl evaluationService;

    private PickupEvaluationContext completedCtx() {
        return PickupEvaluationContext.builder()
                .pickupId(5L).publisherId(7L).acceptorId(8L)
                .status(PickupStatus.COMPLETED).build();
    }

    // ---------------- 评价资格 ----------------

    @Test
    void eligibility_publisher_canEvaluateAcceptor() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());
        when(evaluationMapper.countByReviewer(any(), any())).thenReturn(0L);
        when(userService.getUserBriefs(any())).thenReturn(List.of(
                UserBrief.builder().userId(8L).username("acc").nickname("接单侠").build()));

        EvaluationEligibility result = evaluationService.queryEvaluationEligibility(5L, 7L);

        assertThat(result.isCanEvaluate()).isTrue();
        assertThat(result.getReason()).isNull();
        assertThat(result.getReviewee().getUserId()).isEqualTo(8L);
        assertThat(result.getReviewee().getNickname()).isEqualTo("接单侠");
    }

    @Test
    void eligibility_nonParticipant_returnsNotParticipant() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());

        EvaluationEligibility result = evaluationService.queryEvaluationEligibility(5L, 99L);

        assertThat(result.isCanEvaluate()).isFalse();
        assertThat(result.getReason()).isEqualTo(EvaluationEligibilityReason.NOT_PARTICIPANT);
        assertThat(result.getReviewee()).isNull();
    }

    @Test
    void eligibility_notCompleted_returnsNotCompleted() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(
                PickupEvaluationContext.builder()
                        .pickupId(5L).publisherId(7L).acceptorId(8L)
                        .status(PickupStatus.IN_PROGRESS).build());

        EvaluationEligibility result = evaluationService.queryEvaluationEligibility(5L, 7L);

        assertThat(result.isCanEvaluate()).isFalse();
        assertThat(result.getReason()).isEqualTo(EvaluationEligibilityReason.NOT_COMPLETED);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = PickupStatus.class, names = {"WAITING_ACCEPT", "CANCELLED"})
    void publisherWithoutAcceptorIsAParticipantOfAnUnfinishedPickup(PickupStatus status) {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(PickupEvaluationContext.builder()
                .pickupId(5L).publisherId(7L).status(status).build());
        assertThat(evaluationService.queryEvaluationEligibility(5L, 7L).getReason())
                .isEqualTo(EvaluationEligibilityReason.NOT_COMPLETED);
        assertThatThrownBy(() -> evaluationService.submitEvaluation(5L, 7L, new EvaluationCreateRequest()))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.PICKUP_NOT_COMPLETED);
    }

    @Test
    void eligibility_alreadyEvaluated_returnsAlreadyEvaluated() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());
        when(evaluationMapper.countByReviewer(any(), any())).thenReturn(1L);

        EvaluationEligibility result = evaluationService.queryEvaluationEligibility(5L, 7L);

        assertThat(result.isCanEvaluate()).isFalse();
        assertThat(result.getReason()).isEqualTo(EvaluationEligibilityReason.ALREADY_EVALUATED);
    }

    // ---------------- 提交评价 ----------------

    @Test
    void submit_publisherRatesAcceptor_insertsAndNotifies() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());
        when(evaluationMapper.countByReviewer(any(), any())).thenReturn(0L);

        EvaluationCreateRequest req = new EvaluationCreateRequest();
        req.setRatingLevel(RatingLevel.GOOD);
        req.setContent("很快很靠谱");
        when(evaluationMapper.insert(any(Evaluation.class))).thenAnswer(call -> {
            call.<Evaluation>getArgument(0).setId(31L);
            return 1;
        });

        EvaluationSubmitResult result = evaluationService.submitEvaluation(5L, 7L, req);

        ArgumentCaptor<Evaluation> captor = ArgumentCaptor.forClass(Evaluation.class);
        verify(evaluationMapper).insert(captor.capture());
        Evaluation saved = captor.getValue();
        // 发布方(7L)评接单方(8L)，被评价角色应为 ACCEPTOR。
        assertThat(saved.getReviewerId()).isEqualTo(7L);
        assertThat(saved.getRevieweeId()).isEqualTo(8L);
        assertThat(saved.getRevieweeRole()).isEqualTo(PickupParticipantRole.ACCEPTOR);
        assertThat(saved.getPickupId()).isEqualTo(5L);
        assertThat(saved.getRatingLevel()).isEqualTo(RatingLevel.GOOD);
        // 通知被评价人(8L)，类型 EVALUATION。
        verify(notificationService).createNotice(eq(8L), eq(NotificationType.EVALUATION),
                any(), any(), eq(BusinessType.EVALUATION), eq(31L));
        assertThat(result).isNotNull();
    }

    @Test
    void submit_acceptorRatesPublisher_revieweeRoleIsPublisher() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());
        when(evaluationMapper.countByReviewer(any(), any())).thenReturn(0L);

        EvaluationCreateRequest req = new EvaluationCreateRequest();
        req.setRatingLevel(RatingLevel.GOOD);

        evaluationService.submitEvaluation(5L, 8L, req);

        ArgumentCaptor<Evaluation> captor = ArgumentCaptor.forClass(Evaluation.class);
        verify(evaluationMapper).insert(captor.capture());
        // 接单方(8L)评发布方(7L)，被评价角色应为 PUBLISHER。
        assertThat(captor.getValue().getRevieweeId()).isEqualTo(7L);
        assertThat(captor.getValue().getRevieweeRole()).isEqualTo(PickupParticipantRole.PUBLISHER);
    }

    @Test
    void submit_nonParticipant_throws403() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());

        EvaluationCreateRequest req = new EvaluationCreateRequest();
        req.setRatingLevel(RatingLevel.GOOD);

        assertThatThrownBy(() -> evaluationService.submitEvaluation(5L, 99L, req))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ACCESS_DENIED);
        verify(evaluationMapper, never()).insert(any(Evaluation.class));
    }

    @Test
    void submit_notCompleted_throws409() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(
                PickupEvaluationContext.builder()
                        .pickupId(5L).publisherId(7L).acceptorId(8L)
                        .status(PickupStatus.IN_PROGRESS).build());

        EvaluationCreateRequest req = new EvaluationCreateRequest();
        req.setRatingLevel(RatingLevel.GOOD);

        assertThatThrownBy(() -> evaluationService.submitEvaluation(5L, 7L, req))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PICKUP_NOT_COMPLETED);
        verify(evaluationMapper, never()).insert(any(Evaluation.class));
    }

    @Test
    void submit_alreadyEvaluated_throws409_byPrecheck() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());
        when(evaluationMapper.countByReviewer(any(), any())).thenReturn(1L);

        EvaluationCreateRequest req = new EvaluationCreateRequest();
        req.setRatingLevel(RatingLevel.GOOD);

        assertThatThrownBy(() -> evaluationService.submitEvaluation(5L, 7L, req))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_EVALUATED);
        verify(evaluationMapper, never()).insert(any(Evaluation.class));
    }

    @Test
    void submit_duplicateKeyRace_throws409() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());
        when(evaluationMapper.countByReviewer(any(), any())).thenReturn(0L);
        // 预检通过但并发插入撞唯一约束，兜底翻译为 409。
        when(evaluationMapper.insert(any(Evaluation.class)))
                .thenThrow(new DuplicateKeyException("uk_evaluations_once"));

        EvaluationCreateRequest req = new EvaluationCreateRequest();
        req.setRatingLevel(RatingLevel.GOOD);

        assertThatThrownBy(() -> evaluationService.submitEvaluation(5L, 7L, req))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_EVALUATED);
        verify(notificationService, never()).createNotice(any(), any(), any(), any(), any(), any());
    }

    // ---------------- 好评率聚合 ----------------

    @Test
    void ratingSummary_calculatesRatesFromRoleCounts() {
        // 用户 9L：作为接单方收到 2 好评 + 1 差评；作为发布方收到 1 中评。
        when(evaluationMapper.selectReceivedRatingCounts(9L)).thenReturn(List.of(
                new RatingCounts(PickupParticipantRole.ACCEPTOR, 2, 0, 1),
                new RatingCounts(PickupParticipantRole.PUBLISHER, 0, 1, 0)));

        RatingSummary summary = evaluationService.queryUserRatingSummary(9L);

        assertThat(summary.getUserId()).isEqualTo(9L);
        assertThat(summary.getAcceptorRoleSummary().getTotalCount()).isEqualTo(3);
        assertThat(summary.getAcceptorRoleSummary().getPositiveCount()).isEqualTo(2);
        assertThat(summary.getAcceptorRoleSummary().getNegativeCount()).isEqualTo(1);
        assertThat(summary.getAcceptorRoleSummary().getPositiveRate())
                .isEqualTo(2.0 / 3.0);
        assertThat(summary.getPublisherRoleSummary().getTotalCount()).isEqualTo(1);
        assertThat(summary.getPublisherRoleSummary().getNeutralCount()).isEqualTo(1);
        assertThat(summary.getPublisherRoleSummary().getPositiveRate()).isEqualTo(0.0);
    }

    @Test
    void ratingSummary_noEvaluations_zeroRate() {
        when(evaluationMapper.selectReceivedRatingCounts(9L)).thenReturn(List.of());

        RatingSummary summary = evaluationService.queryUserRatingSummary(9L);

        assertThat(summary.getPublisherRoleSummary().getTotalCount()).isZero();
        assertThat(summary.getPublisherRoleSummary().getPositiveRate()).isEqualTo(0.0);
        assertThat(summary.getAcceptorRoleSummary().getTotalCount()).isZero();
    }

    // ---------------- 收到的评价详情 ----------------

    @Test
    void receivedEvaluation_returnsEvaluationForCurrentReviewee() {
        Evaluation received = new Evaluation();
        received.setId(12L);
        received.setPickupId(5L);
        received.setReviewerId(8L);
        received.setRevieweeId(7L);
        received.setRevieweeRole(PickupParticipantRole.PUBLISHER);
        received.setRatingLevel(RatingLevel.GOOD);
        received.setContent("沟通很清楚");
        when(evaluationMapper.selectReceivedForPickup(any(), any())).thenReturn(received);
        when(userService.getUserBriefs(any())).thenReturn(List.of(
                UserBrief.builder().userId(8L).username("acc").nickname("接单侠").build()));

        ReceivedEvaluationDetail result = evaluationService.queryReceivedEvaluation(5L, 7L);

        assertThat(result.getEvaluationId()).isEqualTo(12L);
        assertThat(result.getReviewer().getUserId()).isEqualTo(8L);
        assertThat(result.getReviewer().getNickname()).isEqualTo("接单侠");
        assertThat(result.getRevieweeRoleInBusiness()).isEqualTo(PickupParticipantRole.PUBLISHER);
        assertThat(result.getRatingLevel()).isEqualTo(RatingLevel.GOOD);
        assertThat(result.getContent()).isEqualTo("沟通很清楚");
    }

    @Test
    void receivedEvaluation_missing_throws404() {
        when(evaluationMapper.selectReceivedForPickup(any(), any())).thenReturn(null);

        assertThatThrownBy(() -> evaluationService.queryReceivedEvaluation(5L, 7L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void pickupEvaluations_returnsBothSidesWithRoles() {
        Evaluation publisherRatesAcceptor = new Evaluation();
        publisherRatesAcceptor.setId(12L);
        publisherRatesAcceptor.setReviewerId(7L);
        publisherRatesAcceptor.setRevieweeId(8L);
        publisherRatesAcceptor.setRevieweeRole(PickupParticipantRole.ACCEPTOR);
        publisherRatesAcceptor.setRatingLevel(RatingLevel.GOOD);
        publisherRatesAcceptor.setContent("很快");

        Evaluation acceptorRatesPublisher = new Evaluation();
        acceptorRatesPublisher.setId(13L);
        acceptorRatesPublisher.setReviewerId(8L);
        acceptorRatesPublisher.setRevieweeId(7L);
        acceptorRatesPublisher.setRevieweeRole(PickupParticipantRole.PUBLISHER);
        acceptorRatesPublisher.setRatingLevel(RatingLevel.NEUTRAL);
        acceptorRatesPublisher.setContent("沟通正常");

        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());
        when(evaluationMapper.selectForPickup(any())).thenReturn(List.of(publisherRatesAcceptor, acceptorRatesPublisher));
        when(userService.getUserBriefs(any())).thenReturn(List.of(
                UserBrief.builder().userId(7L).username("pub").nickname("发布侠").build(),
                UserBrief.builder().userId(8L).username("acc").nickname("接单侠").build()));

        List<PickupEvaluationItem> result = evaluationService.queryPickupEvaluations(5L, 7L);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getReviewer().getNickname()).isEqualTo("发布侠");
        assertThat(result.get(0).getReviewerRoleInBusiness()).isEqualTo(PickupParticipantRole.PUBLISHER);
        assertThat(result.get(0).getReviewee().getNickname()).isEqualTo("接单侠");
        assertThat(result.get(0).getRevieweeRoleInBusiness()).isEqualTo(PickupParticipantRole.ACCEPTOR);
        assertThat(result.get(1).getReviewerRoleInBusiness()).isEqualTo(PickupParticipantRole.ACCEPTOR);
        assertThat(result.get(1).getRevieweeRoleInBusiness()).isEqualTo(PickupParticipantRole.PUBLISHER);
    }

    @Test
    void pickupEvaluations_nonParticipant_throws403() {
        when(pickupService.queryPickupEvaluationContext(5L)).thenReturn(completedCtx());

        // 当前用户既非发布方(7) 也非接单方(8)，不得查看含评价者身份与全文的双方互评。
        assertThatThrownBy(() -> evaluationService.queryPickupEvaluations(5L, 99L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ACCESS_DENIED);
    }

}
