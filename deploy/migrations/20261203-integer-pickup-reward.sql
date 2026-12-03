-- 在部署整数积分模型前，对现有 CampusHub 库执行一次。
-- 先验证现存报酬均为整数，并阻止迁移期间写入小数；原有应用可继续读取整数列。
ALTER TABLE pickup_requests
    ADD CONSTRAINT chk_pickup_reward_integral
        CHECK (reward_amount IS NULL OR reward_amount = FLOOR(reward_amount));

ALTER TABLE pickup_requests
    DROP CHECK chk_pickup_requests_reward_amount,
    DROP CHECK chk_pickup_reward_integral,
    MODIFY COLUMN reward_amount INT NULL COMMENT '有报酬积分，1-200；无报酬为空',
    ADD CONSTRAINT chk_pickup_requests_reward_amount
        CHECK ((reward_type = 'PAID' AND reward_amount BETWEEN 1 AND 200)
            OR (reward_type = 'UNPAID' AND reward_amount IS NULL));
