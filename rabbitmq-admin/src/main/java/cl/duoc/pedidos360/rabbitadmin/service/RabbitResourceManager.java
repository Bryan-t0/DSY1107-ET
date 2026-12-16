package cl.duoc.pedidos360.rabbitadmin.service;

import java.util.Properties;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.core.Exchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.stereotype.Service;

@Service
public class RabbitResourceManager {

  private final RabbitAdmin rabbitAdmin;

  public RabbitResourceManager(RabbitAdmin rabbitAdmin) {
    this.rabbitAdmin = rabbitAdmin;
  }

  public void createQueue(String queueName) {

    Queue queue = new Queue(
        queueName,
        true,
        false,
        false
    );

    rabbitAdmin.declareQueue(queue);
  }

  public void deleteQueue(String queueName) {
    rabbitAdmin.deleteQueue(queueName);
  }

  public void createExchange(String exchangeName) {
    createExchange(exchangeName, "direct");
  }

  public void createExchange(String exchangeName, String type) {
    Exchange exchange = switch (type) {
      case "direct" -> new DirectExchange(exchangeName, true, false);
      case "topic" -> new TopicExchange(exchangeName, true, false);
      default -> throw new IllegalArgumentException("Tipo de exchange no soportado");
    };
    rabbitAdmin.declareExchange(exchange);
  }

  public void deleteExchange(String exchangeName) {
    rabbitAdmin.deleteExchange(exchangeName);
  }

  public void createBinding(
      String queueName,
      String exchangeName,
      String routingKey) {

    Binding binding = new Binding(queueName, Binding.DestinationType.QUEUE,
        exchangeName, routingKey, null);

    rabbitAdmin.declareBinding(binding);
  }

  public void deleteBinding(
      String queueName,
      String exchangeName,
      String routingKey) {

    Binding binding = new Binding(queueName, Binding.DestinationType.QUEUE,
        exchangeName, routingKey, null);

    rabbitAdmin.removeBinding(binding);
  }

  public Properties getQueueInfo(
      String queueName) {

    return rabbitAdmin.getQueueProperties(
        queueName
    );
  }

  public void purgeQueue(String queueName) {

    rabbitAdmin.purgeQueue(
        queueName,
        false
    );
  }
}