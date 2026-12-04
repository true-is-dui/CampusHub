package com.campushub.point.service;

import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.point.dto.CheckInResult;
import com.campushub.point.dto.PointTransactionItem;
import com.campushub.point.enums.PointTransactionType;

/** 积分服务维护账户、每日签到记录和流水，积分变动与对应业务操作在同一事务内提交。 */
public interface PointService {

    /** 注册用户时在同一事务内创建零余额账户。 */
    void openAccount(Long userId);

    /**
     * 实名认证通过后赠送初始积分（当前 MVP 100）。由认证审核模块在审核通过时调用，
     * 处于该流程的事务内；写 {@code EARN_VERIFICATION} 流水。每学号仅一次的去重由调用方
     * （认证通过本身每学号一次）保证，本方法只负责加分与留痕。
     */
    void grantInitialPoints(Long userId);

    /**
     * 每日首次签到赠送积分（当前 MVP 5），按用户和北京时间自然日去重；
     * 当日已签到抛业务冲突（409 {@code ALREADY_CHECKED_IN_TODAY}）。写 {@code EARN_CHECK_IN} 流水。
     *
     * @return 本次获得积分与签到后余额
     */
    CheckInResult checkIn(Long userId);

    /** 查询用户当前积分余额。 */
    long getBalance(Long userId);

    /**
     * 发布有报酬代取时扣减发布方积分；余额不足抛 409 {@code INSUFFICIENT_POINTS}（不写流水）。
     * 写 {@code SPEND_PUBLISH} 流水（amount 为负）。须在发布事务内调用。
     */
    void spendForPublish(Long userId, long amount, Long pickupId);

    /**
     * 取消有报酬代取（待接单阶段）时退回发布方积分，写 {@code REFUND_CANCEL} 流水（正数）。
     * 须在取消事务内调用。
     */
    void refundForCancel(Long userId, long amount, Long pickupId);

    /**
     * 确认完成时把报酬积分转入接单方账户，写接单方 {@code INCOME_COMPLETE} 流水（正数）。
     *
     * <p>发布方的扣减已在发布时记 {@code SPEND_PUBLISH}，故完成时只对接单方入账，不再二次扣减
     * 发布方（与 class_design.md「SPEND 已在发布时记，完成记 INCOME_COMPLETE」一致）。
     */
    Long creditOnComplete(Long receiverId, long amount, Long pickupId);

    /**
     * 分页查询用户积分流水，可按流水类型筛选（{@code type} 为 null 查全部），按创建时间倒序。
     */
    PageResult<PointTransactionItem> queryTransactions(Long userId, PointTransactionType type, PageQuery pageQuery);

    PointTransactionItem pointTransaction(Long userId, Long transactionId);
}
