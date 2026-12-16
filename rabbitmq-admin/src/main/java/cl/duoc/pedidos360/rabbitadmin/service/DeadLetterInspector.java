package cl.duoc.pedidos360.rabbitadmin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.GetResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/** Inspección bajo demanda de cartas muertas sin eliminarlas de RabbitMQ. */
@Service
public class DeadLetterInspector {
    private static final Logger log = LoggerFactory.getLogger(DeadLetterInspector.class);
    private static final Set<String> DLQS = Set.of("pedidos.dlq", "pedidos.aprobaciones.dlq", "pedidos.rechazos.dlq");
    private final RabbitTemplate template;
    private final ObjectMapper mapper;

    public DeadLetterInspector(RabbitTemplate template, ObjectMapper mapper) {
        this.template = template;
        this.mapper = mapper;
    }

    public record DeadLetter(String eventId, String tipo, String colaOriginal, String causa, int bytes) {}

    public List<DeadLetter> inspect(String queue, int limit) {
        if (!DLQS.contains(queue) || limit < 1 || limit > 25) {
            throw new IllegalArgumentException("Solo las tres DLQ del proyecto, limite entre 1 y 25");
        }
        return template.execute(channel -> {
            var tags = new ArrayList<Long>();
            var records = new ArrayList<DeadLetter>();
            try {
                for (int i = 0; i < limit; i++) {
                    GetResponse message = channel.basicGet(queue, false);
                    if (message == null) break;
                    tags.add(message.getEnvelope().getDeliveryTag());
                    var headers = message.getProps().getHeaders();
                    if (headers == null) headers = Map.of();
                    String eventId = "sin-id", type = "desconocido";
                    if (message.getBody().length <= 65536) {
                        try {
                            var json = mapper.readTree(message.getBody());
                            if (json != null) {
                                eventId = json.path("eventId").asText("sin-id");
                                type = json.path("tipo").asText("desconocido");
                            }
                        } catch (Exception malformed) {
                            type = "mensaje-invalido";
                        }
                    }
                    var record = new DeadLetter(eventId, type,
                        String.valueOf(headers.getOrDefault("x-first-death-queue", "desconocida")),
                        String.valueOf(headers.getOrDefault("x-first-death-reason", "desconocida")),
                        message.getBody().length);
                    records.add(record);
                    // No se incluyen descripción, comentario ni datos de usuario en el registro.
                    log.warn("DLQ_INSPECTED cola={} eventId={} tipo={} origen={} causa={} bytes={}",
                        queue, record.eventId(), record.tipo(), record.colaOriginal(), record.causa(), record.bytes());
                }
                return records;
            } finally {
                // Retener cartas muertas para investigación; la inspección puede alterar el orden.
                for (long tag : tags) channel.basicNack(tag, false, true);
            }
        });
    }
}
