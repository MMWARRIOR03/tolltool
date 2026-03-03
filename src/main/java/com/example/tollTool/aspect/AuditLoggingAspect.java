package com.example.tollTool.aspect;

import com.example.tollTool.service.AdminActionAuditService;
import com.example.tollTool.service.SecurityAuditService;
import com.example.tollTool.service.SystemEventLogService;
import com.example.tollTool.service.TollTransactionAuditService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.Map;

/**
 * Aspect for automatic audit logging.
 * Intercepts method calls and automatically logs audit events.
 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditLoggingAspect {

    private final AdminActionAuditService adminActionAuditService;
    private final SecurityAuditService securityAuditService;
    private final SystemEventLogService systemEventLogService;
    private final TollTransactionAuditService tollTransactionAuditService;

    /**
     * Pointcut for admin controller methods.
     */
    @Pointcut("execution(* com.example.tollTool.controller.Admin*.*(..))")
    public void adminControllerMethods() {}

    /**
     * Pointcut for security-sensitive operations.
     */
    @Pointcut("execution(* com.example.tollTool.service.*Service.*(..)) && " +
              "(execution(* *..authenticate*(..)) || " +
              "execution(* *..authorize*(..)) || " +
              "execution(* *..encrypt*(..)) || " +
              "execution(* *..decrypt*(..)))")
    public void securitySensitiveMethods() {}

    /**
     * Pointcut for toll transaction operations.
     */
    @Pointcut("execution(* com.example.tollTool.service.TollCalculationService.*(..)) || " +
              "execution(* com.example.tollTool.service.PaymentService.*(..))")
    public void tollTransactionMethods() {}

    /**
     * Pointcut for system critical operations.
     */
    @Pointcut("execution(* com.example.tollTool.service.*Service.*(..)) && " +
              "(execution(* *..delete*(..)) || " +
              "execution(* *..remove*(..)) || " +
              "execution(* *..suspend*(..)) || " +
              "execution(* *..blacklist*(..)))")
    public void systemCriticalMethods() {}

    /**
     * Around advice for admin controller methods.
     */
    @Around("adminControllerMethods()")
    public Object logAdminAction(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        String methodName = joinPoint.getSignature().getName();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        
        // Get request context
        HttpServletRequest request = getCurrentRequest();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        
        String adminUserId = auth != null ? auth.getName() : "anonymous";
        String sourceIp = getClientIpAddress(request);
        String userAgent = request != null ? request.getHeader("User-Agent") : "unknown";
        
        try {
            Object result = joinPoint.proceed();
            long processingTime = System.currentTimeMillis() - startTime;
            
            // Log successful admin action
            String actionType = determineActionType(methodName);
            String resourceType = determineResourceType(className, methodName);
            
            adminActionAuditService.logAdminAction(
                adminUserId, 
                adminUserId, // Using same for username
                "ADMIN",
                actionType,
                resourceType,
                extractResourceId(joinPoint.getArgs()),
                String.format("%s.%s", className, methodName),
                String.format("Admin action executed successfully in %dms", processingTime),
                null, // previous values - would need more context to populate
                null, // new values - would need more context to populate
                sourceIp,
                userAgent,
                request != null ? request.getSession().getId() : null,
                "Administrative action performed via web interface"
            );
            
            return result;
            
        } catch (Exception e) {
            long processingTime = System.currentTimeMillis() - startTime;
            
            // Log failed admin action
            adminActionAuditService.logFailedAdminAction(
                adminUserId,
                adminUserId,
                "ADMIN",
                determineActionType(methodName),
                determineResourceType(className, methodName),
                extractResourceId(joinPoint.getArgs()),
                String.format("%s.%s failed after %dms", className, methodName, processingTime),
                e.getMessage(),
                sourceIp,
                userAgent,
                request != null ? request.getSession().getId() : null
            );
            
            throw e;
        }
    }

    /**
     * Around advice for security-sensitive methods.
     */
    @Around("securitySensitiveMethods()")
    public Object logSecurityOperation(ProceedingJoinPoint joinPoint) throws Throwable {
        String methodName = joinPoint.getSignature().getName();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        
        HttpServletRequest request = getCurrentRequest();
        String sourceIp = getClientIpAddress(request);
        String userAgent = request != null ? request.getHeader("User-Agent") : "unknown";
        
        try {
            Object result = joinPoint.proceed();
            
            // Log successful security operation
            securityAuditService.logSecurityEvent(
                "SECURITY_OPERATION",
                sourceIp,
                String.format("%s.%s", className, methodName),
                String.format("Security operation %s executed successfully", methodName),
                userAgent
            );
            
            return result;
            
        } catch (Exception e) {
            // Log failed security operation
            securityAuditService.logSecurityEvent(
                "SECURITY_OPERATION_FAILED",
                sourceIp,
                String.format("%s.%s", className, methodName),
                String.format("Security operation %s failed: %s", methodName, e.getMessage()),
                userAgent
            );
            
            throw e;
        }
    }

    /**
     * After advice for toll transaction methods.
     */
    @AfterReturning(pointcut = "tollTransactionMethods()", returning = "result")
    public void logTollTransactionSuccess(JoinPoint joinPoint, Object result) {
        String methodName = joinPoint.getSignature().getName();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        
        systemEventLogService.logInfo(
            "TOLL_SERVICE",
            String.format("Toll transaction operation completed: %s.%s", className, methodName),
            String.format("Method executed successfully with result: %s", result != null ? result.getClass().getSimpleName() : "null")
        );
    }

    /**
     * After throwing advice for toll transaction methods.
     */
    @AfterThrowing(pointcut = "tollTransactionMethods()", throwing = "exception")
    public void logTollTransactionFailure(JoinPoint joinPoint, Throwable exception) {
        String methodName = joinPoint.getSignature().getName();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        
        systemEventLogService.logError(
            "TOLL_SERVICE",
            String.format("Toll transaction operation failed: %s.%s", className, methodName),
            String.format("Method failed with exception: %s", exception.getMessage()),
            exception
        );
    }

    /**
     * Around advice for system critical methods.
     */
    @Around("systemCriticalMethods()")
    public Object logCriticalSystemOperation(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        String methodName = joinPoint.getSignature().getName();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String userId = auth != null ? auth.getName() : "system";
        
        // Log operation start
        systemEventLogService.logWarning(
            "SYSTEM",
            String.format("Critical system operation initiated: %s.%s", className, methodName),
            String.format("User: %s, Arguments: %s", userId, Arrays.toString(joinPoint.getArgs()))
        );
        
        try {
            Object result = joinPoint.proceed();
            long processingTime = System.currentTimeMillis() - startTime;
            
            // Log successful completion
            systemEventLogService.logInfo(
                "SYSTEM",
                String.format("Critical system operation completed: %s.%s", className, methodName),
                String.format("Operation completed successfully in %dms by user: %s", processingTime, userId)
            );
            
            return result;
            
        } catch (Exception e) {
            long processingTime = System.currentTimeMillis() - startTime;
            
            // Log failure
            systemEventLogService.logError(
                "SYSTEM",
                String.format("Critical system operation failed: %s.%s", className, methodName),
                String.format("Operation failed after %dms by user: %s. Error: %s", processingTime, userId, e.getMessage()),
                e
            );
            
            throw e;
        }
    }

    /**
     * Gets the current HTTP request.
     */
    private HttpServletRequest getCurrentRequest() {
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            return attributes.getRequest();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Gets client IP address from request.
     */
    private String getClientIpAddress(HttpServletRequest request) {
        if (request == null) return "unknown";
        
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp;
        }
        
        return request.getRemoteAddr();
    }

    /**
     * Determines action type from method name.
     */
    private String determineActionType(String methodName) {
        String lowerMethodName = methodName.toLowerCase();
        
        if (lowerMethodName.contains("create") || lowerMethodName.contains("add") || lowerMethodName.contains("register")) {
            return "CREATE";
        } else if (lowerMethodName.contains("update") || lowerMethodName.contains("modify") || lowerMethodName.contains("edit")) {
            return "UPDATE";
        } else if (lowerMethodName.contains("delete") || lowerMethodName.contains("remove")) {
            return "DELETE";
        } else if (lowerMethodName.contains("get") || lowerMethodName.contains("find") || lowerMethodName.contains("search")) {
            return "VIEW";
        } else if (lowerMethodName.contains("export")) {
            return "EXPORT";
        } else if (lowerMethodName.contains("approve")) {
            return "APPROVE";
        } else if (lowerMethodName.contains("reject")) {
            return "REJECT";
        } else if (lowerMethodName.contains("suspend") || lowerMethodName.contains("disable")) {
            return "SUSPEND";
        } else if (lowerMethodName.contains("activate") || lowerMethodName.contains("enable")) {
            return "ACTIVATE";
        } else {
            return "OTHER";
        }
    }

    /**
     * Determines resource type from class and method name.
     */
    private String determineResourceType(String className, String methodName) {
        String lowerClassName = className.toLowerCase();
        String lowerMethodName = methodName.toLowerCase();
        
        if (lowerClassName.contains("vehicle") || lowerMethodName.contains("vehicle")) {
            return "VEHICLE";
        } else if (lowerClassName.contains("user") || lowerMethodName.contains("user")) {
            return "USER";
        } else if (lowerClassName.contains("toll") || lowerMethodName.contains("toll")) {
            return "TOLL_ZONE";
        } else if (lowerClassName.contains("pricing") || lowerMethodName.contains("pricing")) {
            return "PRICING_RULE";
        } else if (lowerClassName.contains("dispute") || lowerMethodName.contains("dispute")) {
            return "DISPUTE";
        } else if (lowerClassName.contains("fraud") || lowerMethodName.contains("fraud")) {
            return "FRAUD_ALERT";
        } else if (lowerClassName.contains("config") || lowerMethodName.contains("config")) {
            return "SYSTEM_CONFIG";
        } else {
            return "OTHER";
        }
    }

    /**
     * Extracts resource ID from method arguments.
     */
    private String extractResourceId(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        
        // Look for String arguments that might be IDs
        for (Object arg : args) {
            if (arg instanceof String) {
                String str = (String) arg;
                // Simple heuristic: if it looks like an ID (alphanumeric, reasonable length)
                if (str.matches("^[a-zA-Z0-9_-]{1,100}$")) {
                    return str;
                }
            }
        }
        
        return null;
    }
}