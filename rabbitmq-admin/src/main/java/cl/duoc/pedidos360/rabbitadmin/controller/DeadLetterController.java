package cl.duoc.pedidos360.rabbitadmin.controller;

import cl.duoc.pedidos360.rabbitadmin.service.DeadLetterInspector;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rabbitmq/dlq")
public class DeadLetterController {
    private final DeadLetterInspector inspector;
    public DeadLetterController(DeadLetterInspector inspector) { this.inspector = inspector; }

    @PostMapping("/inspect")
    public ResponseEntity<?> inspect(@RequestParam String queueName, @RequestParam(defaultValue="10") int limit) {
        try {
            return ResponseEntity.ok(inspector.inspect(queueName, limit));
        } catch (IllegalArgumentException invalid) {
            return ResponseEntity.badRequest().body(invalid.getMessage());
        }
    }
}
