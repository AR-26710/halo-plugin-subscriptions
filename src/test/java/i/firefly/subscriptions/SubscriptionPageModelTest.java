package i.firefly.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;

import i.firefly.subscriptions.theme.SubscriptionPageModel;
import i.firefly.subscriptions.vo.SubscriptionVo;
import i.firefly.subscriptions.vo.TransactionVo;
import java.util.List;
import org.junit.jupiter.api.Test;
import run.halo.app.extension.GroupVersionKind;
import run.halo.app.extension.ListResult;
import run.halo.app.extension.Ref;
import run.halo.app.theme.router.ModelConst;

class SubscriptionPageModelTest {

    @Test
    void listModelKeepsTemplateContract() {
        var first = SubscriptionVo.builder().id("sub-1").planName("Netflix").build();
        var second = SubscriptionVo.builder().id("sub-2").planName("Spotify").build();

        var result = new ListResult<>(2, 1, 3, List.of(first, second));
        var model = SubscriptionPageModel.listModel(result);

        assertThat(model).containsEntry("subscriptions", List.of(first, second));
        assertThat(model).containsEntry("subscriptionPage", result);
        assertThat(model).containsEntry("total", 3L);
        assertThat(model).containsEntry("page", 2);
        assertThat(model).containsEntry("size", 1);
        assertThat(model).containsEntry("totalPages", 3L);
        assertThat(model).containsEntry("hasPrevious", true);
        assertThat(model).containsEntry("hasNext", true);
        assertThat(model.get(ModelConst.TEMPLATE_ID)).isEqualTo("plugin:plugin-subscriptions:subscriptions");
    }

    @Test
    void emptyListProducesEmptyModel() {
        var model = SubscriptionPageModel.listModel(new ListResult<>(1, 10, 0, List.of()));

        assertThat(model.get("total")).isEqualTo(0L);
        assertThat(model.get("subscriptions")).isEqualTo(List.of());
        assertThat(model.get("totalPages")).isEqualTo(0L);
    }

    @Test
    void detailModelUsesDetailTemplate() {
        var subscription =
                SubscriptionVo.builder().id("sub-1").planName("Netflix").build();
        var transaction = TransactionVo.builder().id("tx-1").paidAmount(9.99).build();

        var model = SubscriptionPageModel.detailModel(subscription, List.of(transaction));

        assertThat(model).containsEntry("subscription", subscription);
        assertThat(model).containsEntry("transactions", List.of(transaction));
        assertThat(model.get(ModelConst.TEMPLATE_ID)).isEqualTo("plugin:plugin-subscriptions:subscription");
        assertThat(model.get(ModelConst.RESOURCE_REFERENCE))
                .isEqualTo(Ref.of(
                        "sub-1", new GroupVersionKind("subscription.plugin.firefly.i", "v1alpha1", "Subscription")));
    }

    @Test
    void detailModelUsesEmptyTransactionsWhenMissing() {
        var subscription =
                SubscriptionVo.builder().id("sub-1").planName("Netflix").build();

        var model = SubscriptionPageModel.detailModel(subscription, null);

        assertThat(model.get("transactions")).isEqualTo(List.of());
    }
}
