package i.firefly.subscriptions;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.BenefitType;
import i.firefly.subscriptions.model.Category;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.PaymentMethod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.Tag;
import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.notification.SubscriptionReminderService;
import i.firefly.subscriptions.service.EntitlementPeriodStatusService;
import i.firefly.subscriptions.service.ProviderMigrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.SchemeManager;
import run.halo.app.plugin.PluginContext;

@ExtendWith(MockitoExtension.class)
class SubscriptionsPluginTest {

    @Mock
    PluginContext context;

    @Mock
    SchemeManager schemeManager;

    @Mock
    ProviderMigrationService providerMigrationService;

    @Mock
    EntitlementPeriodStatusService entitlementPeriodStatusService;

    @Mock
    SubscriptionReminderService subscriptionReminderService;

    @InjectMocks
    SubscriptionsPlugin plugin;

    @Test
    void registersAndUnregistersSchemes() {
        when(providerMigrationService.migrateLegacyProviders()).thenReturn(Mono.empty());
        when(entitlementPeriodStatusService.expireOutdatedPeriods()).thenReturn(Flux.empty());
        when(subscriptionReminderService.remindUpcomingPeriods()).thenReturn(Flux.empty());

        // start() 和 stop() 不应该抛出异常
        plugin.start();
        plugin.stop();

        // 验证至少注册了基本的分类扩展，分类资源注册时附带分页与筛选所需索引
        verify(schemeManager).register(eq(Category.class), any());
        verify(schemeManager).register(eq(Model.class), any());
        verify(schemeManager).register(eq(BenefitType.class), any());
        verify(schemeManager).register(eq(PaymentMethod.class), any());
        verify(schemeManager).register(eq(Tag.class), any());
        verify(schemeManager).register(Provider.class);
    }
}
