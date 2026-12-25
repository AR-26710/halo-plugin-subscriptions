package i.firefly.subscriptions.common;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * 展示用时间换算工具：统一把存储的 UTC 时间换算到运行环境的本地时区。
 *
 * <p>资源中保存的是 UTC 瞬时值，直接输出会与用户填写的本地时间相差一个时区偏移，展示时必须换算。
 *
 * @author firefly
 */
public final class LocalTimes {

    private LocalTimes() {}

    /**
     * 将带偏移的时间换算为本地时区表示，瞬时值不变。
     *
     * @param value 待换算时间，可为 {@code null}
     * @return 本地时区表示的时间，入参为 {@code null} 时返回 {@code null}
     */
    public static OffsetDateTime local(OffsetDateTime value) {
        return value == null
                ? null
                : value.atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
    }

    /**
     * 将瞬时值换算为本地时区表示。
     *
     * @param value 待换算时间，可为 {@code null}
     * @return 本地时区表示的时间，入参为 {@code null} 时返回 {@code null}
     */
    public static OffsetDateTime local(Instant value) {
        return value == null ? null : value.atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }
}
