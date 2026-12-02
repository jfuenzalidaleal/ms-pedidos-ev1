package com.pedidos670.pedidos.service;

import com.pedidos670.pedidos.event.PedidoAnalyticsEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class PedidoKafkaEventListener {

    private final PedidoKafkaProducer pedidoKafkaProducer;

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT
    )
    public void procesarEvento(PedidoAnalyticsEvent event) {

        log.info(
                "Transacción confirmada | eventId={} | pedidoId={}",
                event.eventId(),
                event.pedidoId()
        );

        pedidoKafkaProducer.publicar(event);
    }
}