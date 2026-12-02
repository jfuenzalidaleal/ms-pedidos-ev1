package com.pedidos670.pedidos.service;

import com.pedidos670.pedidos.event.PedidoAnalyticsEvent;
import com.pedidos670.pedidos.messaging.KafkaNames;
import com.pedidos670.pedidos.model.Order;
import com.pedidos670.pedidos.model.OrderItem;
import com.pedidos670.pedidos.model.OrderStatus;
import com.pedidos670.pedidos.repository.OrderRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;

    private final PedidoEventPublisher pedidoEventPublisher;

    private final ApplicationEventPublisher applicationEventPublisher;

    public OrderService(
            OrderRepository orderRepository,
            PedidoEventPublisher pedidoEventPublisher,
            ApplicationEventPublisher applicationEventPublisher
    ) {

        this.orderRepository = orderRepository;

        this.pedidoEventPublisher = pedidoEventPublisher;

        this.applicationEventPublisher = applicationEventPublisher;
    }

    public List<Order> obtenerTodos() {

        return orderRepository.findAll();
    }

    public List<Order> obtenerPorCliente(String clienteId) {

        return orderRepository.findByClienteId(clienteId);
    }

    public Order obtenerPorId(Long id) {

        return orderRepository.findById(id)

                .orElseThrow(() ->

                        new RuntimeException(

                                "Pedido no encontrado con ID: " + id

                        )
                );
    }

    // Seguimiento público por código (ej: P360-AB12CD)
    public Optional<Order> obtenerPorCodigoSeguimiento(String codigo) {

        return orderRepository.findByCodigoSeguimiento(codigo);
    }

    @Transactional
    public Order crearPedido(Order order) {

        order.setEstado(OrderStatus.CREADO);

        order.setFechaCreacion(LocalDateTime.now());

        double total = order.getItems()
                .stream()
                .mapToDouble(item ->
                        item.getPrecioUnitario() * item.getCantidad()
                )
                .sum();

        order.setTotal(total);

        return orderRepository.save(order);
    }

    @Transactional
    public Order cambiarEstado(
            Long id,
            OrderStatus nuevoEstado
    ) {

        Order order = obtenerPorId(id);

        OrderStatus estadoActual = order.getEstado();

        if (nuevoEstado == OrderStatus.CANCELADO) {

            throw new IllegalStateException(

                    "La cancelación debe realizarse mediante el endpoint de cancelar pedido"

            );
        }

        if (!esTransicionValida(estadoActual, nuevoEstado)) {

            throw new IllegalStateException(

                    "Transición de estado no permitida: de "
                            + estadoActual
                            + " a "
                            + nuevoEstado

            );
        }

        order.setEstado(nuevoEstado);

        Order guardado = orderRepository.save(order);

        if (
                estadoActual == OrderStatus.CREADO
                        && nuevoEstado == OrderStatus.ACEPTADO
        ) {

            for (OrderItem item : guardado.getItems()) {

                // RabbitMQ:
                // Mensajería operacional para descontar stock.

                pedidoEventPublisher.publicarPedidoAceptado(

                        guardado.getId(),

                        item.getProductoId(),

                        item.getCantidad()
                );

                // Kafka:
                // Evento analítico que se publicará
                // después del commit de PostgreSQL.

                publicarEventoAnalitico(

                        guardado.getId(),

                        item.getProductoId(),

                        item.getCantidad()
                );
            }
        }

        return guardado;
    }

    @Transactional
    public Order cancelarPedido(Long id) {

        Order order = obtenerPorId(id);

        if (order.getEstado() != OrderStatus.CREADO) {

            throw new IllegalStateException(

                    "Solo se puede cancelar un pedido que esté en estado CREADO"

            );
        }

        order.setEstado(OrderStatus.CANCELADO);

        return orderRepository.save(order);
    }

    @Transactional
    public Order cancelarPedidoAdmin(Long id) {

        Order order = obtenerPorId(id);

        if (order.getEstado() == OrderStatus.CANCELADO) {

            throw new IllegalStateException(

                    "El pedido ya se encuentra cancelado"

            );
        }

        if (order.getEstado() == OrderStatus.ENTREGADO) {

            throw new IllegalStateException(

                    "No se puede cancelar un pedido que ya fue entregado"

            );
        }

        order.setEstado(OrderStatus.CANCELADO);

        return orderRepository.save(order);
    }

    private void publicarEventoAnalitico(
            Long pedidoId,
            Long productoId,
            Integer cantidad
    ) {

        PedidoAnalyticsEvent evento =

                new PedidoAnalyticsEvent(

                        UUID.randomUUID(),

                        KafkaNames.PEDIDO_ACEPTADO_EVENT,

                        pedidoId,

                        productoId,

                        cantidad,

                        LocalDateTime.now()

                );

        applicationEventPublisher.publishEvent(evento);
    }

    private boolean esTransicionValida(
            OrderStatus actual,
            OrderStatus nuevo
    ) {

        if (actual == nuevo) {

            return false;
        }

        switch (actual) {

            case CREADO:

                return nuevo == OrderStatus.ACEPTADO;

            case ACEPTADO:

                return nuevo == OrderStatus.EN_PREPARACION;

            case EN_PREPARACION:

                return nuevo == OrderStatus.DESPACHADO;

            case DESPACHADO:

                return nuevo == OrderStatus.ENTREGADO;

            case ENTREGADO:

            case CANCELADO:

            default:

                return false;
        }
    }
}