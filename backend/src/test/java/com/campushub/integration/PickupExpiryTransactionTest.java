package com.campushub.integration;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.campushub.common.BusinessException;
import com.campushub.common.ErrorCode;
import com.campushub.common.ErrorReason;
import com.campushub.common.GlobalExceptionHandler;
import com.campushub.common.PageQuery;
import com.campushub.config.MybatisPlusConfig;
import com.campushub.config.SchedulingConfig;
import com.campushub.pickup.PickupExpiryTask;
import com.campushub.config.TimeFieldFillHandler;
import com.campushub.pickup.PickupRequest;
import com.campushub.point.PointTransaction;
import com.campushub.pickup.PickupCancelReason;
import com.campushub.pickup.PickupStatus;
import com.campushub.pickup.RewardType;
import com.campushub.pickup.PickupRequestMapper;
import com.campushub.point.PointTransactionMapper;
import com.campushub.file.FileStorageService;
import com.campushub.notification.NotificationService;
import com.campushub.pickup.PickupService;
import com.campushub.pickup.PickupServiceImpl;
import com.campushub.point.PointServiceImpl;
import com.campushub.user.impl.UserServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.awaitility.Awaitility.await;

/**
 * 使用已执行 schema.sql 的独立 MySQL 测试库，验证真实 Service、Mapper 和事务提交结果。
 * 设置 CAMPUSHUB_TEST_DB_URL、CAMPUSHUB_TEST_DB_USERNAME、CAMPUSHUB_TEST_DB_PASSWORD 后运行。
 * 测试本身不包裹事务，断言读取服务调用结束后的数据库状态。
 */
@EnabledIfEnvironmentVariable(named = "CAMPUSHUB_TEST_DB_URL", matches = ".+")
@SpringBootTest(classes = PickupExpiryTransactionTest.Config.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CAMPUSHUB_TEST_DB_URL}",
        "spring.datasource.username=${CAMPUSHUB_TEST_DB_USERNAME}",
        "spring.datasource.password=${CAMPUSHUB_TEST_DB_PASSWORD:}",
        "spring.sql.init.mode=never"
})
class PickupExpiryTransactionTest {

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @MapperScan(basePackages = "com.campushub", annotationClass = org.apache.ibatis.annotations.Mapper.class)
    @Import({PickupServiceImpl.class, PointServiceImpl.class, UserServiceImpl.class,
            TimeFieldFillHandler.class, MybatisPlusConfig.class})
    static class Config {
    }

    @Autowired
    private PickupService pickupService;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SqlSessionTemplate sqlSession;
    @MockitoBean
    private FileStorageService fileStorageService;
    @MockitoBean
    private NotificationService notificationService;
    @MockitoSpyBean
    private PickupRequestMapper pickupMapper;
    @MockitoSpyBean
    private PointTransactionMapper transactionMapper;

    private Long publisherId;
    private Long acceptorId;
    private Long fileId;
    private Long pickupId;

    @BeforeEach
    void createFixture() {
        publisherId = createUser(90);
        acceptorId = createUser(100);
        jdbc.update("""
                INSERT INTO stored_files
                    (uploader_id, file_usage, original_filename, storage_path, mime_type, file_size)
                VALUES (?, 'PICKUP_CREDENTIAL', 'test.jpg', 'test.jpg', 'image/jpeg', 1)
                """, publisherId);
        fileId = jdbc.queryForObject("SELECT id FROM stored_files WHERE uploader_id = ?",
                Long.class, publisherId);
        PickupRequest pickup = new PickupRequest();
        pickup.setPublisherId(publisherId);
        pickup.setCampus("XIANLIN");
        pickup.setPickupLocation("校园驿站");
        pickup.setDeliveryLocation("宿舍楼");
        pickup.setItemDescription("事务测试包裹");
        pickup.setRewardType(RewardType.PAID);
        pickup.setRewardAmount(BigDecimal.TEN);
        pickup.setPickupCredentialFileId(fileId);
        pickup.setStatus(PickupStatus.WAITING_ACCEPT);
        pickup.setAcceptDeadline(LocalDateTime.now().minusMinutes(1));
        pickupMapper.insert(pickup);
        pickupId = pickup.getId();
    }

    @AfterEach
    void removeFixture() {
        jdbc.update("DELETE FROM point_transactions WHERE user_id = ?", publisherId);
        jdbc.update("DELETE FROM pickup_requests WHERE publisher_id = ?", publisherId);
        jdbc.update("DELETE FROM stored_files WHERE id = ?", fileId);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", publisherId, acceptorId);
    }

