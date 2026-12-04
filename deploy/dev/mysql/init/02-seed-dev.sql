-- =====================================================================
-- CampusHub 开发联调种子数据脚本 (seed-dev.sql)
-- 用途：清空 campushub 库并灌入一套可演示的联调数据。
--
-- ⚠️⚠️⚠️ 危险：本脚本会 TRUNCATE 所有业务表，清空全部数据！⚠️⚠️⚠️
--   仅用于本地 / 共享【开发】库 campushub。严禁对生产或正式演示库执行。
--
-- 使用方式（重置并灌入开发种子数据）：
--   mysql -u root -p campushub < backend/src/main/resources/seed-dev.sql
--
-- 预置账户（密码均为 BCrypt 哈希，非明文）：
--   admin / Admin@123   ADMIN   APPROVED   管理员
--   alice / User@123    USER    APPROVED   已认证（代取发布方）
--   bob   / User@123    USER    APPROVED   已认证（代取接单方）
--   carol / User@123    USER    REVIEWING  待审核（用于演示管理员审核流程）
--
-- 说明：
--   - 表已由 schema.sql 建好，本脚本不建表，只清数据 + 插数据。
--   - 学号 / 姓名均为明显的测试值，不含真实个人信息。
--   - 有报酬代取以平台积分计价：alice/bob 预置 100 积分余额（认证赠送），
--     配 point_transactions 流水演示「我的积分」展示。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. 清空所有业务表（外键存在，先关检查再按任意顺序 TRUNCATE）
--    TRUNCATE 同时把 AUTO_INCREMENT 重置为 1，保证固定主键可重复灌入。
-- ---------------------------------------------------------------------
SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE notifications;
TRUNCATE TABLE evaluations;
TRUNCATE TABLE point_transactions;
TRUNCATE TABLE point_check_ins;
TRUNCATE TABLE point_accounts;
TRUNCATE TABLE pickup_requests;
TRUNCATE TABLE verification_reviews;
TRUNCATE TABLE stored_files;
TRUNCATE TABLE users;
SET FOREIGN_KEY_CHECKS = 1;

-- ---------------------------------------------------------------------
-- 2. users 用户（固定 id 便于后续记录互相引用）
--    密码哈希由项目 BCryptPasswordEncoder 生成，已验证 matches=true。
--      admin → Admin@123
--      alice/bob/carol → User@123（同一密码复用同一哈希值即可）
-- ---------------------------------------------------------------------
INSERT INTO users
(id, username, password_hash, nickname, phone, college, contact, auth_status, role, created_at, updated_at)
VALUES
    (1, 'admin',
     '$2a$10$vdgwQmli09Y1TCL.Uy/bIORIg0Y3bvZqShvhH2gW3OvSYwGdvpNme',
     '平台管理员', NULL, NULL, NULL, 'APPROVED', 'ADMIN', DATE_SUB(NOW(), INTERVAL 90 DAY), DATE_SUB(NOW(), INTERVAL 90 DAY)),
    (2, 'alice',
     '$2a$10$SVacMEcEnqkXU9RancgTVOBdBHc5yQPXvo3MVQgH1Jw4JxYN7l/gO',
     '测试-Alice', '13800000002', '计算机学院', 'wx: alice_test', 'UNVERIFIED', 'USER', DATE_SUB(NOW(), INTERVAL 70 DAY), DATE_SUB(NOW(), INTERVAL 70 DAY)),
    (3, 'bob',
     '$2a$10$SVacMEcEnqkXU9RancgTVOBdBHc5yQPXvo3MVQgH1Jw4JxYN7l/gO',
     '测试-Bob', '13800000003', '软件学院', 'wx: bob_test', 'UNVERIFIED', 'USER', DATE_SUB(NOW(), INTERVAL 70 DAY), DATE_SUB(NOW(), INTERVAL 70 DAY)),
    (4, 'carol',
     '$2a$10$SVacMEcEnqkXU9RancgTVOBdBHc5yQPXvo3MVQgH1Jw4JxYN7l/gO',
     '测试-Carol', '13800000004', '电子学院', NULL, 'UNVERIFIED', 'USER', DATE_SUB(NOW(), INTERVAL 70 DAY), DATE_SUB(NOW(), INTERVAL 70 DAY));

INSERT INTO point_accounts (user_id)
SELECT id FROM users;

