package cl.duoc.pedidos360.notifications.listener;

import cl.duoc.pedidos360.events.RabbitRoutes;
import com.rabbitmq.client.Channel;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

//CONSUMIDOR
@Component
public class PedidoEventListener {

  private static final Logger log =
      LoggerFactory.getLogger(PedidoEventListener.class);

  private static final int MAX_INTENTOS = 3;
// Consume los tres flujos de negocio: eventos generales, aprobaciones y rechazos.
  @RabbitListener(
      queues = {RabbitRoutes.EVENTS_QUEUE, RabbitRoutes.APPROVED_QUEUE, RabbitRoutes.REJECTED_QUEUE},
      containerFactory = "rabbitListenerContainerFactory"
  )
  public void recibir(
      String mensaje,
      Message message,
      Channel channel) throws IOException {

    long deliveryTag =
        message.getMessageProperties().getDeliveryTag();

    for (int intento = 1;
         intento <= MAX_INTENTOS;
         intento++) {

      try {

        log.info(
            "Procesando cola={} intento {}/{}: {}",
            message.getMessageProperties().getConsumerQueue(),
            intento,
            MAX_INTENTOS,
            mensaje
        );

        procesarMensaje(mensaje);
        // ACK
        channel.basicAck(
            deliveryTag,
            false
        );

        log.info(
            "Mensaje procesado correctamente: {}",
            mensaje
        );

        return;

      } catch (Exception e) {

        log.error(
            "Error procesando mensaje en intento {}: {}",
            intento,
            e.getMessage()
        );

        if (intento < MAX_INTENTOS) {
          esperarAntesDeReintentar(intento);
        }
      }
    }

    log.error(
        "Mensaje rechazado en cola={} despues de {} intentos. Se enviara a su DLQ: {}",
        message.getMessageProperties().getConsumerQueue(),
        MAX_INTENTOS,
        mensaje
    );
    // NACK
    channel.basicNack(
        deliveryTag,
        false,
        false
    );
  }

  private void procesarMensaje(String mensaje) {

    if (mensaje == null || mensaje.isBlank()) {
      throw new IllegalArgumentException(
          "El mensaje esta vacio"
      );
    }

    /*
     * Se utiliza ERROR para probar de forma controlada
     * el flujo de reintentos y Dead Letter Queue.
     */
    if (mensaje.toUpperCase().contains("ERROR")) {
      throw new IllegalStateException(
          "Error simulado para probar DLQ"
      );
    }

    log.info(
        "Notificacion generada para evento: {}",
        mensaje
    );
  }

  private void esperarAntesDeReintentar(
      int intento) {

    try {

      long espera =
          intento * 1000L;

      Thread.sleep(espera);

    } catch (InterruptedException e) {

      Thread.currentThread().interrupt();

      throw new IllegalStateException(
          "Proceso de reintento interrumpido",
          e
      );
    }
  }
}
