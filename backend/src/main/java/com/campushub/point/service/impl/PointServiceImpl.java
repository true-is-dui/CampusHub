package com.campushub.point.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.point.dto.CheckInResult;
import com.campushub.point.dto.PointTransactionItem;
import com.campushub.point.entity.PointTransaction;
import com.campushub.point.enums.PointTransactionType;
import com.campushub.point.mapper.PointAccountMapper;
import com.campushub.point.mapper.PointCheckInMapper;
import com.campushub.point.mapper.PointTransactionMapper;
import com.campushub.point.service.PointService;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PointServiceImpl implements PointService {

    /** 实名认证通过赠送积分（当前 MVP）。 */
    private static final long INITIAL_POINTS = 100L;
    /** 每日签到赠送积分（当前 MVP）。 */
    private static final int CHECK_IN_POINTS = 5;

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final PointAccountMapper accountMapper;
    private final PointCheckInMapper checkInMapper;
    private final PointTransactionMapper pointTransactionMapper;

    @Override
    public PointTransactionItem pointTransaction(Long userId, Long transactionId) {
        var record = pointTransactionMapper.selectById(transactionId);
        if (record == null || !userId.equals(record.getUserId())) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return PointTransactionItem.from(record);
    }

    @Override
    @Transactional
    public void openAccount(Long userId) {
        accountMapper.create(userId);
    }

    @Override
    @Transactional
    public void grantInitialPoints(Long userId) {
        postChange(userId, PointTransactionType.EARN_VERIFICATION, INITIAL_POINTS, null);
    }

    @Override
    @Transactional
    public CheckInResult checkIn(Long userId) {
        LocalDateTime checkedInAt = LocalDateTime.now(BUSINESS_ZONE).withNano(0);
        // 先取得账户排他锁，再插入引用该账户的签到记录；重复签到时一同回滚。
        long balanceAfter = changeBalance(userId, CHECK_IN_POINTS);
        try {
            checkInMapper.insert(userId, checkedInAt.toLocalDate());
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.ALREADY_CHECKED_IN_TODAY);
        }
        writeTransaction(userId, PointTransactionType.EARN_CHECK_IN, CHECK_IN_POINTS, balanceAfter, null, checkedInAt);
        return CheckInResult.builder()
                .earnedPoints(CHECK_IN_POINTS)
                .pointBalance(balanceAfter)
                .build();
    }

    @Override
    public long getBalance(Long userId) {
        Long balance = accountMapper.selectBalance(userId);
        if (balance == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "积分账户不存在");
        }
        return balance;
    }

    @Override
    @Transactional
    public void spendForPublish(Long userId, long amount, Long pickupId) {
        postChange(userId, PointTransactionType.SPEND_PUBLISH, -amount, pickupId);
    }

    @Override
    @Transactional
    public void refundForCancel(Long userId, long amount, Long pickupId) {
        postChange(userId, PointTransactionType.REFUND_CANCEL, amount, pickupId);
    }

    @Override
    @Transactional
    public Long creditOnComplete(Long receiverId, long amount, Long pickupId) {
        return postChange(receiverId, PointTransactionType.INCOME_COMPLETE, amount, pickupId);
    }

    @Override
    public PageResult<PointTransactionItem> queryTransactions(Long userId, PointTransactionType type,
                                                              PageQuery pageQuery) {
        Page<PointTransaction> page = pointTransactionMapper.selectUserPage(
                pageQuery.toMpPage(), userId, type);
        List<PointTransactionItem> list = page.getRecords().stream()
                .map(PointTransactionItem::from)
                .toList();
        return PageResult.of(page, list);
    }

    private Long postChange(Long userId, PointTransactionType type, long amount, Long pickupId) {
        long balanceAfter = changeBalance(userId, amount);
        return writeTransaction(userId, type, amount, balanceAfter, pickupId, null);
    }

    private long changeBalance(Long userId, long amount) {
        int affected = accountMapper.addToBalance(userId, amount);
        long balanceAfter = getBalance(userId);
        if (affected == 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_POINTS);
        }
        return balanceAfter;
    }

    private Long writeTransaction(Long userId, PointTransactionType type, long amount, long balanceAfter,
                                  Long pickupId, LocalDateTime occurredAt) {
        PointTransaction tx = new PointTransaction();
        tx.setUserId(userId);
        tx.setType(type);
        tx.setAmount(amount);
        tx.setBalanceAfter(balanceAfter);
        tx.setRelatedPickupId(pickupId);
        tx.setCreatedAt(occurredAt);
        pointTransactionMapper.insert(tx);
        return tx.getId();
    }
}