-- ---------------------------------------------------------------------
-- 3. stored_files 文件元数据
--    storage_path 为占位路径——联调时这些文件内容可能不存在于磁盘，
--    仅用于满足外键与列表展示；真正的图片读取请走前端实际上传产生的文件。
--      id=1  carol 的认证材料（VERIFICATION_MATERIAL）
--      id=2  WAITING_ACCEPT 代取的取件凭证（PICKUP_CREDENTIAL）
--      id=3  IN_PROGRESS  代取的取件凭证
--      id=4  COMPLETED    代取的取件凭证
--      id=5  COMPLETED    代取的完成凭证（COMPLETION_PROOF）
--      id=6  已双方互评的历史 COMPLETED 代取的取件凭证
--      id=7  已双方互评的历史 COMPLETED 代取的完成凭证
-- ---------------------------------------------------------------------
INSERT INTO stored_files
(id, uploader_id, file_usage, original_filename, storage_path, mime_type, file_size, sha256, created_at, updated_at)
VALUES
    (1, 4, 'VERIFICATION_MATERIAL', 'carol_id_card.jpg', 'seed/placeholder/carol_id_card.jpg', 'image/jpeg', 102400, NULL, NOW(), NOW()),
    (2, 2, 'PICKUP_CREDENTIAL',     'pickup_credential_1.jpg', 'seed/placeholder/pickup_credential_1.jpg', 'image/jpeg', 102400, NULL, NOW(), NOW()),
    (3, 2, 'PICKUP_CREDENTIAL',     'pickup_credential_2.jpg', 'seed/placeholder/pickup_credential_2.jpg', 'image/jpeg', 102400, NULL, NOW(), NOW()),
    (4, 2, 'PICKUP_CREDENTIAL',     'pickup_credential_3.jpg', 'seed/placeholder/pickup_credential_3.jpg', 'image/jpeg', 102400, NULL, NOW(), NOW()),
    (5, 3, 'COMPLETION_PROOF',      'completion_proof_1.jpg',  'seed/placeholder/completion_proof_1.jpg',  'image/jpeg', 102400, NULL, NOW(), NOW()),
    (6, 2, 'PICKUP_CREDENTIAL',     'pickup_credential_4.jpg', 'seed/placeholder/pickup_credential_4.jpg', 'image/jpeg', 102400, NULL, NOW(), NOW()),
    (7, 3, 'COMPLETION_PROOF',      'completion_proof_2.jpg',  'seed/placeholder/completion_proof_2.jpg',  'image/jpeg', 102400, NULL, NOW(), NOW()),
  (8, 2, 'VERIFICATION_MATERIAL', 'alice_id_card.jpg', 'seed/placeholder/alice_id_card.jpg', 'image/jpeg', 102400,
   NULL, DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY)),
  (9, 3, 'VERIFICATION_MATERIAL', 'bob_id_card.jpg', 'seed/placeholder/bob_id_card.jpg', 'image/jpeg', 102400,
   NULL, DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY));

-- ---------------------------------------------------------------------
-- 4. verification_reviews 实名认证审核
--    alice、bob 已通过，carol 待审核。
-- ---------------------------------------------------------------------
INSERT INTO verification_reviews
(id, user_id, material_file_id, submitted_student_id, submitted_real_name, status, reviewer_id, reject_reason, reviewed_at, created_at, updated_at)
VALUES
    (1, 4, 1, '200000003', '测试用户Carol', 'PENDING', NULL, NULL, NULL, NOW(), NOW()),
  (2, 2, 8, '200000001', '测试用户Alice', 'APPROVED', 1, NULL,
   DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY)),
  (3, 3, 9, '200000002', '测试用户Bob', 'APPROVED', 1, NULL,
   DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY));

UPDATE users u
JOIN verification_reviews r ON r.user_id = u.id
SET u.auth_status = CASE WHEN r.status = 'PENDING' THEN 'REVIEWING' ELSE r.status END,
    u.student_id = CASE WHEN r.status = 'APPROVED' THEN r.submitted_student_id END,
    u.real_name = CASE WHEN r.status = 'APPROVED' THEN r.submitted_real_name END,
    u.updated_at = COALESCE(r.reviewed_at, r.created_at);

-- ---------------------------------------------------------------------
-- 5. pickup_requests 代取请求（报酬积分均为 0）
--      id=1  WAITING_ACCEPT  alice 发布，大厅可见，bob 可接单
--      id=2  IN_PROGRESS     alice 发布 / bob 接单
--      id=3  COMPLETED       alice 发布 / bob 接单
--                            （演示评价入口：仅灌 bob→alice 一条评价，
--                             alice→bob 的入口留空，可现场演示提交评价）
--      id=4  COMPLETED       alice 发布 / bob 接单
--                            （已双方互评的历史单，演示双方信誉/好评率展示）
-- ---------------------------------------------------------------------
INSERT INTO pickup_requests
(id, publisher_id, acceptor_id, campus, pickup_location, delivery_location, item_description,
 reward_amount, pickup_credential_file_id, completion_proof_file_id,
 status, cancel_reason, cancel_detail, accept_deadline, accepted_at, completed_at, cancelled_at, created_at, updated_at)