    @Test
    void expiredPaidPickup_commitsCancellationAndRefund_beforeReturning409() {
        BusinessException error = rejectAccept();
        assertThat(error.getErrors()).isEqualTo(Map.of("reason", "ACCEPT_DEADLINE_EXPIRED"));
        assertThat(new GlobalExceptionHandler().handleBusiness(error).getStatusCode().value()).isEqualTo(409);
        assertCancelledAndRefunded();

        assertThat(rejectAccept().getErrors()).isEqualTo(Map.of("reason", "PICKUP_STATUS_NOT_ALLOWED"));
        assertCancelledAndRefunded();
    }

    @Test
    void expiredUnpaidPickup_commitsCancellationWithoutRefund() {
        jdbc.update("UPDATE pickup_requests SET reward_type = 'UNPAID', reward_amount = NULL WHERE id = ?",
                pickupId);
        rejectAccept();
        assertThat(pickupMapper.selectById(pickupId).getStatus()).isEqualTo(PickupStatus.CANCELLED);
        assertThat(balance()).isEqualTo(90);
        assertThat(refundCount()).isZero();
    }

    @Test
    void refundLedgerFailure_rollsBackCancellationAndBalance() {
        doThrow(new IllegalStateException("refund ledger unavailable"))
                .when(transactionMapper).insert(any(PointTransaction.class));

        assertThatThrownBy(() -> pickupService.acceptPickup(pickupId, acceptorId))
                .isInstanceOf(IllegalStateException.class).hasMessage("refund ledger unavailable");
        PickupRequest stored = pickupMapper.selectById(pickupId);
        assertThat(stored.getStatus()).isEqualTo(PickupStatus.WAITING_ACCEPT);
        assertThat(stored.getCancelReason()).isNull();
        assertThat(stored.getCancelledAt()).isNull();
        assertThat(balance()).isEqualTo(90);
        assertThat(refundCount()).isZero();
    }

    @Test
    void concurrentExpiredAccepts_refundOnlyOnce() throws Exception {
        // 让两个事务均读到待接单状态，再同时执行真实条件更新。
        var updatesReady = new CountDownLatch(2);
        PickupRequestMapper realMapper = sqlSession.getMapper(PickupRequestMapper.class);
        doAnswer(invocation -> {
            updatesReady.countDown();
            assertThat(updatesReady.await(10, TimeUnit.SECONDS)).isTrue();
            return realMapper.update(invocation.getArgument(0, PickupRequest.class),
                    invocation.getArgument(1, Wrapper.class));
        }).when(pickupMapper).update(any(PickupRequest.class), any(Wrapper.class));
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(this::rejectAccept);
            var second = executor.submit(this::rejectAccept);
            assertThat(first.get(15, TimeUnit.SECONDS).getErrorCode()).isEqualTo(ErrorCode.CONFLICT);
            assertThat(second.get(15, TimeUnit.SECONDS).getErrorCode()).isEqualTo(ErrorCode.CONFLICT);
            assertCancelledAndRefunded();
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void availablePickup_acceptsWithoutRefund() {
        makeAvailable();
        assertThat(pickupService.acceptPickup(pickupId, acceptorId).getStatus())
                .isEqualTo(PickupStatus.IN_PROGRESS);
        assertThat(pickupMapper.selectById(pickupId).getAcceptorId()).isEqualTo(acceptorId);
        assertThat(balance()).isEqualTo(90);
        assertThat(refundCount()).isZero();
    }

    @Test
    void otherBusinessException_stillRollsBackAcceptance() {
        makeAvailable();
        doThrow(new BusinessException(ErrorCode.CONFLICT, ErrorReason.DUPLICATE_OR_CONFLICTED_OPERATION))
                .when(notificationService).createNotice(anyLong(), any(), anyString(), anyString(),
                        anyString(), anyLong());
        rejectAccept();
        PickupRequest stored = pickupMapper.selectById(pickupId);
        assertThat(stored.getStatus()).isEqualTo(PickupStatus.WAITING_ACCEPT);
        assertThat(stored.getAcceptorId()).isNull();
        assertThat(stored.getAcceptedAt()).isNull();
    }

    @Test
    void scanRefundsExpiredPickupsOnce_andPreservesFutureAndAcceptedPickups() {
        Long futureId = createAnotherPickup(LocalDateTime.now().plusHours(1), RewardType.UNPAID);
        Long acceptedId = createAnotherPickup(LocalDateTime.now().plusHours(1), RewardType.UNPAID);
        pickupService.acceptPickup(acceptedId, acceptorId);
        jdbc.update("UPDATE pickup_requests SET accept_deadline = ? WHERE id = ?",
                LocalDateTime.now().minusMinutes(1), acceptedId);
        Long unpaidId = createAnotherPickup(LocalDateTime.now().minusMinutes(1), RewardType.UNPAID);

        pickupService.cancelExpiredPickups();
        assertCancelledAndRefunded();
        LocalDateTime cancelledAt = pickupMapper.selectById(pickupId).getCancelledAt();
        assertThat(pickupMapper.selectById(futureId).getStatus()).isEqualTo(PickupStatus.WAITING_ACCEPT);
        assertThat(pickupMapper.selectById(acceptedId).getStatus()).isEqualTo(PickupStatus.IN_PROGRESS);
        assertThat(pickupMapper.selectById(unpaidId).getStatus()).isEqualTo(PickupStatus.CANCELLED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE user_id = ?",
                Long.class, publisherId)).isEqualTo(1);

        pickupService.cancelExpiredPickups();
        assertCancelledAndRefunded();
        assertThat(pickupMapper.selectById(pickupId).getCancelledAt()).isEqualTo(cancelledAt);
    }

