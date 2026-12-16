"""Prueba de integracion E2E exclusivamente para un Compose local de EFT."""
import base64
import json
import os
import subprocess
import time
import urllib.request
import uuid
from urllib.parse import quote, urlencode
from urllib.error import HTTPError

API = "http://127.0.0.1:8080"
RABBIT = "http://127.0.0.1:15674/api"
KAFKA = "http://127.0.0.1:8085/kafka"
RABBIT_ADMIN = "http://127.0.0.1:8082/api/rabbitmq"
QUEUES = {
    "pedidos.events.queue": ("pedidos.dlq", "pedidos.error"),
    "pedidos.aprobaciones.queue": ("pedidos.aprobaciones.dlq", "pedidos.aprobaciones.error"),
    "pedidos.rechazos.queue": ("pedidos.rechazos.dlq", "pedidos.rechazos.error"),
}
AUTH = "Basic " + base64.b64encode(
    ("admin:" + os.environ.get("LOCAL_RABBIT_PASSWORD", "admin123")).encode()
).decode()


def req(url, method="GET", body=None):
    headers = {"Content-Type": "application/json"}
    if url.startswith(RABBIT):
        headers["Authorization"] = AUTH
    with urllib.request.urlopen(
        urllib.request.Request(url, data=None if body is None else json.dumps(body).encode(),
                               headers=headers, method=method), timeout=15
    ) as res:
        content_type = res.headers.get_content_type()
        return json.loads(res.read()) if content_type == "application/json" or content_type.endswith("+json") else True


def wait(label, condition, seconds=180):
    deadline = time.monotonic() + seconds
    last = None
    while time.monotonic() < deadline:
        try:
            if condition():
                print("OK:", label, flush=True)
                return
        except Exception as ex:
            last = ex
        time.sleep(3)
    raise RuntimeError(f"{label}: no verificado; ultimo error={last}")


def rabbit_queue(name):
    return req(RABBIT + "/queues/%2F/" + quote(name, safe=""))


def ack_count(name):
    return rabbit_queue(name).get("message_stats", {}).get("ack", 0)


def topology():
    nodes = req(RABBIT + "/nodes")
    if len(nodes) != 2 or not all(n["running"] for n in nodes):
        return False
    for name, (dlq, key) in QUEUES.items():
        q = rabbit_queue(name)
        d = rabbit_queue(dlq)
        if not (q["durable"] and d["durable"] and q["consumers"] >= 1
                and q["arguments"]["x-dead-letter-exchange"] == "pedidos.dlx"
                and q["arguments"]["x-dead-letter-routing-key"] == key):
            return False
    return (req(RABBIT + "/exchanges/%2F/pedidos.exchange")["type"] == "direct"
            and req(RABBIT + "/exchanges/%2F/pedidos.topic")["type"] == "topic")


def topics():
    for topic in ("pedidos.eventos.v1", "pedidos.auditoria.v1"):
        data = req(KAFKA + "/topics/" + topic)
        if (len(data["partitions"]) != 3 or
                any(len(p["replicas"]) != 3 or len(p["isr"]) < 2 for p in data["partitions"])):
            return False
    return True


def zk_quorum():
    modes = []
    for n in range(1, 4):
        # srvr es una consulta de estado, no cambia los datos del servidor.
        out = subprocess.run(
            ["docker", "compose", "exec", "-T", f"zookeeper-{n}", "bash", "-lc",
             "timeout 8 bash -c 'exec 3<>/dev/tcp/127.0.0.1/2181; printf srvr >&3; cat <&3'"],
            capture_output=True, text=True, timeout=15,
        ).stdout
        if "Mode: leader" in out:
            modes.append("leader")
        elif "Mode: follower" in out:
            modes.append("follower")
    return modes.count("leader") == 1 and modes.count("follower") == 2


def rabbit_admin_test(marker):
    q, x, key = "eft.test." + marker, "eft.exchange." + marker, "eft.key"
    params = lambda **values: "?" + urlencode(values)
    binding = params(queueName=q, exchangeName=x, routingKey=key)
    req(RABBIT_ADMIN + "/queues" + params(queueName=q), "POST")
    try:
        req(RABBIT_ADMIN + "/exchanges" + params(exchangeName=x, type="topic"), "POST")
        try:
            req(RABBIT_ADMIN + "/bindings" + binding, "POST")
            links = req(RABBIT + "/bindings/%2F/e/" + quote(x, safe="") + "/q/" + quote(q, safe=""))
            assert any(link["routing_key"] == key for link in links), "No figura binding creado"
            assert req(RABBIT + "/exchanges/%2F/" + quote(x, safe=""))["type"] == "topic"
            req(RABBIT_ADMIN + "/bindings" + binding, "DELETE")
            assert req(RABBIT + "/bindings/%2F/e/" + quote(x, safe="") + "/q/" + quote(q, safe="")) == []
        finally:
            req(RABBIT_ADMIN + "/exchanges/" + quote(x, safe=""), "DELETE")
    finally:
        req(RABBIT_ADMIN + "/queues/" + quote(q, safe=""), "DELETE")
    for url in (RABBIT + "/queues/%2F/" + quote(q, safe=""), RABBIT + "/exchanges/%2F/" + quote(x, safe="")):
        try:
            req(url)
        except HTTPError as ex:
            assert ex.code == 404
        else:
            raise AssertionError("No se elimino " + url)
    print("OK: Rabbit Admin creo y elimino cola, exchange Topic y binding", flush=True)


