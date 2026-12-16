package cl.duoc.pedidos360.events;

/** Contrato de enrutamiento RabbitMQ compartido entre productor y consumidor. */
public final class RabbitRoutes {
    private RabbitRoutes() {}

    public static final String DIRECT = "pedidos.exchange";
    public static final String TOPIC = "pedidos.topic";
    public static final String DLX = "pedidos.dlx";
    public static final String EVENTS_QUEUE = "pedidos.events.queue";
    public static final String APPROVED_QUEUE = "pedidos.aprobaciones.queue";
    public static final String REJECTED_QUEUE = "pedidos.rechazos.queue";
    public static final String EVENTS_DLQ = "pedidos.dlq";
    public static final String APPROVED_DLQ = "pedidos.aprobaciones.dlq";
    public static final String REJECTED_DLQ = "pedidos.rechazos.dlq";
    public static final String EVENTS_KEY = "pedidos.event";
    public static final String APPROVED_KEY = "pedidos.decision.aprobado";
    public static final String REJECTED_KEY = "pedidos.decision.rechazado";
    public static final String APPROVED_PATTERN = "pedidos.*.aprobado";
    public static final String REJECTED_PATTERN = "pedidos.*.rechazado";
    public static final String EVENTS_ERROR = "pedidos.error";
    public static final String APPROVED_ERROR = "pedidos.aprobaciones.error";
    public static final String REJECTED_ERROR = "pedidos.rechazos.error";

    public record Route(String exchange, String key) {}

    public static Route forEvent(String tipo) {
        return switch (tipo) {
            case "PEDIDO_CREADO", "PEDIDO_EDITADO", "PEDIDO_ELIMINADO" -> new Route(DIRECT, EVENTS_KEY);
            case "PEDIDO_APROBADO" -> new Route(TOPIC, APPROVED_KEY);
            case "PEDIDO_RECHAZADO" -> new Route(TOPIC, REJECTED_KEY);
            default -> throw new IllegalArgumentException("Tipo de evento no soportado: " + tipo);
        };
    }
}
