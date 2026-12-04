package com.nicenote.domain.exception

/**
 * 投资卖出数量超过当前持仓，或修改/删除历史交易导致后续交易无法重放时抛出。
 */
class InsufficientHoldingException(
    message: String = "持仓数量不足",
) : IllegalStateException(message)
