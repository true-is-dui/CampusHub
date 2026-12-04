package com.campushub.integration;

import com.campushub.common.enums.BusinessType;
import com.campushub.user.StudentIdMasker;
import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.common.page.PageQuery;
import com.campushub.evaluation.dto.EvaluationCreateRequest;
import com.campushub.evaluation.enums.RatingLevel;
import com.campushub.evaluation.mapper.EvaluationMapper;
import com.campushub.evaluation.service.EvaluationService;
import com.campushub.file.enums.FileUsage;
import com.campushub.file.mapper.StoredFileMapper;
import com.campushub.notification.entity.NotificationRecord;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.mapper.NotificationRecordMapper;
import com.campushub.notification.service.NotificationService;
import com.campushub.pickup.dto.PickupCreateRequest;
import com.campushub.pickup.dto.PickupRequestSummary;
import com.campushub.pickup.enums.PickupParticipantRole;
import com.campushub.pickup.enums.PickupStatus;
import com.campushub.pickup.service.PickupService;
import com.campushub.point.entity.PointTransaction;
import com.campushub.point.enums.PointTransactionType;
import com.campushub.point.mapper.PointTransactionMapper;
import com.campushub.point.service.PointService;
import com.campushub.security.CurrentUserContext;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.mapper.UserMapper;
import com.campushub.user.service.AuthService;
import com.campushub.user.service.UserService;
import com.campushub.verification.dto.AdminHandleRequest;
import com.campushub.verification.enums.AdminHandleResult;
import com.campushub.verification.enums.ReviewStatus;
import com.campushub.verification.mapper.VerificationReviewMapper;
import com.campushub.verification.service.VerificationReviewService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 真实 HTTP 适配、Service、文件存储与 MySQL；Spy 仅用于控制竞态或注入持久化故障。 */
@EnabledIfEnvironmentVariable(named = "CAMPUSHUB_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${CAMPUSHUB_TEST_DB_URL}",
        "spring.datasource.username=${CAMPUSHUB_TEST_DB_USERNAME}",
        "spring.datasource.password=${CAMPUSHUB_TEST_DB_PASSWORD}",
        "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc
class BusinessFlowIntegrationTest {
    private static final String PASSWORD = "TestPass123";
    private static final byte[] PNG = com.campushub.file.TestImages.bytes("png");
    @TempDir static Path uploads;
    @DynamicPropertySource static void files(DynamicPropertyRegistry properties) {
        properties.add("file.storage.root", uploads::toString);
    }
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor postCommitExecutor;
    @Autowired com.campushub.file.task.FileCleanup fileCleanup;

    @MockitoSpyBean StoredFileMapper storedFiles;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired SqlSessionTemplate sql;
    @Autowired AuthService auth;
    @Autowired UserService users;
    @Autowired UserMapper userRows;
    @Autowired NotificationService notices;
    @Autowired VerificationReviewService reviews;
    @Autowired PickupService pickups;
    @Autowired PointService points;
    @Autowired EvaluationService evaluations;
    @Autowired EvaluationMapper evaluationRows;
    @Autowired com.campushub.user.store.LoginAttemptStore loginAttempts;
    @MockitoSpyBean PointTransactionMapper ledger;
    @MockitoSpyBean VerificationReviewMapper reviewRows;
    @MockitoSpyBean NotificationRecordMapper notificationRows;
    private final List<Long> userIds = new ArrayList<>();
    private CurrentUserContext admin;

    @BeforeEach void setup() {
        long id = register();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", id);
        admin = new CurrentUserContext(id, UserRole.ADMIN, AuthStatus.UNVERIFIED);
    }

    @Test
    void databaseEquivalentUsernamesShareLoginFailureLimit() {
        long id = register();
        String name = jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, id);
        try {
            for (String variant : List.of(name, name.toUpperCase(java.util.Locale.ROOT), name + " ", name)) {
                assertThatThrownBy(() -> auth.login(variant, "wrong", null))
                        .isInstanceOf(org.springframework.security.authentication.BadCredentialsException.class);
            }
            assertThatThrownBy(() -> auth.login(name.toUpperCase(java.util.Locale.ROOT), "wrong", null))
                    .isInstanceOf(com.campushub.common.error.LoginRateLimitException.class);
            assertThatThrownBy(() -> auth.login(name, PASSWORD, null))
                    .isInstanceOf(com.campushub.common.error.LoginRateLimitException.class);
        } finally {
            loginAttempts.clearFailures("user:" + id);
        }
    }

    @AfterEach void cleanup() {
        // 所有请求均已返回；等已提交的后台任务结束，再释放测试数据和 Spy。
        var pool = postCommitExecutor.getThreadPoolExecutor();
        long submitted = pool.getTaskCount();
        await().until(() -> pool.getCompletedTaskCount() >= submitted);
        reset(ledger, reviewRows, notificationRows, storedFiles);
        if (userIds.isEmpty()) return;
        String ids = userIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        jdbc.update("DELETE FROM evaluations WHERE reviewer_id IN (" + ids + ") OR reviewee_id IN (" + ids + ")");
        jdbc.update("DELETE FROM notifications WHERE receiver_id IN (" + ids + ")");
        jdbc.update("DELETE FROM point_transactions WHERE user_id IN (" + ids + ")");
        jdbc.update("DELETE FROM pickup_requests WHERE publisher_id IN (" + ids + ")");
        jdbc.update("DELETE FROM verification_reviews WHERE user_id IN (" + ids + ")");
        jdbc.update("UPDATE users SET avatar_file_id = NULL WHERE id IN (" + ids + ")");
        jdbc.update("DELETE FROM stored_files WHERE uploader_id IN (" + ids + ")");
        jdbc.update("DELETE FROM point_check_ins WHERE user_id IN (" + ids + ")");
        jdbc.update("DELETE FROM point_accounts WHERE user_id IN (" + ids + ")");
        jdbc.update("DELETE FROM users WHERE id IN (" + ids + ")");
    }

    @Test
    void welcomeNotificationIsVisibleOnlyAfterBusinessCommit() {
        Long id = new TransactionTemplate(transactionManager).execute(status -> {
            long userId = register();
            assertThat(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ?", userId)).isZero();
            return userId;
        });
        await().untilAsserted(() -> assertThat(notices.countUnread(id)).isOne());
    }

    @Test
    void businessRollbackDiscardsPendingNotification() {
        var id = new java.util.concurrent.atomic.AtomicLong();
        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            id.set(register());
            throw new IllegalStateException("rollback registration");
        })).isInstanceOf(IllegalStateException.class).hasMessage("rollback registration");
        assertThat(count("SELECT COUNT(*) FROM users WHERE id = ?", id.get())).isZero();
        assertThat(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ?", id.get())).isZero();
    }

    @Test
    void notificationFlushFailureRollsBackOnlyThatNotification() throws InterruptedException {
        var rolledBack = new CountDownLatch(1);
        NotificationRecordMapper real = sql.getMapper(NotificationRecordMapper.class);
        doAnswer(invocation -> {
            NotificationRecord record = invocation.getArgument(0);
            int inserted = real.insert(record);
            if (record.getTitle().equals("flush failure")) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void beforeCommit(boolean readOnly) {
                        throw new DataIntegrityViolationException("notification flush failed");
                    }

                    @Override public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) rolledBack.countDown();
                    }
                });
            }
            return inserted;
        }).when(notificationRows).insert(any(NotificationRecord.class));

        Long id = new TransactionTemplate(transactionManager).execute(status -> {
            long userId = register();
            notices.createNotice(userId, NotificationType.SYSTEM, "flush failure", "内容", null, null);
            notices.createNotice(userId, NotificationType.SYSTEM, "after failure", "内容", null, null);
            return userId;
        });

        assertThat(count("SELECT COUNT(*) FROM users WHERE id = ?", id)).isEqualTo(1);
        assertThat(rolledBack.await(5, TimeUnit.SECONDS)).isTrue();
        await().untilAsserted(() -> assertThat(notices.countUnread(id)).isEqualTo(2));
        assertThat(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ? AND title = 'flush failure'", id))
                .isZero();
        assertThat(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ? AND title = 'after failure'", id))
                .isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ?", id)).isEqualTo(2);
    }

    @Test
    void concurrentReadsOnlyChangeOneUnreadNotification() throws Exception {
        long userId = register();
        await().untilAsserted(() -> assertThat(notices.countUnread(userId)).isOne());
        Long id = jdbc.queryForObject("SELECT id FROM notifications WHERE receiver_id = ?", Long.class, userId);
        var mapper = sql.getMapper(NotificationRecordMapper.class);
        var bothRead = new CountDownLatch(2);
        doAnswer(invocation -> {
            var record = mapper.selectById(id);
            bothRead.countDown();
            assertThat(bothRead.await(5, TimeUnit.SECONDS)).isTrue();
            return record;
        }).when(notificationRows).selectById(id);
        var changes = new java.util.concurrent.ConcurrentLinkedQueue<Integer>();
        doAnswer(invocation -> {
            int changed = mapper.markUnreadAsRead(id);
            changes.add(changed);
            return changed;
        }).when(notificationRows).markUnreadAsRead(id);

        Callable<Void> mark = () -> { notices.markRead(id, userId); return null; };
        assertThat(race(mark, mark)).containsOnlyNulls();
        assertThat(changes).containsExactlyInAnyOrder(0, 1);
        assertThat(notices.countUnread(userId)).isZero();
    }

    @Test
    void noticePublicationRequiresBusinessTransaction() {
        await().untilAsserted(() -> assertThat(notices.countUnread(admin.getCurrentUserId())).isOne());
        assertThatThrownBy(() -> notices.createNotice(admin.getCurrentUserId(), NotificationType.SYSTEM,
                "outside transaction", "内容", null, null)).isInstanceOf(IllegalTransactionStateException.class);
        assertThat(notices.countUnread(admin.getCurrentUserId())).isOne();
    }

    @Test void httpFlow_registerVerifyPublishAcceptCompleteAndEvaluatePersistsAllResults() throws Exception {
        long publisher = registerOverHttp();
        long acceptor = registerOverHttp();
        String publisherToken = token(publisher);
        String acceptorToken = token(acceptor);
        for (long id : List.of(publisher, acceptor)) {
            mvc.perform(multipart("/users/me/verification").file(image("verificationImage"))
                            .param("studentId", studentId(id)).param("realName", "测试同学")
                            .header("Authorization", "Bearer " + token(id)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.authStatus").value("REVIEWING"));
            mvc.perform(post("/admin/verification-reviews/" + reviewId(id) + "/handle")
                            .header("Authorization", "Bearer " + token(admin.getCurrentUserId()))
                            .contentType(APPLICATION_JSON).content("{\"result\":\"APPROVE\"}"))
                    .andExpect(status().isOk());
            assertThat(points.getBalance(id)).isEqualTo(100);
        }
        var response = mvc.perform(multipart("/pickup-requests").file(image("pickupCredential"))
                        .param("campus", "XIANLIN").param("pickupLocation", "校园驿站")
                        .param("deliveryLocation", "宿舍楼").param("itemDescription", "书籍")
                        .param("rewardAmount", "20")
                        .param("acceptDeadline", LocalDateTime.now().plusHours(1).toString())
                        .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isOk()).andReturn();
        long pickup = json.readTree(response.getResponse().getContentAsByteArray()).at("/data/pickupId").asLong();
        assertThat(points.getBalance(publisher)).isEqualTo(80);
        mvc.perform(post("/pickup-requests/" + pickup + "/accept").header("Authorization", "Bearer " + acceptorToken))
                .andExpect(status().isOk());
        mvc.perform(get("/pickup-requests/" + pickup + "/credential").header("Authorization", "Bearer " + acceptorToken))
                .andExpect(status().isOk()).andExpect(result -> assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(PNG));
        mvc.perform(multipart("/pickup-requests/" + pickup + "/completion-proof").file(image("proofImage"))
                        .header("Authorization", "Bearer " + acceptorToken)).andExpect(status().isOk());
        mvc.perform(post("/pickup-requests/" + pickup + "/completion-confirmation")
                        .header("Authorization", "Bearer " + publisherToken)).andExpect(status().isOk());
        assertThat(state(pickup)).isEqualTo("COMPLETED");
        assertThat(points.getBalance(publisher)).isEqualTo(80);
        assertThat(points.getBalance(acceptor)).isEqualTo(120);
        assertThat(ledgerCount(acceptor, "INCOME_COMPLETE")).isEqualTo(1);
        for (String token : List.of(publisherToken, acceptorToken)) {
            mvc.perform(post("/pickup-requests/" + pickup + "/evaluations")
                            .header("Authorization", "Bearer " + token).contentType(APPLICATION_JSON)
                            .content("{\"ratingLevel\":\"GOOD\",\"content\":\"交付及时\"}"))
                    .andExpect(status().isOk());
        }
        assertThat(count("SELECT COUNT(*) FROM evaluations WHERE pickup_id = ?", pickup)).isEqualTo(2);
        assertThat(evaluations.queryUserRatingSummary(acceptor).getAcceptorRoleSummary().getPositiveCount()).isEqualTo(1);
        assertThat(evaluations.queryUserEvaluations(acceptor, new PageQuery()).getTotal()).isEqualTo(1);
        assertThat(evaluations.queryPickupEvaluations(pickup, publisher)).hasSize(2);
        assertThat(evaluations.queryReceivedEvaluation(pickup, acceptor).getReviewer().getUserId()).isEqualTo(publisher);
        assertThat(points.queryTransactions(acceptor, PointTransactionType.INCOME_COMPLETE, new PageQuery()).getList())
                .singleElement().satisfies(item -> assertThat(item.getAmount()).isEqualTo(20));
        assertThat(points.queryTransactions(publisher, PointTransactionType.INCOME_COMPLETE, new PageQuery()).getTotal()).isZero();
        // 注册、提交实名、审核、报酬到账、确认完成和收到评价各产生一条通知。
        await().untilAsserted(() -> assertThat(notices.countUnread(acceptor)).isEqualTo(6));
        var noticePage = notices.queryMyNotices(acceptor, new PageQuery());
        assertThat(noticePage.getTotal()).isEqualTo(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ?", acceptor));
        for (var notice : noticePage.getList()) {
            assertThat(count("SELECT receiver_id FROM notifications WHERE id = ?", notice.getNotificationId())).isEqualTo(acceptor);
        }
        long incomeId = points.queryTransactions(acceptor, PointTransactionType.INCOME_COMPLETE, new PageQuery())
                .getList().get(0).getTransactionId();
        long evaluationId = evaluations.queryReceivedEvaluation(pickup, acceptor).getEvaluationId();
        long verificationId = reviewId(acceptor);
        assertThat(noticePage.getList()).extracting("businessType", "businessId")
                .containsExactlyInAnyOrder(tuple(null, null), tuple(BusinessType.VERIFICATION_REVIEW, verificationId),
                        tuple(BusinessType.VERIFICATION_REVIEW, verificationId), tuple(BusinessType.POINT_TRANSACTION, incomeId),
                        tuple(BusinessType.PICKUP_REQUEST, pickup), tuple(BusinessType.EVALUATION, evaluationId));

        String incomePath = "/users/me/point-transactions/" + incomeId;
        String reviewPath = "/users/me/verification/" + verificationId;
        String evaluationPath = "/users/me/received-evaluations/" + evaluationId;
        mvc.perform(get(incomePath).header("Authorization", "Bearer " + acceptorToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.relatedPickupId").value(Long.toString(pickup)));
        mvc.perform(get(reviewPath).header("Authorization", "Bearer " + acceptorToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewId").value(Long.toString(verificationId)))
                .andExpect(jsonPath("$.data.studentIdMasked").value(StudentIdMasker.mask(studentId(acceptor))));
        mvc.perform(get(evaluationPath).header("Authorization", "Bearer " + acceptorToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pickupId").value(Long.toString(pickup)))
                .andExpect(jsonPath("$.data.content").value("交付及时"));
        for (String path : List.of(incomePath, reviewPath, evaluationPath)) {
            mvc.perform(get(path).header("Authorization", "Bearer " + publisherToken)).andExpect(status().isNotFound());
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        long unread = notices.countUnread(acceptor);
        notices.markRead(noticePage.getList().get(0).getNotificationId(), acceptor);
        assertThat(notices.countUnread(acceptor)).isEqualTo(unread - 1);
        assertThat(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ? AND type = 'EVALUATION'", acceptor)).isEqualTo(1);
        mvc.perform(get("/users/" + publisher + "/profile"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.realName").doesNotExist())
                .andExpect(jsonPath("$.data.studentId").doesNotExist());
    }

    @Test void insufficientBalanceRollsBackPickupFileMetadataAndLedger() throws Exception {
        long publisher = certified();
        long filesBefore = count("SELECT COUNT(*) FROM stored_files WHERE uploader_id = ?", publisher);
        Set<Path> diskBefore = uploadedFiles();
        assertThatThrownBy(() -> publish(publisher, 200)).isInstanceOf(BusinessException.class);
        assertThat(points.getBalance(publisher)).isEqualTo(100);
        assertThat(count("SELECT COUNT(*) FROM pickup_requests WHERE publisher_id = ?", publisher)).isZero();
        assertThat(count("SELECT COUNT(*) FROM stored_files WHERE uploader_id = ?", publisher)).isEqualTo(filesBefore);
        assertThat(ledgerCount(publisher, "SPEND_PUBLISH")).isZero();
        assertThat(uploadedFiles()).isEqualTo(diskBefore);
    }

    @ParameterizedTest
    @EnumSource(FileUsage.class)
    void uploadsFollowOuterTransactionOutcome(FileUsage usage) throws Exception {
        long owner = certified();
        Runnable upload = switch (usage) {
            case AVATAR -> {
                users.updateProfile(owner, null, image("avatar"), null, null);
                yield () -> users.updateProfile(owner, null, image("avatar"), null, null);
            }
            case VERIFICATION_MATERIAL -> {
                long applicant = register();
                yield () -> submit(applicant);
            }
            case PICKUP_CREDENTIAL -> () -> publish(owner, 20);
            case COMPLETION_PROOF -> {
                long acceptor = certified();
                long pickup = inProgress(owner, acceptor);
                yield () -> pickups.uploadCompletionProof(pickup, acceptor, image("proofImage"));
            }
        };
        Long replacedId = usage == FileUsage.AVATAR || usage == FileUsage.COMPLETION_PROOF
                ? jdbc.queryForObject("SELECT MAX(id) FROM stored_files", Long.class) : null;
        Path replacedPath = replacedId == null ? null : uploads.resolve(storedFiles.selectById(replacedId).getStoragePath());
        Set<Path> diskBefore = uploadedFiles();
        long metadataBefore = count("SELECT COUNT(*) FROM stored_files");
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            upload.run();
            throw new IllegalStateException("rollback after upload");
        })).isInstanceOf(IllegalStateException.class).hasMessage("rollback after upload");

        assertThat(uploadedFiles()).isEqualTo(diskBefore);
        assertThat(count("SELECT COUNT(*) FROM stored_files")).isEqualTo(metadataBefore);

        transaction.executeWithoutResult(status -> {
            upload.run();
            if (replacedId != null) {
                assertThat(storedFiles.selectById(replacedId)).isNotNull();
                assertThat(replacedPath).exists();
            }
        });

        Set<Path> retained = new java.util.HashSet<>(diskBefore);
        if (replacedId != null) {
            retained.remove(replacedPath);
            await().untilAsserted(() -> assertThat(replacedPath).doesNotExist());
            assertThat(storedFiles.selectById(replacedId)).isNull();
        }
        assertThat(uploadedFiles()).containsAll(retained).hasSize(retained.size() + 1);
        assertThat(count("SELECT COUNT(*) FROM stored_files")).isEqualTo(metadataBefore + (replacedId == null ? 1 : 0));
        long fileId = jdbc.queryForObject("SELECT MAX(id) FROM stored_files", Long.class);
        var saved = storedFiles.selectById(fileId);
        assertThat(saved.getFileUsage()).isEqualTo(usage);
        String referenceQuery = switch (usage) {
            case AVATAR -> "SELECT COUNT(*) FROM users WHERE avatar_file_id = ?";
            case VERIFICATION_MATERIAL -> "SELECT COUNT(*) FROM verification_reviews WHERE material_file_id = ?";
            case PICKUP_CREDENTIAL -> "SELECT COUNT(*) FROM pickup_requests WHERE pickup_credential_file_id = ?";
            case COMPLETION_PROOF -> "SELECT COUNT(*) FROM pickup_requests WHERE completion_proof_file_id = ?";
        };
        assertThat(count(referenceQuery, fileId)).isOne();
    }

    private Set<Path> uploadedFiles() throws Exception {
        try (var paths = Files.walk(uploads)) {
            return paths.filter(Files::isRegularFile).collect(Collectors.toSet());
        }
    }

    @Test void publicationLedgerFailureRollsBackBalanceAndPickup() {
        long publisher = certified();
        failLedger();
        assertThatThrownBy(() -> publish(publisher, 20)).isInstanceOf(IllegalStateException.class);
        assertThat(points.getBalance(publisher)).isEqualTo(100);
        assertThat(count("SELECT COUNT(*) FROM pickup_requests WHERE publisher_id = ?", publisher)).isZero();
        assertThat(ledgerCount(publisher, "SPEND_PUBLISH")).isZero();
    }

    @Test void completionLedgerFailureRollsBackStateAndIncome_thenRetrySettlesOnce() {
        long publisher = certified(), acceptor = certified();
        long pickup = inProgress(publisher, acceptor);
        failLedger();
        assertThatThrownBy(() -> pickups.confirmComplete(pickup, publisher)).isInstanceOf(IllegalStateException.class);
        assertThat(state(pickup)).isEqualTo("IN_PROGRESS");
        assertThat(points.getBalance(acceptor)).isEqualTo(100);
        assertThat(ledgerCount(acceptor, "INCOME_COMPLETE")).isZero();
        reset(ledger);
        pickups.confirmComplete(pickup, publisher);
        assertThat(points.getBalance(acceptor)).isEqualTo(120);
        assertThatThrownBy(() -> pickups.confirmComplete(pickup, publisher)).isInstanceOf(BusinessException.class);
        assertThat(ledgerCount(acceptor, "INCOME_COMPLETE")).isEqualTo(1);
    }

    @Test void approvalLedgerFailureRollsBackIdentityReviewAndInitialPoints() {
        long id = register();
        long review = submit(id);
        failLedger();
        assertThatThrownBy(() -> reviews.handleReview(admin.getCurrentUserId(), review, approve())).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT auth_status FROM users WHERE id = ?", String.class, id)).isEqualTo("REVIEWING");
        assertThat(jdbc.queryForObject("SELECT status FROM verification_reviews WHERE id = ?", String.class, review)).isEqualTo("PENDING");
        assertThat(points.getBalance(id)).isZero();
        assertThat(ledgerCount(id, "EARN_VERIFICATION")).isZero();
    }

    @Test void simultaneousApprovalsGrantInitialPointsOnlyOnce() throws Exception {
        long id = register(), review = submit(id);
        CountDownLatch bothRead = new CountDownLatch(2);
        VerificationReviewMapper real = sql.getMapper(VerificationReviewMapper.class);
        doAnswer(invocation -> {
            var value = real.selectById(review);
            bothRead.countDown();
            assertThat(bothRead.await(10, TimeUnit.SECONDS)).isTrue();
            return value;
        }).when(reviewRows).selectById(eq(review));
        assertOneSuccess(ErrorCode.VERIFICATION_REVIEW_ALREADY_HANDLED, race(() -> { reviews.handleReview(admin.getCurrentUserId(), review, approve()); return null; },
                () -> { reviews.handleReview(admin.getCurrentUserId(), review, approve()); return null; }));
        assertThat(points.getBalance(id)).isEqualTo(100);
        assertThat(ledgerCount(id, "EARN_VERIFICATION")).isEqualTo(1);
    }

    @Test void simultaneousVerificationSubmissionsCreateOnePendingReview() throws Exception {
        long id = register();
        assertOneSuccess(ErrorCode.VERIFICATION_SUBMISSION_NOT_ALLOWED, race(() -> submit(id), () -> submit(id)));
        assertThat(count("SELECT COUNT(*) FROM verification_reviews WHERE user_id = ? AND status = 'PENDING'", id)).isEqualTo(1);
    }

    @Test void simultaneousCheckInsCreditOneDailyReward() throws Exception {
        long id = register();
        assertOneSuccess(ErrorCode.ALREADY_CHECKED_IN_TODAY, race(() -> points.checkIn(id), () -> points.checkIn(id)));
        assertThat(points.getBalance(id)).isEqualTo(5);
        assertThat(ledgerCount(id, "EARN_CHECK_IN")).isEqualTo(1);
    }

    @Test void checkInLedgerFailureAllowsRetryWithoutDoubleCredit() {
        long id = register();
        failLedger();
        assertThatThrownBy(() -> points.checkIn(id)).isInstanceOf(IllegalStateException.class);
        assertThat(points.getBalance(id)).isZero();
        assertThat(count("SELECT COUNT(*) FROM point_check_ins WHERE user_id = ?", id)).isZero();
        reset(ledger);
        assertThat(points.checkIn(id).getPointBalance()).isEqualTo(5);
        assertThat(ledgerCount(id, "EARN_CHECK_IN")).isEqualTo(1);
    }

    @Test void outOfOrderCheckInsCreditEachBusinessDateOnce() {
        long id = register();
        points.checkIn(id);
        var date = jdbc.queryForObject("SELECT check_in_date FROM point_check_ins WHERE user_id = ?", LocalDate.class, id);
        // 将已入账的签到置于次日，再处理较早日期，模拟跨午夜倒序执行。
        jdbc.update("UPDATE point_check_ins SET check_in_date = ? WHERE user_id = ?", date.plusDays(1), id);
        jdbc.update("UPDATE point_transactions SET created_at = DATE_ADD(created_at, INTERVAL 1 DAY) WHERE user_id = ?", id);
        points.checkIn(id);
        assertThatThrownBy(() -> points.checkIn(id)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.ALREADY_CHECKED_IN_TODAY);
        assertThat(points.getBalance(id)).isEqualTo(10);
        assertThat(count("SELECT COUNT(*) FROM point_check_ins WHERE user_id = ?", id)).isEqualTo(2);
        assertThat(jdbc.queryForList("""
                SELECT DATE(created_at) FROM point_transactions WHERE user_id = ? AND type = 'EARN_CHECK_IN' ORDER BY id
                """, LocalDate.class, id)).containsExactly(date.plusDays(1), date);
    }

    @Test void checkInAndRefundBothSucceedWithConsistentLedgerBalances() throws Exception {
        long id = certified();
        assertThat(race(() -> points.checkIn(id), () -> {
            points.refundForCancel(id, 20, null);
            return null;
        })).containsOnlyNulls();
        assertThat(points.getBalance(id)).isEqualTo(125);
        assertThat(ledgerCount(id, "EARN_CHECK_IN")).isEqualTo(1);
        assertThat(ledgerCount(id, "REFUND_CANCEL")).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT balance_after FROM point_transactions WHERE user_id = ? ORDER BY id", Long.class, id))
                .isIn(List.of(100L, 105L, 125L), List.of(100L, 120L, 125L));
    }

    @Test void pointChangeReadsItsOwnBalanceAfterAnEarlierTransactionSnapshot() {
        long id = certified();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(points.getBalance(id)).isEqualTo(100);
            var independent = new TransactionTemplate(transactionManager);
            independent.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            independent.executeWithoutResult(inner -> points.refundForCancel(id, 20, null));
            assertThat(points.checkIn(id).getPointBalance()).isEqualTo(125);
        });
        assertThat(points.getBalance(id)).isEqualTo(125);
    }

    @Test void simultaneousPublicationsCannotSpendTheSameBalance() throws Exception {
        long id = certified();
        assertOneSuccess(ErrorCode.INSUFFICIENT_POINTS, race(() -> publish(id, 80), () -> publish(id, 80)));
        assertThat(points.getBalance(id)).isEqualTo(20);
        assertThat(ledgerCount(id, "SPEND_PUBLISH")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM pickup_requests WHERE publisher_id = ?", id)).isEqualTo(1);
    }

    @Test void competingAcceptorsProduceOneParticipant() throws Exception {
        long publisher = certified(), first = certified(), second = certified();
        long pickup = publish(publisher, 20);
        assertOneSuccess(ErrorCode.PICKUP_STATE_CONFLICT, race(() -> pickups.acceptPickup(pickup, first), () -> pickups.acceptPickup(pickup, second)));
        assertThat(jdbc.queryForObject("SELECT acceptor_id FROM pickup_requests WHERE id = ?", Long.class, pickup)).isIn(first, second);
        assertThat(state(pickup)).isEqualTo("IN_PROGRESS");
    }

    @Test void simultaneousCompletionCreditsIncomeOnce() throws Exception {
        long publisher = certified(), acceptor = certified();
        long pickup = inProgress(publisher, acceptor);
        assertOneSuccess(ErrorCode.PICKUP_STATE_CONFLICT, race(() -> pickups.confirmComplete(pickup, publisher), () -> pickups.confirmComplete(pickup, publisher)));
        assertThat(points.getBalance(acceptor)).isEqualTo(120);
        assertThat(ledgerCount(acceptor, "INCOME_COMPLETE")).isEqualTo(1);
    }

    @Test void simultaneousEvaluationsCreateOneReviewAndNotice() throws Exception {
        long publisher = certified(), acceptor = certified();
        long pickup = inProgress(publisher, acceptor);
        pickups.confirmComplete(pickup, publisher);
        EvaluationCreateRequest request = new EvaluationCreateRequest();
        request.setRatingLevel(RatingLevel.GOOD);
        assertOneSuccess(ErrorCode.ALREADY_EVALUATED, race(() -> evaluations.submitEvaluation(pickup, publisher, request),
                () -> evaluations.submitEvaluation(pickup, publisher, request)));
        assertThat(count("SELECT COUNT(*) FROM evaluations WHERE pickup_id = ?", pickup)).isEqualTo(1);
        await().untilAsserted(() -> assertThat(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ? AND type = 'EVALUATION'", acceptor)).isOne());
    }

    @Test void duplicateStudentIdCannotBeApprovedForAnotherUser() {
        long owner = certified(), applicant = register();
        assertThatThrownBy(() -> reviews.submitVerification(applicant, studentId(owner), "另一同学", image("verificationImage")))
                .isInstanceOf(BusinessException.class);
        assertThat(points.getBalance(applicant)).isZero();
        assertThat(count("SELECT COUNT(*) FROM verification_reviews WHERE user_id = ?", applicant)).isZero();
    }

    @Test void httpRejectsFractionalPointsBeforePublishing() throws Exception {
        long publisher = certified();
        mvc.perform(multipart("/pickup-requests").file(image("pickupCredential"))
                        .param("campus", "XIANLIN").param("pickupLocation", "驿站").param("deliveryLocation", "宿舍")
                        .param("itemDescription", "书籍").param("rewardAmount", "1.5")
                        .param("acceptDeadline", LocalDateTime.now().plusHours(1).toString())
                        .header("Authorization", "Bearer " + token(publisher)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(points.getBalance(publisher)).isEqualTo(100);
        assertThat(count("SELECT COUNT(*) FROM pickup_requests WHERE publisher_id = ?", publisher)).isZero();
    }

    @Test void httpEnforcesCertificationOwnershipAndAdministratorBoundaries() throws Exception {
        long publisher = certified(), outsider = register();
        long pickup = publish(publisher, 20);
        String otherToken = "Bearer " + token(outsider);
        for (String path : List.of("/pickup-requests/" + pickup + "/credential",
                "/admin/verification-reviews", "/admin/verification-reviews/" + reviewId(publisher) + "/image")) {
            mvc.perform(get(path).header("Authorization", otherToken)).andExpect(status().isForbidden());
        }
        for (String action : List.of("accept", "cancel", "completion-confirmation")) {
            mvc.perform(post("/pickup-requests/" + pickup + "/" + action).header("Authorization", otherToken))
                    .andExpect(status().isForbidden());
        }
        await().until(() -> notices.countUnread(publisher) > 0);
        long notice = jdbc.queryForObject("SELECT MIN(id) FROM notifications WHERE receiver_id = ?", Long.class, publisher);
        mvc.perform(post("/users/me/notifications/" + notice + "/read").header("Authorization", otherToken))
                .andExpect(status().isForbidden());
        assertThat(state(pickup)).isEqualTo("WAITING_ACCEPT");
        assertThat(points.getBalance(publisher)).isEqualTo(80);
    }

    @Test void pickupQueriesFilterCampusDeadlineParticipantAndPage() {
        long publisher = certified(), other = certified();
        long first = publish(publisher, 10), second = publish(publisher, 10);
        long expired = publish(publisher, 10), differentCampus = publish(other, 10);
        long unpaid = publish(publisher, 0);
        jdbc.update("UPDATE pickup_requests SET created_at = ? WHERE id IN (?, ?)",
                LocalDateTime.now().minusMinutes(2).withNano(0), first, second);
        jdbc.update("UPDATE pickup_requests SET accept_deadline = ? WHERE id = ?", LocalDateTime.now().minusMinutes(1), expired);
        jdbc.update("UPDATE pickup_requests SET campus = 'GULOU' WHERE id = ?", differentCampus);
        PageQuery page = new PageQuery();
        page.setPageSize(1);
        var hall = pickups.queryHall(com.campushub.pickup.enums.Campus.XIANLIN, true, page);
        assertThat(hall.getTotal()).isEqualTo(2);
        assertThat(hall.getList()).singleElement().satisfies(item -> assertThat(item.getPickupId()).isEqualTo(second));
        page.setPage(2);
        assertThat(pickups.queryHall(com.campushub.pickup.enums.Campus.XIANLIN, true, page).getList())
                .singleElement().satisfies(item -> assertThat(item.getPickupId()).isEqualTo(first));
        var unpaidHall = pickups.queryHall(com.campushub.pickup.enums.Campus.XIANLIN, false, new PageQuery());
        assertThat(unpaidHall.getList()).extracting(PickupRequestSummary::getPickupId).containsExactly(unpaid);
        assertThat(pickups.queryHall(com.campushub.pickup.enums.Campus.XIANLIN, null, page).getTotal()).isEqualTo(3);
        pickups.acceptPickup(first, other);
        assertThat(pickups.queryMyPublished(publisher, PickupStatus.IN_PROGRESS, new PageQuery()).getList())
                .singleElement().satisfies(item -> assertThat(item.getPickupId()).isEqualTo(first));
        assertThat(pickups.queryMyAccepted(other, PickupStatus.IN_PROGRESS, new PageQuery()).getList())
                .singleElement().satisfies(item -> assertThat(item.getPickupId()).isEqualTo(first));
        assertThat(pickups.queryMyAccepted(publisher, null, new PageQuery()).getTotal()).isZero();
    }

    @Test void rejectReviewWithoutReasonReturnsFieldError() throws Exception {
        long review = submit(register());
        mvc.perform(post("/admin/verification-reviews/" + review + "/handle")
                        .header("Authorization", "Bearer " + token(admin.getCurrentUserId()))
                        .contentType(APPLICATION_JSON).content("{\"result\":\"REJECT\",\"reason\":\"  \\n\\t\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("reason"))
                .andExpect(jsonPath("$.errors[0].message").value("驳回时必须填写驳回原因"));
    }

    @Test void badEvaluationRequiresContentAndPreservesFormatting() throws Exception {
        long publisher = certified(), acceptor = certified();
        long pickup = inProgress(publisher, acceptor);
        pickups.confirmComplete(pickup, publisher);
        String path = "/pickup-requests/" + pickup + "/evaluations";
        String auth = "Bearer " + token(publisher);
        mvc.perform(post(path).header("Authorization", auth).contentType(APPLICATION_JSON)
                        .content("{\"ratingLevel\":\"BAD\",\"content\":\"\\u00a0\\t\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("content"))
                .andExpect(jsonPath("$.errors[0].message").value("差评必须填写评价内容"));

        String content = "  送错地址\n    请核对地址\n";
        mvc.perform(post(path).header("Authorization", auth).contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(java.util.Map.of("ratingLevel", "BAD", "content", content))))
                .andExpect(status().isOk());
        assertThat(evaluations.queryReceivedEvaluation(pickup, acceptor).getContent()).isEqualTo(content);
    }

    @Test void rejectedVerificationCanBeResubmittedAndQueriesFilterReviewStatus() {
        long id = register(), review = submit(id);
        var reject = new AdminHandleRequest();
        reject.setResult(AdminHandleResult.REJECT);
        reject.setReason("材料不清晰");
        reviews.handleReview(admin.getCurrentUserId(), review, reject);
        assertThat(users.getCurrentUser(id).getAuthStatus()).isEqualTo(AuthStatus.REJECTED);
        long replacement = submit(id);
        var pending = reviews.queryReviews( ReviewStatus.PENDING, new PageQuery());
        assertThat(pending.getList()).singleElement().satisfies(item -> assertThat(item.getId()).isEqualTo(replacement));
        assertThat(reviews.queryReviews( ReviewStatus.REJECTED, new PageQuery()).getList())
                .singleElement().satisfies(item -> assertThat(item.getId()).isEqualTo(review));
        reviews.handleReview(admin.getCurrentUserId(), replacement, approve());
        assertThat(points.getBalance(id)).isEqualTo(100);
        assertThat(reviews.queryReviews( ReviewStatus.PENDING, new PageQuery()).getTotal()).isZero();
    }

    @Test void emptyProfileUpdatePreservesTimestamp() {
        long id = register();
        var previous = java.time.LocalDateTime.of(2021, 1, 1, 0, 0);
        jdbc.update("UPDATE users SET updated_at=? WHERE id=?", previous, id);
        users.updateProfile(id, null, null, null, null);
        assertThat(jdbc.queryForObject("SELECT updated_at FROM users WHERE id=?",
                java.time.LocalDateTime.class, id)).isEqualTo(previous);
    }

    @Test void profileUpdatePreservesNewBalanceAndSupportsClearingOptionalFields() {
        long id = certified();
        users.updateProfile(id, null, null, "学院", "联系方式");
        points.checkIn(id);
        users.updateProfile(id, "新昵称", null, "", "");
        var current = users.getCurrentUser(id);
        assertThat(current.getPointBalance()).isEqualTo(105);
        assertThat(current.getAuthStatus()).isEqualTo(AuthStatus.APPROVED);
        assertThat(current.getNickname()).isEqualTo("新昵称");
        assertThat(current.getCollege()).isNull();
        assertThat(current.getContact()).isNull();
        assertThatThrownBy(() -> points.checkIn(id)).isInstanceOf(BusinessException.class);
    }

    @Test void concurrentProfileUpdatesPreserveBothSubmittedFields() throws Exception {
        long id = register();
        assertThat(race(() -> { users.updateProfile(id, "新昵称", null, null, null); return null; },
                () -> { users.updateProfile(id, null, null, null, "新联系方式"); return null; }))
                .containsOnlyNulls();
        var profile = users.getCurrentUser(id);
        assertThat(profile.getNickname()).isEqualTo("新昵称");
        assertThat(profile.getContact()).isEqualTo("新联系方式");
    }

    @Test void simultaneousAvatarReplacementsKeepOnlyTheCurrentFile() throws Exception {
        long id = register();
        assertThat(race(() -> { users.updateProfile(id, null, image("avatar"), null, null); return null; },
                () -> { users.updateProfile(id, null, image("avatar"), null, null); return null; }))
                .containsOnlyNulls();
        await().untilAsserted(() -> assertThat(count("SELECT COUNT(*) FROM stored_files WHERE uploader_id = ?", id)).isOne());
        long avatarId = jdbc.queryForObject("SELECT avatar_file_id FROM users WHERE id = ?", Long.class, id);
        var avatar = storedFiles.selectById(avatarId);
        assertThat(uploads.resolve(avatar.getStoragePath())).exists();
        users.updateProfile(id, "新昵称", null, null, null);
        assertThat(storedFiles.selectById(avatarId)).isNotNull();
        assertThat(uploads.resolve(avatar.getStoragePath())).exists();
    }

    @Nested
    @TestPropertySource(properties = {"spring.datasource.hikari.maximum-pool-size=2",
            "spring.datasource.hikari.connection-timeout=3000"})
    class TwoConnectionPool {
        @Test void simultaneousCommitsCanReleaseBothConnectionsBeforePostCommitWork(
                @Autowired TransactionTemplate transactions, @Autowired UserService profileService,
                @Autowired NotificationService notificationService, @Autowired com.zaxxer.hikari.HikariDataSource pool) throws Exception {
            assertThat(pool.getMaximumPoolSize()).isEqualTo(2);
            long first = register(), second = register();
            profileService.updateProfile(first, null, image("avatar"), null, null);
            profileService.updateProfile(second, null, image("avatar"), null, null);
            var barrier = new java.util.concurrent.CyclicBarrier(2);
            java.util.function.LongConsumer replace = id -> transactions.executeWithoutResult(status -> {
                profileService.updateProfile(id, null, image("avatar"), null, null);
                notificationService.createNotice(id, NotificationType.SYSTEM, "replaced", "内容", null, null);
                try {
                    barrier.await(5, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new AssertionError(exception);
                }
            });
            assertThat(race(() -> { replace.accept(first); return null; }, () -> { replace.accept(second); return null; }))
                    .containsOnlyNulls();
            for (long id : List.of(first, second)) {
                await().untilAsserted(() -> {
                    assertThat(count("SELECT COUNT(*) FROM stored_files WHERE uploader_id = ?", id)).isOne();
                    assertThat(count("SELECT COUNT(*) FROM notifications WHERE receiver_id = ? AND title = 'replaced'", id)).isOne();
                });
            }
        }
    }

    @Test void simultaneousProofReplacementsRemoveBothSupersededFiles() throws Exception {
        long publisher = certified(), acceptor = certified();
        long pickup = inProgress(publisher, acceptor);
        Set<Path> before = uploadedFiles();
        long oldId = jdbc.queryForObject("SELECT completion_proof_file_id FROM pickup_requests WHERE id = ?", Long.class, pickup);
        Path oldPath = uploads.resolve(storedFiles.selectById(oldId).getStoragePath());
        assertThat(race(() -> { pickups.uploadCompletionProof(pickup, acceptor, image("proofImage")); return null; },
                () -> { pickups.uploadCompletionProof(pickup, acceptor, image("proofImage")); return null; }))
                .containsOnlyNulls();
        await().untilAsserted(() -> assertThat(count("SELECT COUNT(*) FROM stored_files WHERE file_usage = 'COMPLETION_PROOF' AND uploader_id = ?", acceptor)).isOne());
        assertThat(storedFiles.selectById(oldId)).isNull();
        await().untilAsserted(() -> assertThat(oldPath).doesNotExist());
        await().untilAsserted(() -> assertThat(uploadedFiles()).hasSize(before.size()));
    }

    @Test void cleanupCommitFailureIsRecoveredByTheNextSweep() throws Exception {
        long id = register();
        users.updateProfile(id, null, image("avatar"), null, null);
        long oldId = jdbc.queryForObject("SELECT avatar_file_id FROM users WHERE id = ?", Long.class, id);
        Path oldPath = uploads.resolve(storedFiles.selectById(oldId).getStoragePath());
        var rolledBack = new CountDownLatch(1);
        doAnswer(invocation -> {
            int affected = sql.getMapper(StoredFileMapper.class).deleteById(oldId);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void beforeCommit(boolean readOnly) {
                    throw new IllegalStateException("cleanup commit failed");
                }

                @Override public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) rolledBack.countDown();
                }
            });
            return affected;
        }).when(storedFiles).deleteById(oldId);

        users.updateProfile(id, null, image("avatar"), null, null);

        assertThat(rolledBack.await(5, TimeUnit.SECONDS)).isTrue();
        long currentId = jdbc.queryForObject("SELECT avatar_file_id FROM users WHERE id = ?", Long.class, id);
        assertThat(currentId).isNotEqualTo(oldId);
        assertThat(uploads.resolve(storedFiles.selectById(currentId).getStoragePath())).exists();
        assertThat(storedFiles.selectById(oldId)).isNotNull();
        assertThat(oldPath).exists();

        reset(storedFiles);
        jdbc.update("UPDATE stored_files SET created_at = NOW() - INTERVAL 2 DAY WHERE id IN (?, ?)", oldId, currentId);
        Path orphan = Files.write(oldPath.resolveSibling("orphan.png"), PNG);
        Path recent = Files.write(oldPath.resolveSibling("uploading.png"), PNG);
        var aged = java.nio.file.attribute.FileTime.from(java.time.Instant.now().minus(2, java.time.temporal.ChronoUnit.DAYS));
        Files.setLastModifiedTime(orphan, aged);
        Files.setLastModifiedTime(uploads.resolve(storedFiles.selectById(currentId).getStoragePath()), aged);
        fileCleanup.sweep();
        assertThat(storedFiles.selectById(oldId)).isNull();
        assertThat(oldPath).doesNotExist();
        assertThat(orphan).doesNotExist();
        assertThat(recent).exists();
        assertThat(uploads.resolve(storedFiles.selectById(currentId).getStoragePath())).exists();
    }

    @Test void proofReplacementAndCompletionRespectTheSameLockOrder() throws Exception {
        long publisher = certified(), acceptor = certified();
        long pickup = inProgress(publisher, acceptor);
        var results = race(() -> { pickups.uploadCompletionProof(pickup, acceptor, image("proofImage")); return null; },
                () -> pickups.confirmComplete(pickup, publisher));
        assertThat(results.get(1)).isNull();
        if (results.get(0) != null) {
            assertThat(results.get(0)).isInstanceOf(BusinessException.class)
                    .extracting(error -> ((BusinessException) error).getErrorCode())
                    .isEqualTo(ErrorCode.PICKUP_STATE_CONFLICT);
        }
        assertThat(state(pickup)).isEqualTo("COMPLETED");
        assertThat(points.getBalance(acceptor)).isEqualTo(120);
        await().untilAsserted(() -> assertThat(count("SELECT COUNT(*) FROM stored_files WHERE file_usage = 'COMPLETION_PROOF' AND uploader_id = ?", acceptor)).isOne());
    }

    @Test
    void ratingSummaryAggregatesOnlyTheRequestedUserAndKeepsMissingRolesAtZero() {
        long target = certified();
        long reviewer = certified();
        long other = certified();
        assertThat(evaluationRows.selectReceivedRatingCounts(target)).isEmpty();
        var empty = evaluations.queryUserRatingSummary(target);
        for (var role : List.of(empty.getPublisherRoleSummary(), empty.getAcceptorRoleSummary())) {
            assertThat(role.getPositiveCount()).isZero();
            assertThat(role.getNeutralCount()).isZero();
            assertThat(role.getNegativeCount()).isZero();
            assertThat(role.getTotalCount()).isZero();
            assertThat(role.getPositiveRate()).isZero();
        }

        submitRating(reviewer, target, reviewer, RatingLevel.GOOD);
        submitRating(reviewer, target, reviewer, RatingLevel.GOOD);
        submitRating(reviewer, target, reviewer, RatingLevel.BAD);
        submitRating(other, reviewer, reviewer, RatingLevel.GOOD);
        assertThat(evaluationRows.selectReceivedRatingCounts(target)).singleElement().satisfies(count -> {
            assertThat(count.role()).isEqualTo(PickupParticipantRole.ACCEPTOR);
            assertThat(count.positiveCount()).isEqualTo(2);
            assertThat(count.neutralCount()).isZero();
            assertThat(count.negativeCount()).isEqualTo(1);
        });
        var oneRole = evaluations.queryUserRatingSummary(target);
        assertThat(oneRole.getPublisherRoleSummary().getRevieweeRoleInBusiness()).isEqualTo(PickupParticipantRole.PUBLISHER);
        assertThat(oneRole.getPublisherRoleSummary().getTotalCount()).isZero();
        assertThat(oneRole.getPublisherRoleSummary().getPositiveRate()).isZero();
        assertThat(oneRole.getAcceptorRoleSummary().getTotalCount()).isEqualTo(3);
        assertThat(oneRole.getAcceptorRoleSummary().getPositiveRate()).isEqualTo(2.0 / 3.0);

        submitRating(target, reviewer, reviewer, RatingLevel.NEUTRAL);
        assertThat(evaluationRows.selectReceivedRatingCounts(target)).hasSize(2);
        var bothRoles = evaluations.queryUserRatingSummary(target);
        assertThat(bothRoles.getPublisherRoleSummary().getPositiveCount()).isZero();
        assertThat(bothRoles.getPublisherRoleSummary().getNeutralCount()).isEqualTo(1);
        assertThat(bothRoles.getPublisherRoleSummary().getNegativeCount()).isZero();
        assertThat(bothRoles.getPublisherRoleSummary().getTotalCount()).isEqualTo(1);
        assertThat(bothRoles.getPublisherRoleSummary().getPositiveRate()).isZero();
        assertThat(bothRoles.getAcceptorRoleSummary().getPositiveRate()).isEqualTo(2.0 / 3.0);
    }

    private void submitRating(long publisher, long acceptor, long reviewer, RatingLevel rating) {
        long pickupId = inProgress(publisher, acceptor);
        pickups.confirmComplete(pickupId, publisher);
        var request = new EvaluationCreateRequest();
        request.setRatingLevel(rating);
        request.setContent("测试评价");
        evaluations.submitEvaluation(pickupId, reviewer, request);
    }

    private long register() {
        String name = "flow_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        auth.register(name, PASSWORD);
        long id = jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, name);
        userIds.add(id);
        return id;
    }
    private long registerOverHttp() throws Exception {
        String name = "flow_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        mvc.perform(post("/auth/register").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).contentType(APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("username", name, "password", PASSWORD))))
                .andExpect(status().isOk());
        long id = jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, name);
        userIds.add(id);
        return id;
    }
    private String token(long id) {
        return auth.login(jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, id), PASSWORD, null).access().getToken();
    }
    private String studentId(long id) { return "2026" + String.format("%012d", id); }
    private long reviewId(long id) {
        return jdbc.queryForObject("SELECT MAX(id) FROM verification_reviews WHERE user_id = ?", Long.class, id);
    }
    private long submit(long id) {
        reviews.submitVerification(id, studentId(id), "测试同学", image("verificationImage"));
        return reviewId(id);
    }
    private long certified() {
        long id = register();
        reviews.handleReview(admin.getCurrentUserId(), submit(id), approve());
        return id;
    }
    private AdminHandleRequest approve() {
        AdminHandleRequest request = new AdminHandleRequest();
        request.setResult(AdminHandleResult.APPROVE);
        return request;
    }
    private long publish(long publisher, int amount) {
        PickupCreateRequest request = new PickupCreateRequest();
        request.setCampus(com.campushub.pickup.enums.Campus.XIANLIN);
        request.setPickupLocation("校园驿站");
        request.setDeliveryLocation("宿舍楼");
        request.setItemDescription("测试包裹");
        request.setRewardAmount(Math.toIntExact(amount));
        request.setAcceptDeadline(LocalDateTime.now().plusHours(1));
        return pickups.publishPickup(publisher, request, image("pickupCredential")).getPickupId();
    }
    private long inProgress(long publisher, long acceptor) {
        long id = publish(publisher, 20);
        pickups.acceptPickup(id, acceptor);
        pickups.uploadCompletionProof(id, acceptor, image("proofImage"));
        return id;
    }
    private MockMultipartFile image(String name) { return new MockMultipartFile(name, "proof.png", "image/png", PNG); }
    private String state(long id) { return jdbc.queryForObject("SELECT status FROM pickup_requests WHERE id = ?", String.class, id); }
    private long count(String query, Object... args) { return jdbc.queryForObject(query, Long.class, args); }
    private long ledgerCount(long id, String type) { return count("SELECT COUNT(*) FROM point_transactions WHERE user_id = ? AND type = ?", id, type); }
    private void failLedger() { doThrow(new IllegalStateException("ledger unavailable")).when(ledger).insert(any(PointTransaction.class)); }
    private List<Throwable> race(Callable<?> first, Callable<?> second) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            List<java.util.concurrent.Future<Throwable>> futures = new ArrayList<>();
            for (Callable<?> action : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new AssertionError("Race did not start");
                    try { action.call(); return null; } catch (Exception error) { return error; }
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Throwable> results = new ArrayList<>();
            for (var future : futures) results.add(future.get(20, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }
    private void assertOneSuccess(ErrorCode expectedCode, List<Throwable> results) {
        assertThat(results.stream().filter(Objects::isNull).count()).as("Exactly one operation succeeds: %s", results).isEqualTo(1);
        for (Throwable error : results) {
            if (error != null) assertThat(error).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(expectedCode);
        }
    }
}
