package com.example.tollTool.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation to mark methods for counting metrics
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Counted {
    
    /**
     * Name of the counter metric
     */
    String value() default "";
    
    /**
     * Description of the counter metric
     */
    String description() default "";
    
    /**
     * Additional tags for the metric
     */
    String[] tags() default {};
    
    /**
     * Whether to record successful executions only
     */
    boolean recordFailuresOnly() default false;
}