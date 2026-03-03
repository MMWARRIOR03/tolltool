package com.example.tollTool.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.backoff.ExponentialBackOffPolicy;
import org.springframework.retry.policy.SimpleRetryPolicy;
import org.springframework.retry.support.RetryTemplate;

/**
 * RabbitMQ configuration for event-driven messaging in the toll system.
 * Configures exchanges, queues, and routing for GPS processing, toll calculation,
 * payment processing, and fraud detection events.
 */
@Configuration
@EnableRabbit
public class RabbitMQConfig {

    // Exchange names
    public static final String TOLL_SYSTEM_EXCHANGE = "toll.system.exchange";
    public static final String FRAUD_DETECTION_EXCHANGE = "fraud.detection.exchange";
    public static final String PAYMENT_EXCHANGE = "payment.exchange";
    public static final String NOTIFICATION_EXCHANGE = "notification.exchange";
    public static final String USER_EXCHANGE = "user.exchange";

    // Queue names
    public static final String GPS_PROCESSING_QUEUE = "gps.processing.queue";
    public static final String TOLL_CALCULATION_QUEUE = "toll.calculation.queue";
    public static final String PAYMENT_PROCESSING_QUEUE = "payment.processing.queue";
    public static final String FRAUD_DETECTION_QUEUE = "fraud.detection.queue";
    public static final String NOTIFICATION_QUEUE = "notification.queue";
    public static final String TRIP_COMPLETED_QUEUE = "trip.completed.queue";
    public static final String LOW_BALANCE_QUEUE = "balance.low.queue";
    public static final String PAYMENT_PROCESSED_QUEUE = "payment.processed.queue";

    // Dead letter queues
    public static final String GPS_PROCESSING_DLQ = "gps.processing.dlq";
    public static final String TOLL_CALCULATION_DLQ = "toll.calculation.dlq";
    public static final String PAYMENT_PROCESSING_DLQ = "payment.processing.dlq";
    public static final String FRAUD_DETECTION_DLQ = "fraud.detection.dlq";
    public static final String NOTIFICATION_DLQ = "notification.dlq";
    
    // Retry queues
    public static final String GPS_PROCESSING_RETRY_QUEUE = "gps.processing.retry.queue";
    public static final String TOLL_CALCULATION_RETRY_QUEUE = "toll.calculation.retry.queue";
    public static final String PAYMENT_PROCESSING_RETRY_QUEUE = "payment.processing.retry.queue";
    public static final String FRAUD_DETECTION_RETRY_QUEUE = "fraud.detection.retry.queue";
    
    // Error notification queue
    public static final String ERROR_NOTIFICATION_QUEUE = "error.notification.queue";
    
    // Dead letter exchange
    public static final String DEAD_LETTER_EXCHANGE = "toll.system.dlx";

    // Routing keys
    public static final String GPS_UPDATE_ROUTING_KEY = "gps.location.update";
    public static final String GPS_ZONE_ENTRY_ROUTING_KEY = "gps.zone.entry";
    public static final String GPS_ZONE_EXIT_ROUTING_KEY = "gps.zone.exit";
    public static final String GPS_BATCH_PROCESSED_ROUTING_KEY = "gps.batch.processed";
    public static final String GPS_VALIDATION_FAILED_ROUTING_KEY = "gps.validation.failed";
    public static final String GPS_SIGNAL_LOST_ROUTING_KEY = "gps.signal.lost";
    public static final String GPS_SIGNAL_RESTORED_ROUTING_KEY = "gps.signal.restored";
    
    public static final String TOLL_CALCULATED_ROUTING_KEY = "toll.calculated";
    public static final String TRIP_COMPLETED_ROUTING_KEY = "trip.completed";
    
    public static final String PAYMENT_PROCESSED_ROUTING_KEY = "payment.processed";
    public static final String PAYMENT_FAILED_ROUTING_KEY = "payment.failed";
    public static final String PAYMENT_RETRY_ROUTING_KEY = "payment.retry";
    public static final String PAYMENT_TIMEOUT_ROUTING_KEY = "payment.timeout";
    public static final String PAYMENT_GATEWAY_DOWN_ROUTING_KEY = "payment.gateway.down";
    public static final String PAYMENT_GATEWAY_RESTORED_ROUTING_KEY = "payment.gateway.restored";
    public static final String PAYMENT_REFUND_PROCESSED_ROUTING_KEY = "payment.refund.processed";
    
