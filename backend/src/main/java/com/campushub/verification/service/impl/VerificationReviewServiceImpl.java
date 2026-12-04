package com.campushub.verification.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.campushub.common.enums.BusinessType;
import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.common.error.FieldValidationException;
import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.common.validation.TextRules;
import com.campushub.file.dto.StoredFileContent;
import com.campushub.file.enums.FileUsage;
import com.campushub.file.service.FileStorageService;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.service.NotificationService;
import com.campushub.point.service.PointService;
import com.campushub.user.dto.UserBrief;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.service.UserService;
import com.campushub.verification.dto.AdminHandleRequest;
import com.campushub.verification.dto.MyVerificationReview;
import com.campushub.verification.dto.VerificationReviewSummary;
import com.campushub.verification.dto.VerificationSubmitResponse;
import com.campushub.verification.entity.VerificationReview;
import com.campushub.verification.enums.AdminHandleResult;
import com.campushub.verification.enums.ReviewStatus;
import com.campushub.verification.mapper.VerificationReviewMapper;
import com.campushub.verification.service.VerificationReviewService;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 实名认证审核服务实现：编排提交与审核流转。
 *
 * <p>verification_reviews 记录归本服务读写；用户认证状态变更委托 {@link UserService}
 * 的状态变更原语完成（依赖方向单向：本服务 → UserService，无循环依赖）。
 */
@Service
@RequiredArgsConstructor
public class VerificationReviewServiceImpl implements VerificationReviewService {

    private final VerificationReviewMapper verificationReviewMapper;
    private final UserService userService;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;
    private final PointService pointService;

    @Override
    public MyVerificationReview myVerificationReview(Long userId, Long reviewId) {
        var record = verificationReviewMapper.selectById(reviewId);
        if (record == null || !userId.equals(record.getUserId())) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return MyVerificationReview.from(record);
    }

    @Override
    @Transactional
    public VerificationSubmitResponse submitVerification(Long userId, String studentId, String realName,
                                                         MultipartFile verificationImage) {
        String normalizedStudentId = studentId == null ? null : studentId.trim();

        // 已有待审核申请则拒绝重复提交（review 记录归本模块）
        Long pendingCount = verificationReviewMapper.countPending(userId);
        if (pendingCount != null && pendingCount > 0) {
            throw new BusinessException(ErrorCode.VERIFICATION_SUBMISSION_NOT_ALLOWED);
        }
        // 学号唯一性预检（用户表查询经 UserService）
        if (userService.isStudentIdCertified(normalizedStudentId, userId)) {
            throw new BusinessException(ErrorCode.STUDENT_ID_ALREADY_VERIFIED);
        }

        // 先占用用户认证状态，再插入引用用户的材料与审核记录。
        userService.markVerificationSubmitted(userId);
        Long materialFileId = fileStorageService.uploadImage(
                verificationImage, userId, FileUsage.VERIFICATION_MATERIAL);

        VerificationReview review = new VerificationReview();
        review.setUserId(userId);
        review.setMaterialFileId(materialFileId);
        review.setSubmittedStudentId(normalizedStudentId);
        review.setSubmittedRealName(realName);
        review.setStatus(ReviewStatus.PENDING);
        verificationReviewMapper.insert(review);

        notificationService.createNotice(userId, NotificationType.VERIFICATION,
                "实名认证已提交", "您的实名认证申请已提交，请等待管理员审核。", BusinessType.VERIFICATION_REVIEW, review.getId());
        return new VerificationSubmitResponse(AuthStatus.REVIEWING);
    }

    @Override
    public PageResult<VerificationReviewSummary> queryReviews(ReviewStatus status, PageQuery pageQuery) {
        IPage<VerificationReview> page = verificationReviewMapper.selectReviewPage(pageQuery.toMpPage(), status);
        Map<Long, UserBrief> users = loadUsers(page.getRecords());
        List<VerificationReviewSummary> list = page.getRecords().stream()
                .map(review -> toSummary(review, users.get(review.getUserId())))
                .toList();
        return PageResult.of(page, list);
    }

    @Override
    @Transactional
    public void handleReview(Long adminId, Long reviewId, AdminHandleRequest request) {
        VerificationReview review = requireReview(reviewId);
        if (!review.isPending()) {
            throw new BusinessException(ErrorCode.VERIFICATION_REVIEW_ALREADY_HANDLED);
        }
        if (request.getResult() == AdminHandleResult.APPROVE) {
            approve(review, adminId);
        } else {
            reject(review, adminId, request.getReason());
        }
    }

    @Override
    public StoredFileContent loadReviewImage(Long reviewId) {
        VerificationReview review = requireReview(reviewId);
        return fileStorageService.loadFile(review.getMaterialFileId());
    }

    private void approve(VerificationReview review, Long adminId) {
        review.markApproved(adminId);
        updatePendingReview(review);
        userService.markVerificationApproved(review.getUserId(),
                review.getSubmittedStudentId(), review.getSubmittedRealName());
        // 认证通过赠送初始积分（每学号一次：审核通过本身每学号唯一，故此处一次性赠送）。
        pointService.grantInitialPoints(review.getUserId());
        notificationService.createNotice(review.getUserId(), NotificationType.VERIFICATION,
                "实名认证已通过", "您的实名认证申请已通过审核，现在可以发布和接单代取服务。",
                BusinessType.VERIFICATION_REVIEW, review.getId());
    }

    private void reject(VerificationReview review, Long adminId, String reason) {
        if (!TextRules.hasContent(reason)) {
            throw new FieldValidationException("reason", "驳回时必须填写驳回原因");
        }
        review.markRejected(adminId, reason);
        updatePendingReview(review);
        userService.markVerificationRejected(review.getUserId());
        notificationService.createNotice(review.getUserId(), NotificationType.VERIFICATION,
                "实名认证未通过", "您的实名认证申请未通过审核，原因：" + reason + "。可修改后重新提交。",
                BusinessType.VERIFICATION_REVIEW, review.getId());
    }

    private void updatePendingReview(VerificationReview review) {
        int affected = verificationReviewMapper.updatePendingReview(review);
        if (affected != 1) {
            throw new BusinessException(ErrorCode.VERIFICATION_REVIEW_ALREADY_HANDLED);
        }
    }

    private VerificationReview requireReview(Long reviewId) {
        VerificationReview review = verificationReviewMapper.selectById(reviewId);
        if (review == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "审核记录不存在");
        }
        return review;
    }

    private Map<Long, UserBrief> loadUsers(List<VerificationReview> reviews) {
        List<Long> userIds = reviews.stream()
                .map(VerificationReview::getUserId)
                .distinct()
                .toList();
        return userService.getUserBriefs(userIds).stream()
                .collect(Collectors.toMap(UserBrief::getUserId, Function.identity()));
    }

    private VerificationReviewSummary toSummary(VerificationReview review, UserBrief user) {
        return VerificationReviewSummary.builder()
                .id(review.getId())
                .userId(review.getUserId())
                .username(user == null ? null : user.getUsername())
                .nickname(user == null ? null : user.getNickname())
                .studentId(review.getSubmittedStudentId())
                .realName(review.getSubmittedRealName())
                .status(review.getStatus())
                .rejectReason(review.getRejectReason())
                .reviewerId(review.getReviewerId())
                .createdAt(review.getCreatedAt())
                .reviewedAt(review.getReviewedAt())
                .build();
    }
}
