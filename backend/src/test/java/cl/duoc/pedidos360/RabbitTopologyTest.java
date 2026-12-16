package cl.duoc.pedidos360;

import cl.duoc.pedidos360.events.RabbitRoutes;
import cl.duoc.pedidos360.messaging.RabbitMessagingConfig;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.*;
import java.util.Map;
import java.util.stream.Collectors;

import static cl.duoc.pedidos360.events.RabbitRoutes.*;
import static org.assertj.core.api.Assertions.*;

class RabbitTopologyTest {
    @Test void routesEveryBusinessEventExactlyOnce() {
        for (String event : new String[]{"PEDIDO_CREADO", "PEDIDO_EDITADO", "PEDIDO_ELIMINADO"})
            assertThat(RabbitRoutes.forEvent(event)).isEqualTo(new RabbitRoutes.Route(DIRECT, EVENTS_KEY));
        assertThat(RabbitRoutes.forEvent("PEDIDO_APROBADO")).isEqualTo(new RabbitRoutes.Route(TOPIC, APPROVED_KEY));
        assertThat(RabbitRoutes.forEvent("PEDIDO_RECHAZADO")).isEqualTo(new RabbitRoutes.Route(TOPIC, REJECTED_KEY));
        assertThatThrownBy(() -> RabbitRoutes.forEvent("INVALIDO")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void declaresThreeQueuesWithIndependentDeadLetters() {
        var elements = new RabbitMessagingConfig().pedidosTopology().getDeclarables();
        var queues = elements.stream().filter(Queue.class::isInstance).map(Queue.class::cast)
            .collect(Collectors.toMap(Queue::getName, q -> q));
        assertThat(queues.keySet()).containsExactlyInAnyOrder(EVENTS_QUEUE, APPROVED_QUEUE, REJECTED_QUEUE,
            EVENTS_DLQ, APPROVED_DLQ, REJECTED_DLQ);
        Map.of(EVENTS_QUEUE, EVENTS_ERROR, APPROVED_QUEUE, APPROVED_ERROR, REJECTED_QUEUE, REJECTED_ERROR)
            .forEach((name, key) -> {
                assertThat(queues.get(name).isDurable()).isTrue();
                assertThat(queues.get(name).getArguments()).containsEntry("x-dead-letter-exchange", DLX)
                    .containsEntry("x-dead-letter-routing-key", key);
            });
        var exchanges = elements.stream().filter(Exchange.class::isInstance).map(Exchange.class::cast)
            .collect(Collectors.toMap(Exchange::getName, Exchange::getType));
        assertThat(exchanges).containsEntry(DIRECT,"direct").containsEntry(TOPIC,"topic").containsEntry(DLX,"direct");
        var bindings = elements.stream().filter(Binding.class::isInstance).map(Binding.class::cast)
            .collect(Collectors.toMap(Binding::getDestination, Binding::getRoutingKey));
        assertThat(bindings).containsExactlyInAnyOrderEntriesOf(Map.of(
            EVENTS_QUEUE, EVENTS_KEY, APPROVED_QUEUE, APPROVED_PATTERN, REJECTED_QUEUE, REJECTED_PATTERN,
            EVENTS_DLQ, EVENTS_ERROR, APPROVED_DLQ, APPROVED_ERROR, REJECTED_DLQ, REJECTED_ERROR));
    }
}
