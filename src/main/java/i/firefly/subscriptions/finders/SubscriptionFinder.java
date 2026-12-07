package i.firefly.subscriptions.finders;

import i.firefly.subscriptions.vo.SubscriptionVo;
import i.firefly.subscriptions.vo.TransactionVo;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListResult;

/**
 * 供主题模板读取订阅记录的 Finder。
 *
 * <p>在主题中通过 {@code pluginSubscriptionsFinder} 访问，例如 {@code ${pluginSubscriptionsFinder.listAll()}}。
 *
 * @author firefly
 */
public interface SubscriptionFinder {

    /**
     * 列出全部未删除且具有权益周期的订阅记录，按创建时间倒序排列。
     *
     * @return 订阅记录视图对象流，无数据时为空流
     */
    Flux<SubscriptionVo> listAll();

    /**
     * 分页列出未删除且具有权益周期的订阅记录，按创建时间倒序排列。
     *
     * @param page 页码，从 {@code 1} 开始，小于 {@code 1} 时按 {@code 1} 处理
     * @param size 每页数量，小于 {@code 1} 时按 {@code 10} 处理
     * @return 分页结果，无数据时 {@code items} 为空列表
     */
    Mono<ListResult<SubscriptionVo>> list(Integer page, Integer size);

    /**
     * 按名称获取未删除且具有权益周期的订阅记录。
     *
     * @param name 订阅记录名称，即 {@code metadata.name}
     * @return 订阅记录视图对象，不存在、已删除或无权益周期时为空
     */
    Mono<SubscriptionVo> get(String name);

    /**
     * 列出指定订阅已结算的实际支付交易，按交易时间倒序排列。
     *
     * @param subscriptionId 订阅资源名称，即 {@code metadata.name}
     * @return 交易记录视图对象流，无数据时为空流
     */
    Flux<TransactionVo> listTransactions(String subscriptionId);

    /**
     * 统计未删除且具有权益周期的订阅记录数量。
     *
     * @return 订阅记录数量，无数据时为 {@code 0}
     */
    Mono<Long> count();
}
