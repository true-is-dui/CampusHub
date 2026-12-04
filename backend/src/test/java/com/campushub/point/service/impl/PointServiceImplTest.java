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
import java.time.LocalDate;
import java.time.LocalDateTime;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PointServiceImplTest {

    @Mock
    private PointAccountMapper accountMapper;
    @Mock
    private PointCheckInMapper checkInMapper;
    @Mock
    private PointTransactionMapper pointTransactionMapper;

    @InjectMocks
    private PointServiceImpl pointService;

    @Test
    void grantInitialPoints_adds100_writesVerificationTx() {
        mockBalanceChange(7L, 100L, 100L);

        pointService.grantInitialPoints(7L);

        PointTransaction tx = captureTx();
        assertThat(tx.getType()).isEqualTo(PointTransactionType.EARN_VERIFICATION);
        assertThat(tx.getAmount()).isEqualTo(100L);
        assertThat(tx.getBalanceAfter()).isEqualTo(100L);
        assertThat(tx.getRelatedPickupId()).isNull();
    }

    @Test
    void checkIn_firstToday_adds5_andReturnsResult() {
        mockBalanceChange(7L, 5L, 15L);

        CheckInResult result = pointService.checkIn(7L);

        assertThat(result.getEarnedPoints()).isEqualTo(5);
        assertThat(result.getPointBalance()).isEqualTo(15L);
        PointTransaction tx = captureTx();
        assertThat(tx.getType()).isEqualTo(PointTransactionType.EARN_CHECK_IN);
        assertThat(tx.getBalanceAfter()).isEqualTo(15L);
    }

    @Test
    void checkIn_alreadyToday_throws409_noTx() {
        mockBalanceChange(7L, 5L, 15L);
        doThrow(new DuplicateKeyException("duplicate check-in")).when(checkInMapper).insert(eq(7L), any(LocalDate.class));

        assertThatThrownBy(() -> pointService.checkIn(7L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ALREADY_CHECKED_IN_TODAY);
        verify(pointTransactionMapper, never()).insert(any(PointTransaction.class));
    }

    @Test
    void getBalance_readsAccount() {
        when(accountMapper.selectBalance(7L)).thenReturn(42L);

        assertThat(pointService.getBalance(7L)).isEqualTo(42L);
    }

    @Test
    void spendForPublish_sufficient_deductsAndWritesNegativeTx() {
        mockBalanceChange(2L, -10L, 40L);

        pointService.spendForPublish(2L, 10L, 100L);

        PointTransaction tx = captureTx();
        assertThat(tx.getType()).isEqualTo(PointTransactionType.SPEND_PUBLISH);
        assertThat(tx.getAmount()).isEqualTo(-10L);
        assertThat(tx.getBalanceAfter()).isEqualTo(40L);
        assertThat(tx.getRelatedPickupId()).isEqualTo(100L);
    }

    @Test
    void spendForPublish_insufficient_throws409_noTx() {
        when(accountMapper.selectBalance(2L)).thenReturn(4L);

        assertThatThrownBy(() -> pointService.spendForPublish(2L, 10L, 100L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_POINTS);
        // 扣减失败不写流水。
        verify(pointTransactionMapper, never()).insert(any(PointTransaction.class));
    }

    @Test
    void refundForCancel_addsBack_writesRefundTx() {
        mockBalanceChange(2L, 10L, 50L);

        pointService.refundForCancel(2L, 10L, 100L);

        PointTransaction tx = captureTx();
        assertThat(tx.getType()).isEqualTo(PointTransactionType.REFUND_CANCEL);
        assertThat(tx.getAmount()).isEqualTo(10L);
        assertThat(tx.getBalanceAfter()).isEqualTo(50L);
        assertThat(tx.getRelatedPickupId()).isEqualTo(100L);
    }

    @Test
    void creditOnComplete_creditsReceiverOnly() {
        mockBalanceChange(3L, 10L, 10L);

        pointService.creditOnComplete(3L, 10L, 100L);

        PointTransaction tx = captureTx();
        assertThat(tx.getUserId()).isEqualTo(3L);
        assertThat(tx.getType()).isEqualTo(PointTransactionType.INCOME_COMPLETE);
        assertThat(tx.getAmount()).isEqualTo(10L);
        assertThat(tx.getBalanceAfter()).isEqualTo(10L);
        // 只对接单方(3L)入账，不动发布方(2L)。
        verify(accountMapper, never()).addToBalance(eq(2L), anyLong());
    }

    @Test
    void queryTransactions_mapsToVo() {
        PointTransaction tx = new PointTransaction();
        tx.setId(1L);
        tx.setUserId(7L);
        tx.setType(PointTransactionType.EARN_VERIFICATION);
        tx.setAmount(100L);
        tx.setBalanceAfter(100L);
        tx.setCreatedAt(LocalDateTime.now());
        Page<PointTransaction> page = new Page<>(1, 20);
        page.setRecords(List.of(tx));
        page.setTotal(1);
        when(pointTransactionMapper.selectUserPage(any(), any(), any())).thenReturn(page);

        PageResult<PointTransactionItem> result =
                pointService.queryTransactions(7L, null, new PageQuery());

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getList()).hasSize(1);
        assertThat(result.getList().get(0).getType()).isEqualTo(PointTransactionType.EARN_VERIFICATION);
        assertThat(result.getList().get(0).getBalanceAfter()).isEqualTo(100L);
    }

    private void mockBalanceChange(long userId, long delta, long balanceAfter) {
        when(accountMapper.addToBalance(userId, delta)).thenReturn(1);
        when(accountMapper.selectBalance(userId)).thenReturn(balanceAfter);
    }

    private PointTransaction captureTx() {
        ArgumentCaptor<PointTransaction> captor = ArgumentCaptor.forClass(PointTransaction.class);
        verify(pointTransactionMapper).insert(captor.capture());
        return captor.getValue();
    }
}