VALUES
    (1, 2, NULL, 'XIANLIN', '菜鸟驿站(仙林)', '宿舍14栋', '一个快递盒，约2kg，请轻拿轻放',
     0, 2, NULL,
     'WAITING_ACCEPT', NULL, NULL, DATE_ADD(NOW(), INTERVAL 2 DAY), NULL, NULL, NULL, NOW(), NOW()),
    (2, 2, 3, 'XIANLIN', '京东快递点(仙林)', '教学楼A座', '文件袋，含书籍若干',
     0, 3, NULL,
     'IN_PROGRESS', NULL, NULL, DATE_ADD(NOW(), INTERVAL 1 DAY), NOW(), NULL, NULL, NOW(), NOW()),
    (3, 2, 3, 'GULOU', '丰巢柜(鼓楼)', '图书馆门口', '小型包裹，已完成代取',
     0, 4, 5,
     'COMPLETED', NULL, NULL, DATE_ADD(NOW(), INTERVAL -1 DAY), DATE_ADD(NOW(), INTERVAL -2 HOUR), DATE_ADD(NOW(), INTERVAL -1 HOUR), NULL, NOW(), NOW()),
    (4, 2, 3, 'XIANLIN', '中通快递(仙林)', '宿舍9栋', '一箱牛奶，已完成代取并双方互评',
     0, 6, 7,
     'COMPLETED', NULL, NULL, DATE_ADD(NOW(), INTERVAL -3 DAY), DATE_ADD(NOW(), INTERVAL -50 HOUR), DATE_ADD(NOW(), INTERVAL -48 HOUR), NULL, NOW(), NOW());

-- ---------------------------------------------------------------------
-- 6. evaluations 评价（仅针对 COMPLETED 代取）
--    唯一约束 uk_evaluations_once(pickup_id, reviewer_id)：
--      同一代取中同一评价者只能评一次。reviewee_role 记录【被评价人】在该单中的角色。
--      差评(BAD)的 content 业务层要求非空，种子里 BAD 均带原因说明。
--
--    代取 id=3：仅 bob→alice 一条，alice→bob 故意留空（演示提交评价入口）。
--    代取 id=4：alice↔bob 双方互评齐全（演示双方好评率/评价列表展示）。
-- ---------------------------------------------------------------------
INSERT INTO evaluations
(id, pickup_id, reviewer_id, reviewee_id, reviewee_role, rating_level, content, created_at, updated_at)
VALUES
    -- 代取 id=3：bob(接单方,3) 评 alice(发布方,2)，被评价人角色 PUBLISHER
    (1, 3, 3, 2, 'PUBLISHER', 'GOOD', '发布方沟通清晰，地址准确，合作愉快。',
     DATE_ADD(NOW(), INTERVAL -30 MINUTE), DATE_ADD(NOW(), INTERVAL -30 MINUTE)),
    -- 代取 id=4：bob(接单方,3) 评 alice(发布方,2)，被评价人角色 PUBLISHER
    (2, 4, 3, 2, 'PUBLISHER', 'GOOD', '物品好取，备注详细，发布方很靠谱。',
     DATE_ADD(NOW(), INTERVAL -47 HOUR), DATE_ADD(NOW(), INTERVAL -47 HOUR)),
    -- 代取 id=4：alice(发布方,2) 评 bob(接单方,3)，被评价人角色 ACCEPTOR
    (3, 4, 2, 3, 'ACCEPTOR', 'GOOD', '接单方送达及时，态度很好，下次还找他。',
     DATE_ADD(NOW(), INTERVAL -47 HOUR), DATE_ADD(NOW(), INTERVAL -47 HOUR));

-- ---------------------------------------------------------------------
-- 7. notifications 站内通知（与评价业务一致：评价创建后通知被评价人）
-- ---------------------------------------------------------------------
INSERT INTO notifications (id, receiver_id, type, title, content, business_type, business_id, is_read, created_at, updated_at)
SELECT id, reviewee_id, 'EVALUATION', '收到一条新评价', '您在一次代取服务中收到了新的评价。',
       'EVALUATION', id, id <> 1, created_at, created_at
FROM evaluations;

-- ---------------------------------------------------------------------
-- 8. point_transactions 积分流水
--    alice / bob 各一条认证赠送 +100（balance_after=100，与 point_accounts.balance 一致）。
--    演示「我的积分」流水展示；relatedPickupId 为空（非代取相关）。
-- ---------------------------------------------------------------------
INSERT INTO point_transactions (user_id, type, amount, balance_after, created_at, updated_at)
SELECT user_id, 'EARN_VERIFICATION', 100, 100, reviewed_at, reviewed_at
FROM verification_reviews WHERE status = 'APPROVED';

UPDATE point_accounts a
JOIN (SELECT user_id, SUM(amount) AS balance FROM point_transactions GROUP BY user_id) t
  ON t.user_id = a.user_id
SET a.balance = t.balance;

-- ---------------------------------------------------------------------
-- 完成。可执行以下查询确认：
--   SELECT u.username, a.balance FROM users u JOIN point_accounts a ON a.user_id = u.id;
--   SELECT id, publisher_id, acceptor_id, status FROM pickup_requests;
--   SELECT id, user_id, status FROM verification_reviews;
--   SELECT id, pickup_id, reviewer_id, reviewee_id, reviewee_role, rating_level FROM evaluations;
--   SELECT id, receiver_id, type, business_id, is_read FROM notifications;
--   SELECT id, user_id, type, amount, balance_after FROM point_transactions;
-- ---------------------------------------------------------------------
