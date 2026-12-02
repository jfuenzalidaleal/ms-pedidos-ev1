package com.pedidos670.pedidos.event;

import java.time.LocalDateTime;
import java.util.UUID;

public record PedidoAnalyticsEvent(

        UUID eventId,

        String eventType,

        Long pedidoId,

        Long productoId,

        Integer cantidad,

        LocalDateTime occurredAt

) {
}