    @Test
    void expiredOwnerCancellation_usesTimeoutReason_andRejectsOtherUsers() {
        assertThatThrownBy(() -> pickupService.cancelPickup(pickupId, acceptorId, null))
                .isInstanceOf(BusinessException.class);
        assertThat(pickupMapper.selectById(pickupId).getStatus()).isEqualTo(PickupStatus.WAITING_ACCEPT);
        assertThat(balance()).isEqualTo(90);

        var result = pickupService.cancelPickup(pickupId, publisherId, "changed plans");
        assertThat(result.getCancelReason()).isEqualTo(PickupCancelReason.ACCEPT_DEADLINE_EXPIRED);
        assertThat(pickupMapper.selectById(pickupId).getCancelDetail()).isNull();
        assertCancelledAndRefunded();
    }

    @Test
    void readsRemainReadOnly_andHallFiltersExpiredPickupsBeforePagination() {
        Long first = createAnotherPickup(LocalDateTime.now().plusHours(1), RewardType.UNPAID);
        Long second = createAnotherPickup(LocalDateTime.now().plusHours(2), RewardType.UNPAID);
        PageQuery query = new PageQuery();
        query.setPageSize(1);
        var hall = pickupService.queryHall(null, null, query);
        assertThat(hall.getTotal()).isEqualTo(2);
        assertThat(hall.getList()).hasSize(1);
        assertThat(hall.getList().get(0).getPickupId()).isIn(first, second);
        assertThat(pickupService.queryDetail(pickupId).getStatus()).isEqualTo(PickupStatus.WAITING_ACCEPT);
        assertThat(pickupMapper.selectById(pickupId).getStatus()).isEqualTo(PickupStatus.WAITING_ACCEPT);
        assertThat(balance()).isEqualTo(90);
        assertThat(refundCount()).isZero();
    }

    @Test
    void failedScanRefund_rollsBackOneOrder_continuesOthers_andRetriesLater() {
        Long second = createAnotherPickup(LocalDateTime.now().minusSeconds(30), RewardType.PAID);
        PointTransactionMapper realMapper = sqlSession.getMapper(PointTransactionMapper.class);
        doAnswer(invocation -> {
            PointTransaction entry = invocation.getArgument(0);
            if (pickupId.equals(entry.getRelatedPickupId())) {
                throw new IllegalStateException("refund ledger unavailable");
            }
            return realMapper.insert(entry);
        }).when(transactionMapper).insert(any(PointTransaction.class));

        pickupService.cancelExpiredPickups();
        assertThat(pickupMapper.selectById(pickupId).getStatus()).isEqualTo(PickupStatus.WAITING_ACCEPT);
        assertThat(pickupMapper.selectById(pickupId).getCancelledAt()).isNull();
        assertThat(refundCount()).isZero();
        assertThat(pickupMapper.selectById(second).getStatus()).isEqualTo(PickupStatus.CANCELLED);
        assertThat(balance()).isEqualTo(90);

        reset(transactionMapper);
        pickupService.cancelExpiredPickups();
        assertThat(pickupMapper.selectById(pickupId).getStatus()).isEqualTo(PickupStatus.CANCELLED);
        assertThat(balance()).isEqualTo(100);
        assertThat(refundCount()).isEqualTo(1);
    }

