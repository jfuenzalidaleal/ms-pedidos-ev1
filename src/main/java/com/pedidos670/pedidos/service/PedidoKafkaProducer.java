package com.pedidos670.pedidos.service;

import com.pedidos670.pedidos.event.PedidoAnalyticsEvent;
import com.pedidos670.pedidos.messaging.KafkaNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PedidoKafkaProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.kafka.enabled:false}")
    private boolean kafkaEnabled;

    public void publicar(PedidoAnalyticsEvent event) {

        if (!kafkaEnabled) {

            log.debug(
                    "Publicación Kafka deshabilitada | pedidoId={}",
                    event.pedidoId()
            );

            return;
        }

        String key = String.valueOf(event.pedidoId());

        try {

            kafkaTemplate.send(
                    KafkaNames.PEDIDOS_ANALYTICS_TOPIC,
                    key,
                    event
            ).whenComplete((result, exception) -> {

                if (exception != null) {

                    log.error(
                            "Error publicando evento Kafka | eventId={} | pedidoId={}",
                            event.eventId(),
                            event.pedidoId(),
                            exception
                    );

                    return;
                }

                log.info(
                        "Evento Kafka publicado | topic={} | eventId={} | pedidoId={} | productoId={} | cantidad={} | partition={} | offset={}",
                        result.getRecordMetadata().topic(),
                        event.eventId(),
                        event.pedidoId(),
                        event.productoId(),
                        event.cantidad(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset()
                );
            });

        } catch (RuntimeException exception) {

            log.error(
                    "No fue posible enviar evento Kafka | eventId={} | pedidoId={}",
                    event.eventId(),
                    event.pedidoId(),
                    exception
            );
        }
    }
}