package cl.duoc.pedidos360.notifications.config;

import cl.duoc.pedidos360.events.RabbitRoutes;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static cl.duoc.pedidos360.events.RabbitRoutes.*;

/** La misma topologia se declara en ambos servicios para permitir arranque independiente. */
@Configuration
public class RabbitMessagingConfig {
    @Bean
    public Declarables pedidosTopology() {
        DirectExchange main = new DirectExchange(DIRECT, true, false);
        TopicExchange topic = new TopicExchange(TOPIC, true, false);
        DirectExchange dead = new DirectExchange(DLX, true, false);
        Queue events = queue(EVENTS_QUEUE, EVENTS_ERROR);
        Queue approved = queue(APPROVED_QUEUE, APPROVED_ERROR);
        Queue rejected = queue(REJECTED_QUEUE, REJECTED_ERROR);
        Queue eventsDlq = QueueBuilder.durable(EVENTS_DLQ).build();
        Queue approvedDlq = QueueBuilder.durable(APPROVED_DLQ).build();
        Queue rejectedDlq = QueueBuilder.durable(REJECTED_DLQ).build();

        return new Declarables(main, topic, dead, events, approved, rejected,
            eventsDlq, approvedDlq, rejectedDlq,
            BindingBuilder.bind(events).to(main).with(EVENTS_KEY),
            BindingBuilder.bind(approved).to(topic).with(APPROVED_PATTERN),
            BindingBuilder.bind(rejected).to(topic).with(REJECTED_PATTERN),
            BindingBuilder.bind(eventsDlq).to(dead).with(EVENTS_ERROR),
            BindingBuilder.bind(approvedDlq).to(dead).with(APPROVED_ERROR),
            BindingBuilder.bind(rejectedDlq).to(dead).with(REJECTED_ERROR));
    }

    private Queue queue(String name, String deadKey) {
        return QueueBuilder.durable(name)
            .deadLetterExchange(RabbitRoutes.DLX)
            .deadLetterRoutingKey(deadKey).build();
    }
}
