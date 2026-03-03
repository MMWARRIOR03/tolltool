package com.example.tollTool.service.gateway;

import com.example.tollTool.entity.PaymentMethod;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Factory service for managing payment gateways.
 * Routes payment requests to appropriate gateway implementations.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentGatewayFactory {

    private final List<PaymentGateway> paymentGateways;

    /**
     * Get payment gateway for the specified payment method
     * @param paymentMethod the payment method
     * @return Optional containing the payment gateway if found
     */
    public Optional<PaymentGateway> getGateway(PaymentMethod paymentMethod) {
        if (paymentMethod == null) {
            log.warn("Payment method is null");
            return Optional.empty();
        }

        return paymentGateways.stream()
            .filter(gateway -> gateway.supports(paymentMethod) && gateway.isAvailable())
            .findFirst();
    }

    /**
     * Get all available payment gateways
     * @return list of available payment gateways
     */
    public List<PaymentGateway> getAvailableGateways() {
        return paymentGateways.stream()
            .filter(PaymentGateway::isAvailable)
            .toList();
    }

    /**
     * Get all supported payment methods
     * @return list of supported payment methods
     */
    public List<PaymentMethod> getSupportedPaymentMethods() {
        return paymentGateways.stream()
            .filter(PaymentGateway::isAvailable)
            .map(PaymentGateway::getSupportedPaymentMethod)
            .distinct()
            .toList();
    }

    /**
     * Check if a payment method is supported
     * @param paymentMethod the payment method to check
     * @return true if supported by any available gateway
     */
    public boolean isPaymentMethodSupported(PaymentMethod paymentMethod) {
        return getGateway(paymentMethod).isPresent();
    }

    /**
     * Get gateway status information
     * @return map of gateway names to their availability status
     */
    public List<GatewayStatus> getGatewayStatuses() {
        return paymentGateways.stream()
            .map(gateway -> new GatewayStatus(
                gateway.getGatewayName(),
                gateway.getSupportedPaymentMethod(),
                gateway.isAvailable()
            ))
            .toList();
    }

    /**
     * Gateway status information
     */
    public record GatewayStatus(
        String gatewayName,
        PaymentMethod supportedPaymentMethod,
        boolean isAvailable
    ) {}
}