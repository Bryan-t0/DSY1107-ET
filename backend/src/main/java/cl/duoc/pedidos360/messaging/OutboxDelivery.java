package cl.duoc.pedidos360.messaging;
import cl.duoc.pedidos360.events.PedidoEvent;
import cl.duoc.pedidos360.events.RabbitRoutes;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import java.util.concurrent.TimeUnit;
import java.time.Instant;
@Service
public class OutboxDelivery {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(OutboxDelivery.class);
    private final OutboxRepository repository;
    private final KafkaTemplate<String,String> kafka;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    public OutboxDelivery(OutboxRepository repository,KafkaTemplate<String,String> kafka,RabbitTemplate rabbit,ObjectMapper mapper) {
        this.repository=repository; this.kafka=kafka; this.rabbit=rabbit; this.mapper=mapper;
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void deliver(String destination) {
        for (var row:repository.pending(destination,PageRequest.of(0,25))) {
            row.attempts++;
            try {
                if (destination.equals("rabbitmq")) {
                    var event=mapper.readValue(row.payload,PedidoEvent.class);
                    var confirmation=new CorrelationData(row.eventId);
                    var route=RabbitRoutes.forEvent(event.tipo());
                    rabbit.convertAndSend(route.exchange(),route.key(),
                        event.tipo()+"|id="+event.pedidoId()+"|descripcion="+event.descripcion()+"|estado="+event.estado(),
                        message -> {
                            // Identidad estable del evento en RabbitMQ, Kafka y la outbox.
                            message.getMessageProperties().setMessageId(row.eventId);
                            return message;
                        }, confirmation);
                    var ack=confirmation.getFuture().get(5,TimeUnit.SECONDS);
                    if (!ack.isAck() || confirmation.getReturned()!=null) throw new IllegalStateException("RabbitMQ no confirmo una ruta valida");
                } else {
                    // Publica el JSON usando pedidoId como clave para mantener los eventos del pedido en la misma particion.
                    kafka.send(destination,row.pedidoId.toString(),row.payload).get(12,TimeUnit.SECONDS);
                }
                // Marca la entrega despues de obtener confirmacion del destino.
                row.delivered=true; row.deliveredAt=Instant.now();
                log.info("Entregado eventId={} destino={} pedidoId={}",row.eventId,destination,row.pedidoId);
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                log.warn("Pendiente eventId={} destino={} intento={} causa={}",row.eventId,destination,row.attempts,e.toString());
                // Tras agotar el envio, renueva conexiones/metadatos; la outbox conserva el evento.
                if (!destination.equals("rabbitmq") && kafka.getProducerFactory() instanceof org.springframework.kafka.core.DefaultKafkaProducerFactory<?,?> factory)
                    factory.reset();
                break; // Conserva el orden de publicacion en este destino; se reintentara en el siguiente ciclo.
            }
        }
    }
}
