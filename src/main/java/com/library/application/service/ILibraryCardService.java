package com.library.application.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.library.application.model.entity.LibraryCard;
import com.library.application.model.response.CancelCardVO;
import com.library.application.model.response.LibraryCardVO;

/**
 * 借书卡领域服务接口（新增）。
 *
 * @author AlexWang
 */
public interface ILibraryCardService extends IService<LibraryCard> {

    /**
     * 办借书卡：扣除办卡费（配置 library.payment.card-fee）后发卡。
     * 一人一卡由预检查 + 唯一索引 uk_card_active 双重保证。
     */
    LibraryCardVO apply();

    /**
     * 退卡退钱：校验无借阅中图书、无未支付违约金后注销借书卡，
     * 并将钱包全部余额退回原支付渠道（退款流水 type=退卡退款）。
     */
    CancelCardVO cancel();

    /**
     * 查询当前用户的借书卡（不存在返回 null）
     */
    LibraryCardVO getCard();

    /**
     * 查询用户正常状态的借书卡（内部用，借阅前置校验；可能为 null）
     */
    LibraryCard getActiveCard(Long userId);
}
