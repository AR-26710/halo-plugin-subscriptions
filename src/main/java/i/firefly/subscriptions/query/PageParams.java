package i.firefly.subscriptions.query;

/**
 * 分页参数的默认值与边界处理。
 *
 * @author firefly
 */
public final class PageParams {

    /** 默认每页条数，与前端 {@code VPagination} 的初始值保持一致。 */
    public static final int DEFAULT_PAGE_SIZE = 10;

    /** 单页允许的最大条数，避免一次拉取过多数据。 */
    public static final int MAX_PAGE_SIZE = 200;

    private PageParams() {}

    /**
     * 归一化页码，非法值按第一页处理。
     *
     * @param page 页码
     * @return 从 {@code 1} 开始的页码
     */
    public static int normalizePage(Integer page) {
        return page == null || page < 1 ? 1 : page;
    }

    /**
     * 归一化每页条数，非法值取默认值，超过上限时截断。
     *
     * @param size 每页条数
     * @return 合法的每页条数
     */
    public static int normalizeSize(Integer size) {
        if (size == null || size < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