    @Test
    void scanProcessesAtMostOneHundredCandidates_perInvocation() {
        for (int i = 0; i < 101; i++) {
            createAnotherPickup(LocalDateTime.now().minusSeconds(30), RewardType.UNPAID);
        }
        pickupService.cancelExpiredPickups();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM pickup_requests WHERE publisher_id = ? AND status = 'CANCELLED'",
                Long.class, publisherId)).isEqualTo(100);
        pickupService.cancelExpiredPickups();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM pickup_requests WHERE publisher_id = ? AND status = 'CANCELLED'",
                Long.class, publisherId)).isEqualTo(102);
        assertCancelledAndRefunded();
    }

    @Test
    void concurrentScanAcceptAndCancel_refundOnlyOnce() throws Exception {
        var updatesReady = new CountDownLatch(3);
        PickupRequestMapper realMapper = sqlSession.getMapper(PickupRequestMapper.class);
        doAnswer(invocation -> {
            updatesReady.countDown();
            assertThat(updatesReady.await(10, TimeUnit.SECONDS)).isTrue();
            return realMapper.update(invocation.getArgument(0, PickupRequest.class),
                    invocation.getArgument(1, Wrapper.class));
        }).when(pickupMapper).update(any(PickupRequest.class), any(Wrapper.class));
        var executor = Executors.newFixedThreadPool(3);
        try {
            var scan = executor.submit(() -> pickupService.cancelExpiredPickups());
            var accept = executor.submit(this::rejectAccept);
            var cancel = executor.submit(() -> {
                try {
                    pickupService.cancelPickup(pickupId, publisherId, null);
                } catch (BusinessException conflict) {
                    assertThat(conflict.getErrorCode()).isEqualTo(ErrorCode.CONFLICT);
                }
            });
            scan.get(15, TimeUnit.SECONDS);
            accept.get(15, TimeUnit.SECONDS);
            cancel.get(15, TimeUnit.SECONDS);
            assertCancelledAndRefunded();
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void schedulerCancelsAndRefunds_withoutUserRequests() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("expiry-test",
                            Map.of("campushub.pickup.expiry-cron", "* * * * * *")));
            context.registerBean(PickupService.class, () -> pickupService);
            context.register(SchedulingConfig.class, PickupExpiryTask.class);
            context.refresh();
            await().atMost(Duration.ofSeconds(5)).untilAsserted(this::assertCancelledAndRefunded);
        }
    }

    private Long createAnotherPickup(LocalDateTime deadline, RewardType rewardType) {
        PickupRequest pickup = pickupMapper.selectById(pickupId);
        pickup.setId(null);
        pickup.setAcceptDeadline(deadline);
        pickup.setRewardType(rewardType);
        pickup.setRewardAmount(rewardType == RewardType.PAID ? BigDecimal.TEN : null);
        pickupMapper.insert(pickup);
        if (rewardType == RewardType.PAID) {
            jdbc.update("UPDATE users SET point_balance = point_balance - 10 WHERE id = ?", publisherId);
        }
        return pickup.getId();
    }

    private BusinessException rejectAccept() {
        BusinessException error = catchThrowableOfType(
                () -> pickupService.acceptPickup(pickupId, acceptorId), BusinessException.class);
        assertThat(error).isNotNull();
        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CONFLICT);
        return error;
    }

    private void assertCancelledAndRefunded() {
        PickupRequest stored = pickupMapper.selectById(pickupId);
        assertThat(stored.getStatus()).isEqualTo(PickupStatus.CANCELLED);
        assertThat(stored.getCancelReason()).isEqualTo(PickupCancelReason.ACCEPT_DEADLINE_EXPIRED);
        assertThat(stored.getCancelledAt()).isNotNull();
        assertThat(stored.getAcceptorId()).isNull();
        assertThat(balance()).isEqualTo(100);
        assertThat(refundCount()).isEqualTo(1);
        Map<String, Object> refund = jdbc.queryForMap("""
                SELECT user_id, amount, balance_after FROM point_transactions
                WHERE related_pickup_id = ? AND type = 'REFUND_CANCEL'
                """, pickupId);
        assertThat(refund).containsEntry("user_id", publisherId)
                .containsEntry("amount", 10L).containsEntry("balance_after", 100L);
    }

    private long createUser(long balance) {
        String username = "expiry_" + UUID.randomUUID().toString().substring(0, 20);
        jdbc.update("""
                INSERT INTO users (username, password_hash, auth_status, point_balance)
                VALUES (?, 'unused-test-password-hash', 'APPROVED', ?)
                """, username, balance);
        return jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
    }

    private long balance() {
        return jdbc.queryForObject("SELECT point_balance FROM users WHERE id = ?", Long.class, publisherId);
    }

    private long refundCount() {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM point_transactions WHERE related_pickup_id = ? AND type = 'REFUND_CANCEL'
                """, Long.class, pickupId);
    }

    private void makeAvailable() {
        jdbc.update("UPDATE pickup_requests SET accept_deadline = ? WHERE id = ?",
                LocalDateTime.now().plusHours(1), pickupId);
    }
}
