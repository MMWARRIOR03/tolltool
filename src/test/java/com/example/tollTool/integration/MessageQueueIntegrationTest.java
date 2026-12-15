package com.example.tollTool.integration;

import com.example.tollTool.config.RabbitMQConfig;
import com.example.tollTool.dto.event.LocationUpdateEvent;
import com.example.tollTool.dto.event.TollCalculatedEvent;
import com.example.tollTool.dto.event.PaymentProcessedEvent;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.service.GPSEventPublisher;
import com.example.tollTool.service.PaymentEventPublisher;
import com.example.tollTool.service.TollSystemEventPublisher;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises real broker routing using the exchanges, queues and bindings defined by the application. */
@Testcontainers
class MessageQueueIntegrationTest {
    @Container
    static RabbitMQContainer broker = new RabbitMQContainer("rabbitmq:3.12-management-alpine");
    static CachingConnectionFactory connection;
    static RabbitTemplate template;

    @BeforeAll
    static void declareTopology() {
        connection = new CachingConnectionFactory(broker.getHost(), broker.getAmqpPort());
        connection.setUsername(broker.getAdminUsername());
        connection.setPassword(broker.getAdminPassword());
        var config = new RabbitMQConfig();
        var admin = new RabbitAdmin(connection);
        admin.declareExchange(config.tollSystemExchange());
        admin.declareExchange(config.paymentExchange());
        admin.declareExchange(config.deadLetterExchange());
        admin.declareQueue(config.gpsProcessingQueue());
        admin.declareQueue(config.tollCalculationQueue());
        admin.declareQueue(config.paymentProcessingQueue());
        admin.declareBinding(config.gpsProcessingBinding());
        admin.declareBinding(config.tollCalculationBinding());
        admin.declareBinding(config.paymentProcessingBinding());
        template = config.rabbitTemplate(connection);
        template.setReceiveTimeout(5000);
    }

    @AfterAll
    static void closeConnection() {
        if (connection != null) connection.destroy();
    }

    @Test
    void locationPublisherRoutesToGpsQueue() {
        var location = LocationData.builder().vehicleId("GPS_001").latitude(new BigDecimal("28.61"))
                .longitude(new BigDecimal("77.20")).timestamp(LocalDateTime.now()).build();
        new GPSEventPublisher(template).publishLocationUpdate(location, null, null);
        Object received = template.receiveAndConvert(RabbitMQConfig.GPS_PROCESSING_QUEUE);
        assertInstanceOf(LocationUpdateEvent.class, received);
        assertEquals("GPS_001", ((LocationUpdateEvent) received).getVehicleId());
    }

    @Test
    void tollPublisherRoutesToCalculationQueue() {
        var transaction = transaction();
        new TollSystemEventPublisher(template).publishTollCalculatedEvent(transaction, null);
        Object received = template.receiveAndConvert(RabbitMQConfig.TOLL_CALCULATION_QUEUE);
        assertInstanceOf(TollCalculatedEvent.class, received);
        assertEquals(transaction.getTransactionId().toString(), ((TollCalculatedEvent) received).getTransactionId());
    }

    @Test
    void paymentPublisherRoutesToPaymentQueue() {
        var transaction = transaction();
        new PaymentEventPublisher(template).publishPaymentSuccessEvent(transaction, "UPI", "gateway-1");
        Object received = template.receiveAndConvert(RabbitMQConfig.PAYMENT_PROCESSING_QUEUE);
        assertInstanceOf(PaymentProcessedEvent.class, received);
        assertEquals(transaction.getTransactionId().toString(), ((PaymentProcessedEvent) received).getTransactionId());
    }

    private TollTransaction transaction() {
        return TollTransaction.builder().transactionId(UUID.randomUUID()).vehicleId("GPS_001")
                .totalAmount(new BigDecimal("25.50")).transactionTime(LocalDateTime.now()).build();
    }
}
