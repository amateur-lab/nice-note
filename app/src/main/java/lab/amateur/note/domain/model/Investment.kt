package lab.amateur.note.domain.model

/**
 * 投资买卖方向：仅用于区分投资账户现金是流出（买入）还是流入（卖出）。
 * 落库时由分录方向表达：买入为 CREDIT，卖出为 DEBIT。
 */
enum class TradeSide {
    BUY,
    SELL,
}