    public static final String FRAUD_DETECTED_ROUTING_KEY = "fraud.detected";
    public static final String FRAUD_RESOLVED_ROUTING_KEY = "fraud.resolved";
    public static final String VEHICLE_SUSPENDED_ROUTING_KEY = "vehicle.suspended";
    
    public static final String NOTIFICATION_ROUTING_KEY = "notification.send";
    public static final String LOW_BALANCE_ROUTING_KEY = "balance.low";
    
    public static final String SYSTEM_ALERT_ROUTING_KEY = "system.alert.*";

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        template.setMandatory(true); // Enable mandatory publishing for error handling
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(jsonMessageConverter());
        
        // Configure retry template
        factory.setRetryTemplate(retryTemplate());
        
        // Configure error handler
        factory.setErrorHandler(new org.springframework.amqp.rabbit.listener.ConditionalRejectingErrorHandler());
        
        // Configure acknowledgment mode for better error handling
        factory.setAcknowledgeMode(org.springframework.amqp.core.AcknowledgeMode.AUTO);
        
        // Configure prefetch count to prevent overwhelming consumers
        factory.setPrefetchCount(10);
        
        return factory;
    }
    
    @Bean
    public RetryTemplate retryTemplate() {
        RetryTemplate retryTemplate = new RetryTemplate();
        
        // Configure exponential backoff
        ExponentialBackOffPolicy backOffPolicy = new ExponentialBackOffPolicy();
        backOffPolicy.setInitialInterval(1000); // 1 second
        backOffPolicy.setMultiplier(2.0);
        backOffPolicy.setMaxInterval(30000); // 30 seconds max
        retryTemplate.setBackOffPolicy(backOffPolicy);
        
        // Configure retry policy
        SimpleRetryPolicy retryPolicy = new SimpleRetryPolicy();
        retryPolicy.setMaxAttempts(3); // Maximum 3 retry attempts
        retryTemplate.setRetryPolicy(retryPolicy);
        
        return retryTemplate;
    }
    
    @Bean
    public MessageRecoverer messageRecoverer(RabbitTemplate rabbitTemplate) {
        return new RepublishMessageRecoverer(rabbitTemplate, DEAD_LETTER_EXCHANGE, "");
    }
    
    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        return new RabbitAdmin(connectionFactory);
    }

    // Exchanges
    @Bean
    public TopicExchange tollSystemExchange() {
        return new TopicExchange(TOLL_SYSTEM_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange fraudDetectionExchange() {
        return new TopicExchange(FRAUD_DETECTION_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange paymentExchange() {
        return new TopicExchange(PAYMENT_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange notificationExchange() {
        return new TopicExchange(NOTIFICATION_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange userExchange() {
        return new TopicExchange(USER_EXCHANGE, true, false);
    }
    
    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    // Main processing queues with dead letter configuration
    @Bean
    public Queue gpsProcessingQueue() {
        return QueueBuilder.durable(GPS_PROCESSING_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", GPS_PROCESSING_DLQ)
                .withArgument("x-message-ttl", 300000) // 5 minutes TTL
                .withArgument("x-max-retries", 3)
                .build();
    }

    @Bean
    public Queue tollCalculationQueue() {
        return QueueBuilder.durable(TOLL_CALCULATION_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", TOLL_CALCULATION_DLQ)
                .withArgument("x-message-ttl", 300000)
                .withArgument("x-max-retries", 3)
                .build();
    }

    @Bean
    public Queue paymentProcessingQueue() {
        return QueueBuilder.durable(PAYMENT_PROCESSING_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", PAYMENT_PROCESSING_DLQ)
                .withArgument("x-message-ttl", 600000) // 10 minutes TTL for payments
                .withArgument("x-max-retries", 5) // More retries for payments
                .build();
    }

    @Bean
    public Queue fraudDetectionQueue() {
        return QueueBuilder.durable(FRAUD_DETECTION_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", FRAUD_DETECTION_DLQ)
                .withArgument("x-message-ttl", 300000)
                .withArgument("x-max-retries", 3)
                .build();
    }

    @Bean
    public Queue notificationQueue() {
        return QueueBuilder.durable(NOTIFICATION_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", NOTIFICATION_DLQ)
                .withArgument("x-message-ttl", 86400000) // 24 hours TTL for notifications
                .withArgument("x-max-retries", 2)
                .build();
    }

    @Bean
    public Queue tripCompletedQueue() {
        return QueueBuilder.durable(TRIP_COMPLETED_QUEUE)
                .withArgument("x-message-ttl", 300000) // 5 minutes TTL
                .build();
    }

    @Bean
    public Queue lowBalanceQueue() {
        return QueueBuilder.durable(LOW_BALANCE_QUEUE)
                .withArgument("x-message-ttl", 86400000) // 24 hours TTL
                .build();
    }

    @Bean
    public Queue paymentProcessedQueue() {
        return QueueBuilder.durable(PAYMENT_PROCESSED_QUEUE)
                .withArgument("x-message-ttl", 300000) // 5 minutes TTL
                .build();
    }

    // Additional queues for new event types
    @Bean
    public Queue gpsZoneTransitionQueue() {
        return QueueBuilder.durable("gps.zone.transition.queue")
                .withArgument("x-message-ttl", 300000) // 5 minutes TTL
                .build();
    }

    @Bean
    public Queue gpsBatchProcessingQueue() {
        return QueueBuilder.durable("gps.batch.processing.queue")
                .withArgument("x-message-ttl", 600000) // 10 minutes TTL
                .build();
    }

    @Bean
    public Queue gpsValidationQueue() {
        return QueueBuilder.durable("gps.validation.queue")
                .withArgument("x-message-ttl", 300000) // 5 minutes TTL
                .build();
    }

    @Bean
    public Queue paymentFailureQueue() {
        return QueueBuilder.durable("payment.failure.queue")
                .withArgument("x-message-ttl", 86400000) // 24 hours TTL for failed payments
                .build();
    }

    @Bean
    public Queue paymentRetryQueue() {
        return QueueBuilder.durable("payment.retry.queue")
                .withArgument("x-message-ttl", 3600000) // 1 hour TTL for retries
                .build();
    }

    @Bean
    public Queue systemAlertQueue() {
        return QueueBuilder.durable("system.alert.queue")
                .withArgument("x-message-ttl", 86400000) // 24 hours TTL for alerts
                .build();
    }

    // Dead letter queues
    @Bean
    public Queue gpsProcessingDlq() {
        return QueueBuilder.durable(GPS_PROCESSING_DLQ)
                .withArgument("x-message-ttl", 86400000) // 24 hours retention
                .build();
    }

    @Bean
    public Queue tollCalculationDlq() {
        return QueueBuilder.durable(TOLL_CALCULATION_DLQ)
                .withArgument("x-message-ttl", 86400000) // 24 hours retention
                .build();
    }

    @Bean
    public Queue paymentProcessingDlq() {
        return QueueBuilder.durable(PAYMENT_PROCESSING_DLQ)
                .withArgument("x-message-ttl", 604800000) // 7 days retention for payments
                .build();
    }

    @Bean
    public Queue fraudDetectionDlq() {
        return QueueBuilder.durable(FRAUD_DETECTION_DLQ)
                .withArgument("x-message-ttl", 86400000) // 24 hours retention
                .build();
    }
    
    @Bean
    public Queue notificationDlq() {
        return QueueBuilder.durable(NOTIFICATION_DLQ)
                .withArgument("x-message-ttl", 86400000) // 24 hours retention
                .build();
    }
    
    // Retry queues with delayed processing
    @Bean
    public Queue gpsProcessingRetryQueue() {
        return QueueBuilder.durable(GPS_PROCESSING_RETRY_QUEUE)
                .withArgument("x-dead-letter-exchange", TOLL_SYSTEM_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", GPS_UPDATE_ROUTING_KEY)
                .withArgument("x-message-ttl", 30000) // 30 seconds delay
                .build();
    }
    
    @Bean
    public Queue tollCalculationRetryQueue() {
        return QueueBuilder.durable(TOLL_CALCULATION_RETRY_QUEUE)
                .withArgument("x-dead-letter-exchange", TOLL_SYSTEM_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", TOLL_CALCULATED_ROUTING_KEY)
                .withArgument("x-message-ttl", 60000) // 1 minute delay
                .build();
    }
    
    @Bean
    public Queue paymentProcessingRetryQueue() {
        return QueueBuilder.durable(PAYMENT_PROCESSING_RETRY_QUEUE)
                .withArgument("x-dead-letter-exchange", PAYMENT_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", PAYMENT_PROCESSED_ROUTING_KEY)
                .withArgument("x-message-ttl", 120000) // 2 minutes delay
                .build();
    }
    
    @Bean
    public Queue fraudDetectionRetryQueue() {
        return QueueBuilder.durable(FRAUD_DETECTION_RETRY_QUEUE)
                .withArgument("x-dead-letter-exchange", FRAUD_DETECTION_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", FRAUD_DETECTED_ROUTING_KEY)
                .withArgument("x-message-ttl", 30000) // 30 seconds delay
                .build();
    }
    
    // Error notification queue for system administrators
    @Bean
    public Queue errorNotificationQueue() {
        return QueueBuilder.durable(ERROR_NOTIFICATION_QUEUE)
                .withArgument("x-message-ttl", 604800000) // 7 days retention
                .build();
    }

    // Bindings
    @Bean
    public Binding gpsProcessingBinding() {
        return BindingBuilder.bind(gpsProcessingQueue())
                .to(tollSystemExchange())
                .with(GPS_UPDATE_ROUTING_KEY);
    }

    @Bean
    public Binding tollCalculationBinding() {
        return BindingBuilder.bind(tollCalculationQueue())
                .to(tollSystemExchange())
                .with(TOLL_CALCULATED_ROUTING_KEY);
    }

    @Bean
    public Binding paymentProcessingBinding() {
        return BindingBuilder.bind(paymentProcessingQueue())
                .to(paymentExchange())
                .with(PAYMENT_PROCESSED_ROUTING_KEY);
    }

    @Bean
    public Binding fraudDetectionBinding() {
        return BindingBuilder.bind(fraudDetectionQueue())
                .to(fraudDetectionExchange())
                .with(FRAUD_DETECTED_ROUTING_KEY);
    }

    @Bean
    public Binding fraudResolvedBinding() {
        return BindingBuilder.bind(fraudDetectionQueue())
                .to(fraudDetectionExchange())
                .with(FRAUD_RESOLVED_ROUTING_KEY);
    }

    @Bean
    public Binding vehicleSuspendedBinding() {
        return BindingBuilder.bind(fraudDetectionQueue())
                .to(fraudDetectionExchange())
                .with(VEHICLE_SUSPENDED_ROUTING_KEY);
    }

    @Bean
    public Binding notificationBinding() {
        return BindingBuilder.bind(notificationQueue())
                .to(notificationExchange())
                .with(NOTIFICATION_ROUTING_KEY);
    }

    @Bean
    public Binding tripCompletedBinding() {
        return BindingBuilder.bind(tripCompletedQueue())
                .to(tollSystemExchange())
                .with(TRIP_COMPLETED_ROUTING_KEY);
    }

    @Bean
    public Binding lowBalanceBinding() {
        return BindingBuilder.bind(lowBalanceQueue())
                .to(userExchange())
                .with(LOW_BALANCE_ROUTING_KEY);
    }

    @Bean
    public Binding paymentProcessedBinding() {
        return BindingBuilder.bind(paymentProcessedQueue())
                .to(paymentExchange())
                .with(PAYMENT_PROCESSED_ROUTING_KEY);
    }

    // Additional bindings for new event types
    @Bean
    public Binding gpsZoneEntryBinding() {
        return BindingBuilder.bind(gpsZoneTransitionQueue())
                .to(tollSystemExchange())
                .with(GPS_ZONE_ENTRY_ROUTING_KEY);
    }

    @Bean
    public Binding gpsZoneExitBinding() {
        return BindingBuilder.bind(gpsZoneTransitionQueue())
                .to(tollSystemExchange())
                .with(GPS_ZONE_EXIT_ROUTING_KEY);
    }

    @Bean
    public Binding gpsBatchProcessedBinding() {
        return BindingBuilder.bind(gpsBatchProcessingQueue())
                .to(tollSystemExchange())
                .with(GPS_BATCH_PROCESSED_ROUTING_KEY);
    }

    @Bean
    public Binding gpsValidationFailedBinding() {
        return BindingBuilder.bind(gpsValidationQueue())
                .to(tollSystemExchange())
                .with(GPS_VALIDATION_FAILED_ROUTING_KEY);
    }

    @Bean
    public Binding gpsSignalLostBinding() {
        return BindingBuilder.bind(gpsValidationQueue())
                .to(tollSystemExchange())
                .with(GPS_SIGNAL_LOST_ROUTING_KEY);
    }

    @Bean
    public Binding gpsSignalRestoredBinding() {
        return BindingBuilder.bind(gpsValidationQueue())
                .to(tollSystemExchange())
                .with(GPS_SIGNAL_RESTORED_ROUTING_KEY);
    }

    @Bean
    public Binding paymentFailedBinding() {
        return BindingBuilder.bind(paymentFailureQueue())
                .to(paymentExchange())
                .with(PAYMENT_FAILED_ROUTING_KEY);
    }

    @Bean
    public Binding paymentRetryBinding() {
        return BindingBuilder.bind(paymentRetryQueue())
                .to(paymentExchange())
                .with(PAYMENT_RETRY_ROUTING_KEY);
    }

    @Bean
    public Binding paymentTimeoutBinding() {
        return BindingBuilder.bind(paymentFailureQueue())
                .to(paymentExchange())
                .with(PAYMENT_TIMEOUT_ROUTING_KEY);
    }

    @Bean
    public Binding paymentGatewayDownBinding() {
        return BindingBuilder.bind(systemAlertQueue())
                .to(paymentExchange())
                .with(PAYMENT_GATEWAY_DOWN_ROUTING_KEY);
    }

    @Bean
    public Binding paymentGatewayRestoredBinding() {
        return BindingBuilder.bind(systemAlertQueue())
                .to(paymentExchange())
                .with(PAYMENT_GATEWAY_RESTORED_ROUTING_KEY);
    }

    @Bean
    public Binding paymentRefundProcessedBinding() {
        return BindingBuilder.bind(paymentProcessedQueue())
                .to(paymentExchange())
                .with(PAYMENT_REFUND_PROCESSED_ROUTING_KEY);
    }

    @Bean
    public Binding systemAlertBinding() {
        return BindingBuilder.bind(systemAlertQueue())
                .to(tollSystemExchange())
                .with(SYSTEM_ALERT_ROUTING_KEY);
    }
    
    // Dead letter queue bindings
    @Bean
    public Binding gpsProcessingDlqBinding() {
        return BindingBuilder.bind(gpsProcessingDlq())
                .to(deadLetterExchange())
                .with(GPS_PROCESSING_DLQ);
    }
    
    @Bean
    public Binding tollCalculationDlqBinding() {
        return BindingBuilder.bind(tollCalculationDlq())
                .to(deadLetterExchange())
                .with(TOLL_CALCULATION_DLQ);
    }
    
    @Bean
    public Binding paymentProcessingDlqBinding() {
        return BindingBuilder.bind(paymentProcessingDlq())
                .to(deadLetterExchange())
                .with(PAYMENT_PROCESSING_DLQ);
    }
    
    @Bean
    public Binding fraudDetectionDlqBinding() {
        return BindingBuilder.bind(fraudDetectionDlq())
                .to(deadLetterExchange())
                .with(FRAUD_DETECTION_DLQ);
    }
    
    @Bean
    public Binding notificationDlqBinding() {
        return BindingBuilder.bind(notificationDlq())
                .to(deadLetterExchange())
                .with(NOTIFICATION_DLQ);
    }
    
    // Error notification binding
    @Bean
    public Binding errorNotificationBinding() {
        return BindingBuilder.bind(errorNotificationQueue())
                .to(notificationExchange())
                .with("error.notification");
    }
}