def kafka_admin_test(marker):
    name = "pedidos.eft.test." + marker
    url = KAFKA + "/topics/" + name
    req(KAFKA + "/topics", "POST", {"name": name, "partitions": 1, "replicationFactor": 3, "configs": {"retention.ms": "120000"}})
    try:
        assert len(req(url)["partitions"]) == 1
        req(url + "/configs", "PUT", {"retention.ms": "240000"})
        req(url + "/partitions", "PUT", {"total": 3})
        wait("Kafka Admin modifica configuracion y particiones", lambda:
             len(req(url)["partitions"]) == 3 and req(url)["configs"]["retention.ms"] == "240000", seconds=45)
    finally:
        req(url, "DELETE")
    wait("Kafka Admin elimina topico temporal", lambda: name not in req(KAFKA + "/topics"), seconds=45)


def create(desc):
    return req(API + "/pedidos", "POST", {"descripcion": desc})["id"]


def decide(order, action):
    req(API + f"/pedidos/{order}/{action}", "PUT", {"comentario": "Prueba EFT"})


def dlq_has(name, marker):
    # Se usa ack_requeue_true para inspeccionar sin borrar el mensaje de error.
    rows = req(RABBIT + "/queues/%2F/" + quote(name, safe="") + "/get", "POST", {
        "count": 100, "ackmode": "ack_requeue_true", "encoding": "auto", "truncate": 50000
    })
    return any(marker in row.get("payload", "") for row in rows)


if __name__ == "__main__":
    wait("ZooKeeper: 1 lider y 2 seguidores", zk_quorum)
    wait("RabbitMQ: 2 nodos, 3 colas con consumidores, 3 DLQ, Direct y Topic", topology)
    wait("Kafka: 2 topicos con 3 particiones y 3 replicas cada uno", topics)
    wait("Kafka UI", lambda: req("http://127.0.0.1:8090/"))
    wait("Backend", lambda: req(API + "/actuator/health")["status"] == "UP")
    initial = {q: ack_count(q) for q in QUEUES}
    marker = uuid.uuid4().hex[:12]
    order1 = create("EFT normal " + marker)
    decide(order1, "aprobar")
    order2 = create("EFT normal " + marker)
    decide(order2, "rechazar")
    wait("ACK de mensajes validos en los tres flujos", lambda: all(
        ack_count(q) > before for q, before in initial.items()))
    wait("Auditoria Kafka: creacion y aprobacion", lambda: req(
        "http://127.0.0.1:8084/auditoria/eventos?pedidoId=" + str(order1)
    )["totalElements"] >= 2)
    wait("Reporteria Kafka", lambda: req("http://127.0.0.1:8083/reportes/metricas")["totalEventos"] >= 4)

    # La palabra ERROR activa el fallo controlado existente, no una falla inventada.
    error = "ERROR EFT " + marker
    decide(create(error), "aprobar")
    decide(create(error), "rechazar")
    for dlq, _ in QUEUES.values():
        wait("Mensaje rechazado tras reintentos en " + dlq, lambda name=dlq: dlq_has(name, marker))
    for dlq, _ in QUEUES.values():
        rows = req(RABBIT_ADMIN + "/dlq/inspect?" + urlencode({"queueName": dlq}), "POST")
        assert rows and any(row["eventId"] != "sin-id" and row["causa"] == "rejected" for row in rows)
        wait("DLQ conserva mensaje tras inspeccion: " + dlq, lambda name=dlq: dlq_has(name, marker))
    logs = subprocess.run(["docker", "compose", "logs", "rabbitmq-admin"], capture_output=True, text=True, check=True).stdout
    assert all("DLQ_INSPECTED cola=" + dlq in logs for dlq, _ in QUEUES.values()), "Faltan logs de inspeccion DLQ"
    print("OK: mensajes inspeccionados y registrados desde las tres DLQ, sin eliminarlos", flush=True)
    rabbit_admin_test(marker)
    kafka_admin_test(marker)
    print("PRUEBA E2E COMPLETADA", flush=True)
